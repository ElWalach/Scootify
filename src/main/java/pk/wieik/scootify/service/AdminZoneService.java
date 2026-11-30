package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.repository.ZoneRepository;
import pk.wieik.scootify.repository.ZoneRepository.ZoneRow;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Admin zone management ({@code /api/admin/zones}): list, create, update and delete with polygon validation. */
public class AdminZoneService {
    /** Body of POST and PUT; {@code wielokat} is a list of {@code [lat, lng]} pairs (types checked by the servlet). */
    public record ZoneInput(String nazwa, String typ, List<double[]> wielokat) {}

    static final int MAX_NAME = 100;
    static final int MIN_POINTS = 3;
    static final int MAX_POINTS = 200;
    /** Shoelace area (in squared degrees) below this counts as zero: the points lie on one line. */
    static final double MIN_AREA = 1e-12;

    private final ZoneRepository zones;

    public AdminZoneService() {
        this(new ZoneRepository());
    }

    public AdminZoneService(ZoneRepository zones) {
        this.zones = zones;
    }

    public List<ZoneRow> list() throws SQLException {
        return zones.findAllByName();
    }

    public ZoneRow create(ZoneInput in) throws SQLException {
        Validated v = validate(in);
        return Tx.run(c -> {
            if (zones.nameTaken(c, v.nazwa(), 0)) throw nameTaken();
            int id = zones.insert(c, v.nazwa(), v.typ(), v.wielokat());
            return find(c, id);
        });
    }

    public ZoneRow update(int id, ZoneInput in) throws SQLException {
        Validated v = validate(in);
        return Tx.run(c -> {
            find(c, id);
            if (zones.nameTaken(c, v.nazwa(), id)) throw nameTaken();
            zones.update(c, id, v.nazwa(), v.typ(), v.wielokat());
            return find(c, id);
        });
    }

    /** Refused (409) while scooters are assigned to the zone or any service task targets it. */
    public void delete(int id) throws SQLException {
        Tx.run(c -> {
            find(c, id);
            if (zones.scooterCount(c, id) > 0) {
                throw ApiException.konflikt("Do strefy są przypisane hulajnogi – przenieś je do innej strefy.");
            }
            if (zones.serviceTaskCount(c, id) > 0) {
                throw ApiException.konflikt("Strefa jest celem zadań serwisowych – nie można jej usunąć.");
            }
            zones.delete(c, id);
        });
    }

    private ZoneRow find(Connection c, int id) throws SQLException {
        return zones.findById(c, id).orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono strefy."));
    }

    private static ApiException nameTaken() {
        String msg = "Strefa o takiej nazwie już istnieje.";
        return ApiException.konflikt(msg, Map.of("nazwa", msg));
    }

    // ---- validation ------------------------------------------------------------------------------------------

    private record Validated(String nazwa, String typ, List<double[]> wielokat) {}

    static Validated validate(ZoneInput in) {
        Map<String, String> errors = new LinkedHashMap<>();

        String nazwa = in.nazwa() == null ? null : in.nazwa().trim();
        if (nazwa == null || nazwa.isEmpty()) {
            errors.put("nazwa", "Nazwa jest wymagana.");
        } else if (nazwa.length() > MAX_NAME) {
            errors.put("nazwa", "Maksymalnie " + MAX_NAME + " znaków.");
        }

        if (in.typ() == null) {
            errors.put("typ", "Typ jest wymagany.");
        } else if (!ZoneRepository.TYPES.contains(in.typ())) {
            errors.put("typ", "Dozwolone wartości: " + String.join(", ", new TreeSet<>(ZoneRepository.TYPES)) + ".");
        }

        checkPolygon(errors, in.wielokat());

        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe dane strefy.", errors);
        return new Validated(nazwa, in.typ(), in.wielokat());
    }

    private static void checkPolygon(Map<String, String> errors, List<double[]> points) {
        if (points == null) {
            errors.put("wielokat", "Wielokąt jest wymagany.");
            return;
        }
        if (points.size() < MIN_POINTS || points.size() > MAX_POINTS) {
            errors.put("wielokat", "Wielokąt musi mieć od " + MIN_POINTS + " do " + MAX_POINTS + " punktów.");
            return;
        }
        for (double[] p : points) {
            double lat = p[0];
            double lng = p[1];
            if (!Double.isFinite(lat) || !Double.isFinite(lng)) {
                errors.put("wielokat", "Współrzędne muszą być liczbami.");
                return;
            }
            if (lat < -90 || lat > 90 || lng < -180 || lng > 180) {
                errors.put("wielokat", "Szerokość musi być w zakresie -90 do 90, długość -180 do 180.");
                return;
            }
        }
        Set<String> distinct = new HashSet<>();
        for (double[] p : points) distinct.add(p[0] + "," + p[1]);
        if (distinct.size() < MIN_POINTS) {
            errors.put("wielokat", "Wielokąt musi mieć co najmniej 3 różne punkty.");
            return;
        }
        if (Math.abs(shoelace(points)) < MIN_AREA) {
            errors.put("wielokat", "Wielokąt nie może być zdegenerowany – punkty leżą na jednej prostej.");
        }
    }

    /** Twice the signed area of the polygon (shoelace formula); zero for degenerate polygons. */
    static double shoelace(List<double[]> points) {
        double sum = 0;
        int n = points.size();
        for (int i = 0; i < n; i++) {
            double[] a = points.get(i);
            double[] b = points.get((i + 1) % n);
            sum += a[1] * b[0] - b[1] * a[0]; // x = lng, y = lat
        }
        return sum / 2;
    }
}
