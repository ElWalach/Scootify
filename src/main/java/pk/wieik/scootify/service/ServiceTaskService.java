package pk.wieik.scootify.service;

import com.google.gson.annotations.SerializedName;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.ServiceTaskRepository;
import pk.wieik.scootify.repository.ServiceTaskRepository.Filter;
import pk.wieik.scootify.repository.ServiceTaskRepository.MapPin;
import pk.wieik.scootify.repository.ServiceTaskRepository.ScooterRef;
import pk.wieik.scootify.repository.ServiceTaskRepository.TaskRow;
import pk.wieik.scootify.repository.ServiceTaskRepository.VehicleRow;
import pk.wieik.scootify.repository.ServiceTaskRepository.ZoneShape;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * Service team side of service tasks: the prioritized task list (with distance), start and complete, the day
 * summary and the map. Every endpoint needs {@code serwisant} or {@code administrator}; the automatic task rules run
 * through {@link TaskGenerator} before each read.
 */
public class ServiceTaskService {
    /** Working shift shown on the summary: static configuration, one shift with one van. */
    static final Zmiana SHIFT = new Zmiana("08:00", "16:00", "KR 4521S");
    /** Statuses of the default list (tasks still to do). */
    static final List<String> OPEN = List.of("otwarte", "w_toku");
    /** Types that a serwisant may complete without a type-specific step (#42, #43 cover the others). */
    static final Set<String> GENERIC_COMPLETE = Set.of("przeglad", "poza_strefa");
    static final Map<String, Integer> PRIORITY_RANK = Map.of("pilne", 0, "wysoki", 1, "sredni", 2, "niski", 3);
    private static final String DELIVERED = "dostarczona";

    // ---- response shapes -------------------------------------------------------------------------------------

    /** Scooter inside a task; {@code status} is the scooter's own status. */
    public record HulajnogaDto(int id, String kodQr, int bateria, double szerokosc, double dlugosc, String status) {}

    public record ZgloszenieDto(int id, String kategoria) {}

    public record StrefaDto(int id, String nazwa) {}

    public record OsobaDto(int id, String imieNazwisko) {}

    /** A relocation vehicle; {@code status} is its state in the relocation (do_pobrania, w_vanie, dostarczona). */
    public record PozycjaRelokacji(HulajnogaDto hulajnoga, String status) {}

    /**
     * A task as the service team sees it. {@code hulajnoga} is null for relocations (their vehicles are listed in
     * {@code hulajnogi}); {@code odleglosc} is the distance in metres from the given point, null without a point.
     */
    public record ServiceTask(int id, String typ, String priorytet, String status, HulajnogaDto hulajnoga,
                              List<PozycjaRelokacji> hulajnogi, ZgloszenieDto zgloszenie, StrefaDto strefaDocelowa,
                              Integer odleglosc, String notatka, String utworzono, String wykonano,
                              OsobaDto przypisany) {}

    /** Open tasks per kind. */
    public record Liczniki(int bateria, int usterki, int pozaStrefa, int relokacja) {}

    /** The shift; {@code do} is a Java keyword, hence the field name. */
    public record Zmiana(String od, @SerializedName("do") String doGodziny, String van) {}

    /** {@code wszystkieDzis} = tasks still open plus the ones completed today. */
    public record Summary(int wykonaneDzis, int wszystkieDzis, Liczniki liczniki, Zmiana zmiana) {}

    /** A scooter needing intervention; {@code powod}: usterka, relokacja, poza_strefa or bateria (first match wins). */
    public record MapaHulajnoga(int id, String kodQr, int bateria, double szerokosc, double dlugosc, String status,
                                String powod) {}

    public record MapaStrefa(int id, String nazwa, String typ, List<double[]> wielokat) {}

    public record MapView(List<MapaHulajnoga> hulajnogi, List<MapaStrefa> strefy) {}

    private record Scored(ServiceTask task, Double metres) {}

    /** Priority first (pilne → niski), then distance (unknown last), then oldest first, then id. */
    static final Comparator<Scored> ORDER = Comparator
            .comparingInt((Scored s) -> PRIORITY_RANK.getOrDefault(s.task().priorytet(), PRIORITY_RANK.size()))
            .thenComparing(Scored::metres, Comparator.nullsLast(Comparator.<Double>naturalOrder()))
            .thenComparing(s -> s.task().utworzono())
            .thenComparingInt(s -> s.task().id());

    private final ServiceTaskRepository tasks;
    private final TaskGenerator generator;

    public ServiceTaskService() {
        this(new ServiceTaskRepository(), new TaskGenerator());
    }

    ServiceTaskService(ServiceTaskRepository tasks, TaskGenerator generator) {
        this.tasks = tasks;
        this.generator = generator;
    }

    /**
     * Open tasks by default; {@code status} (otwarte, w_toku, wykonane), {@code typ}, {@code moje} (true = assigned
     * to me) filter the list; {@code lat} and {@code lng} (both or none) give the distance and the order inside a
     * priority. Paged; blank parameters count as absent.
     */
    public Page<ServiceTask> list(CurrentUser user, String statusRaw, String typRaw, String mojeRaw, String latRaw,
                                  String lngRaw, PageRequest page) throws SQLException {
        requireService(user);
        Map<String, String> errors = new LinkedHashMap<>();
        List<String> statuses = statusFilter(trimToNull(statusRaw), errors);
        String typ = trimToNull(typRaw);
        if (typ != null && !ReportWorkflowService.TASK_TYPES.contains(typ)) {
            errors.put("typ", "Dozwolone wartości: bateria, naprawa, relokacja, poza_strefa, przeglad.");
        }
        boolean moje = flag(mojeRaw, errors);
        Double lat = coordinate(latRaw, "lat", -90, 90, errors);
        Double lng = coordinate(lngRaw, "lng", -180, 180, errors);
        if ((trimToNull(latRaw) == null) != (trimToNull(lngRaw) == null)) {
            errors.put(trimToNull(latRaw) == null ? "lat" : "lng", "Podaj szerokość i długość razem.");
        }
        throwIfInvalid(errors, "Nieprawidłowe parametry listy zadań.");

        generator.generate();
        Filter filter = new Filter(statuses, typ, moje ? user.id() : null);
        Map<Integer, List<VehicleRow>> vehicles = tasks.vehicles(filter).stream()
                .collect(Collectors.groupingBy(VehicleRow::zadanieId));
        List<Scored> scored = new ArrayList<>();
        for (TaskRow row : tasks.findTasks(filter)) {
            List<VehicleRow> own = vehicles.getOrDefault(row.id(), List.of());
            Double metres = lat == null ? null : distance(row, own, lat, lng);
            scored.add(new Scored(toTask(row, own, metres), metres));
        }
        scored.sort(ORDER);
        int from = (int) Math.min(page.offset(), scored.size());
        int to = Math.min(scored.size(), from + page.liczba());
        List<ServiceTask> items = scored.subList(from, to).stream().map(Scored::task).toList();
        return Page.of(items, page, scored.size());
    }

    /**
     * {@code POST …/start}: the task becomes {@code w_toku} and is assigned to the caller when it was unassigned.
     * Repeating it by the same serwisant returns the task unchanged. 409 when another serwisant holds it or it is
     * already finished.
     */
    public ServiceTask start(CurrentUser user, int taskId) throws SQLException {
        requireService(user);
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            TaskRow task = find(c, taskId);
            boolean mine = Objects.equals(task.przypisanyId(), user.id());
            if ("w_toku".equals(task.status()) && mine) return view(c, taskId);
            if (!"otwarte".equals(task.status()) && !"w_toku".equals(task.status())) {
                throw ApiException.konflikt("Zadania nie można rozpocząć – ma status „" + task.status() + "”.");
            }
            if (task.przypisanyId() != null && !mine) {
                throw ApiException.konflikt("Zadanie jest już przypisane innemu serwisantowi.");
            }
            if (!tasks.start(c, taskId, user.id())) {
                throw ApiException.konflikt("Zadanie zmieniło się w międzyczasie – odśwież listę.");
            }
            tasks.insertHistory(c, "zadanie", taskId, task.status(), "w_toku", user.id(), null, now);
            return view(c, taskId);
        });
    }

    /**
     * {@code POST …/complete}: the task must be {@code w_toku} and assigned to the caller (403 otherwise). Only
     * {@code przeglad} and {@code poza_strefa} can be completed here. A {@code poza_strefa} scooter is moved to the
     * centroid of the nearest parking zone first.
     */
    public ServiceTask complete(CurrentUser user, int taskId, String rawNote) throws SQLException {
        requireService(user);
        String note = trimToNull(rawNote);
        if (note != null && note.length() > ReportWorkflowService.MAX_NOTE) {
            throw ApiException.walidacja("Nieprawidłowe dane zakończenia.",
                    Map.of("notatka", "Maksymalnie " + ReportWorkflowService.MAX_NOTE + " znaków."));
        }
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            TaskRow task = find(c, taskId);
            if (!"w_toku".equals(task.status())) {
                throw ApiException.konflikt("Zakończyć można tylko zadanie w realizacji (status „w_toku”).");
            }
            if (!Objects.equals(task.przypisanyId(), user.id())) {
                throw ApiException.brakUprawnien("Zadanie realizuje inny serwisant.");
            }
            if (!GENERIC_COMPLETE.contains(task.typ())) {
                throw ApiException.konflikt("Zadanie typu „" + task.typ() + "” zamyka się w osobnym kroku.");
            }
            if ("poza_strefa".equals(task.typ())) moveToNearestParkingZone(c, task.hulajnoga(), now);
            if (!tasks.complete(c, taskId, user.id(), now)) {
                throw ApiException.konflikt("Zadanie zmieniło się w międzyczasie – odśwież listę.");
            }
            tasks.insertHistory(c, "zadanie", taskId, "w_toku", "wykonane", user.id(), note, now);
            return view(c, taskId);
        });
    }

    /** Tasks done today against all of today's tasks, the open count per kind and the shift. */
    public Summary summary(CurrentUser user) throws SQLException {
        requireService(user);
        generator.generate();
        LocalDate today = Timestamps.now().toLocalDate();
        int done = tasks.countDone(Timestamps.format(today.atStartOfDay()),
                Timestamps.format(today.plusDays(1).atStartOfDay()));
        Map<String, Integer> open = tasks.openCountByType();
        int openTotal = open.values().stream().mapToInt(Integer::intValue).sum();
        Liczniki counts = new Liczniki(open.getOrDefault("bateria", 0), open.getOrDefault("naprawa", 0),
                open.getOrDefault("poza_strefa", 0), open.getOrDefault("relokacja", 0));
        return new Summary(done, openTotal + done, counts, SHIFT);
    }

    /** Scooters needing intervention with their reason, and all zones with their polygons. */
    public MapView map(CurrentUser user) throws SQLException {
        requireService(user);
        generator.generate();
        Map<Integer, MapPin> chosen = new TreeMap<>();
        for (MapPin pin : tasks.mapPins()) {
            MapPin current = chosen.get(pin.hulajnoga().id());
            if (current == null || reasonRank(pin.typ()) < reasonRank(current.typ())) {
                chosen.put(pin.hulajnoga().id(), pin);
            }
        }
        List<MapaHulajnoga> scooters = chosen.values().stream().map(pin -> {
            ScooterRef s = pin.hulajnoga();
            return new MapaHulajnoga(s.id(), s.kodQr(), s.bateria(), s.szerokosc(), s.dlugosc(), s.status(),
                    reason(pin.typ()));
        }).toList();
        List<MapaStrefa> zones = tasks.zones().stream()
                .map(z -> new MapaStrefa(z.id(), z.nazwa(), z.typ(), z.wielokat())).toList();
        return new MapView(scooters, zones);
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    /** Moves the scooter to the centroid of the nearest parking zone; 409 when there is no parking zone. */
    private void moveToNearestParkingZone(Connection c, ScooterRef scooter, String now) throws SQLException {
        if (scooter == null) throw ApiException.konflikt("Zadanie nie wskazuje hulajnogi.");
        ZoneShape best = null;
        double[] bestCentre = null;
        double bestDistance = Double.MAX_VALUE;
        for (ZoneShape zone : tasks.zones(c)) {
            double[] centre = "parkowanie".equals(zone.typ()) && zone.wielokat().size() >= 3
                    ? Geo.centroid(zone.wielokat()) : null;
            if (centre == null) continue;
            double d = Geo.haversineMeters(scooter.szerokosc(), scooter.dlugosc(), centre[0], centre[1]);
            if (d < bestDistance) {
                bestDistance = d;
                best = zone;
                bestCentre = centre;
            }
        }
        if (best == null) {
            throw ApiException.konflikt("Brak strefy parkowania, do której można przenieść hulajnogę.");
        }
        tasks.moveScooter(c, scooter.id(), bestCentre[0], bestCentre[1], best.id(), now);
    }

    private TaskRow find(Connection c, int taskId) throws SQLException {
        return tasks.findTask(c, taskId).orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono zadania."));
    }

    private ServiceTask view(Connection c, int taskId) throws SQLException {
        TaskRow row = tasks.findTask(c, taskId).orElseThrow(() -> new SQLException("Zadanie zniknęło po zapisie."));
        return toTask(row, tasks.vehicles(c, taskId), null);
    }

    /** Smallest metres to the task's scooter or to a relocation vehicle not delivered yet; null when there is none. */
    static Double distance(TaskRow row, List<VehicleRow> vehicles, double lat, double lng) {
        List<ScooterRef> points = new ArrayList<>();
        if (row.hulajnoga() != null) points.add(row.hulajnoga());
        for (VehicleRow v : vehicles) {
            if (!DELIVERED.equals(v.status())) points.add(v.hulajnoga());
        }
        Double best = null;
        for (ScooterRef p : points) {
            double d = Geo.haversineMeters(lat, lng, p.szerokosc(), p.dlugosc());
            if (best == null || d < best) best = d;
        }
        return best;
    }

    static ServiceTask toTask(TaskRow r, List<VehicleRow> vehicles, Double metres) {
        List<PozycjaRelokacji> items = vehicles.stream()
                .map(v -> new PozycjaRelokacji(scooterDto(v.hulajnoga()), v.status())).toList();
        return new ServiceTask(r.id(), r.typ(), r.priorytet(), r.status(), scooterDto(r.hulajnoga()), items,
                r.zgloszenieId() == null ? null : new ZgloszenieDto(r.zgloszenieId(), r.kategoria()),
                r.strefaId() == null ? null : new StrefaDto(r.strefaId(), r.strefaNazwa()),
                metres == null ? null : (int) Math.round(metres), r.notatka(), r.utworzono(), r.wykonano(),
                r.przypisanyId() == null ? null : new OsobaDto(r.przypisanyId(), r.przypisanyImie()));
    }

    private static HulajnogaDto scooterDto(ScooterRef s) {
        return s == null ? null : new HulajnogaDto(s.id(), s.kodQr(), s.bateria(), s.szerokosc(), s.dlugosc(),
                s.status());
    }

    /** Lower is more urgent: a repair (usterka) beats a relocation, then out of zone, then battery. */
    static int reasonRank(String typ) {
        return switch (typ) {
            case "naprawa" -> 0;
            case "relokacja" -> 1;
            case "poza_strefa" -> 2;
            default -> 3;
        };
    }

    static String reason(String typ) {
        return switch (typ) {
            case "naprawa" -> "usterka";
            case "relokacja" -> "relokacja";
            case "poza_strefa" -> "poza_strefa";
            default -> "bateria";
        };
    }

    static List<String> statusFilter(String raw, Map<String, String> errors) {
        if (raw == null) return OPEN;
        if (raw.equals("otwarte") || raw.equals("w_toku") || raw.equals("wykonane")) return List.of(raw);
        errors.put("status", "Dozwolone wartości: otwarte, w_toku, wykonane.");
        return OPEN;
    }

    static boolean flag(String raw, Map<String, String> errors) {
        String value = trimToNull(raw);
        if (value == null || value.equals("false")) return false;
        if (value.equals("true")) return true;
        errors.put("moje", "Dozwolone wartości: true, false.");
        return false;
    }

    static Double coordinate(String raw, String field, double min, double max, Map<String, String> errors) {
        String value = trimToNull(raw);
        if (value == null) return null;
        try {
            double parsed = Double.parseDouble(value);
            if (Double.isFinite(parsed) && parsed >= min && parsed <= max) return parsed;
        } catch (NumberFormatException ignored) {
            // reported below
        }
        errors.put(field, "Wartość musi być liczbą od " + min + " do " + max + ".");
        return null;
    }

    private static void requireService(CurrentUser user) {
        if (user == null || !user.isService()) throw ApiException.brakUprawnien();
    }

    private static void throwIfInvalid(Map<String, String> errors, String komunikat) {
        if (!errors.isEmpty()) throw ApiException.walidacja(komunikat, errors);
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
