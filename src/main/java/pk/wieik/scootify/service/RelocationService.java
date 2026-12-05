package pk.wieik.scootify.service;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Json;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.RelocationRepository;
import pk.wieik.scootify.repository.RelocationRepository.Pojazd;
import pk.wieik.scootify.repository.RelocationRepository.Zone;
import pk.wieik.scootify.repository.ServiceTaskRepository;
import pk.wieik.scootify.repository.ServiceTaskRepository.ScooterRef;
import pk.wieik.scootify.repository.ServiceTaskRepository.TaskRow;
import pk.wieik.scootify.service.ServiceTaskService.HulajnogaDto;
import pk.wieik.scootify.service.ServiceTaskService.ServiceTask;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * Relocation tasks for the service team: details, pickup of a vehicle into the van, and delivery into the target
 * zone with a control photo and a checklist. Delivering the last vehicle completes the task. Every endpoint needs
 * {@code serwisant} or {@code administrator}; pickup and delivery also need the task to be started by the caller.
 */
public class RelocationService {
    /** Checklist keys the deliverer confirms, with the UI copy from the design. */
    public record ChecklistaPozycja(String klucz, String opis) {}

    /** A relocation vehicle; {@code zdjecie} is the URL of the control photo once delivered, else null. */
    public record PojazdRelokacji(HulajnogaDto hulajnoga, String status, String zdjecie) {}

    /** Target zone; {@code srodek} is the centroid {@code [lat, lng]} (null for an empty polygon). */
    public record StrefaDocelowa(int id, String nazwa, List<double[]> wielokat, double[] srodek) {}

    public record RelocationView(ServiceTask zadanie, StrefaDocelowa strefaDocelowa, List<PojazdRelokacji> pojazdy,
                                 List<ChecklistaPozycja> checklista) {}

    /**
     * Raw delivery form from the multipart request: the photo bytes and their declared type (null when the part is
     * missing), and the text fields as sent.
     */
    public record Delivery(byte[] zdjecie, String zdjecieTyp, String szerokosc, String dlugosc, String checklista) {}

    static final List<ChecklistaPozycja> CHECKLIST = List.of(
            new ChecklistaPozycja("nie_blokuje_chodnika", "Nie blokuje chodnika ani przejścia"),
            new ChecklistaPozycja("stoi_pionowo", "Hulajnoga stoi pionowo"),
            new ChecklistaPozycja("w_strefie", "GPS: pojazd w strefie docelowej"));
    private static final Set<String> CHECKLIST_KEYS = Set.of(
            "nie_blokuje_chodnika", "stoi_pionowo", "w_strefie");
    private static final String DELIVERED = "dostarczona";
    private static final String RACE = "Zadanie zmieniło się w międzyczasie – odśwież listę.";

    private final RelocationRepository relocations;
    private final ServiceTaskRepository tasks;
    private final UploadStore uploads;

    public RelocationService() {
        this(new RelocationRepository(), new ServiceTaskRepository(), new UploadStore());
    }

    RelocationService(RelocationRepository relocations, ServiceTaskRepository tasks, UploadStore uploads) {
        this.relocations = relocations;
        this.tasks = tasks;
        this.uploads = uploads;
    }

    /** {@code GET /api/service/relocations/{taskId}}: any serwisant; 404 unless the task is a relocation. */
    public RelocationView get(CurrentUser user, int taskId) throws SQLException {
        requireService(user);
        try (Connection c = Database.getConnection()) {
            return view(c, taskId);
        }
    }

    /**
     * {@code POST …/vehicles/{scooterId}/pickup}: the vehicle goes into the van ({@code w_vanie}) and the scooter
     * becomes {@code w_serwisie}. The scooter must be available or to be charged (or already in service).
     */
    public RelocationView pickUp(CurrentUser user, int taskId, int scooterId) throws SQLException {
        requireService(user);
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            relocationInProgress(c, taskId, user);
            Pojazd vehicle = vehicle(c, taskId, scooterId);
            if (!"do_pobrania".equals(vehicle.status())) {
                throw ApiException.konflikt(
                        "Hulajnoga nie czeka na pobranie – ma stan „" + vehicle.status() + "”.");
            }
            ScooterRef scooter = vehicle.hulajnoga();
            String from = scooter.status();
            if (!StatusTransitions.W_SERWISIE.equals(from)) {
                if (!StatusTransitions.isAllowed(from, StatusTransitions.W_SERWISIE)) {
                    throw ApiException.konflikt("Hulajnogi nie można pobrać – ma status „" + from + "”.");
                }
                if (!relocations.changeScooterStatus(c, scooterId, from, StatusTransitions.W_SERWISIE, now)) {
                    throw ApiException.konflikt(RACE);
                }
                tasks.insertHistory(c, "hulajnoga", scooterId, from, StatusTransitions.W_SERWISIE, user.id(),
                        "Relokacja: pobrana do vana", now);
            }
            if (!relocations.markPicked(c, taskId, scooterId)) throw ApiException.konflikt(RACE);
            return view(c, taskId);
        });
    }

    /**
     * {@code POST …/vehicles/{scooterId}/deliver}. Order of checks: the form (400), the task and the vehicle (404,
     * 403, 409), the point inside the target zone (422 {@code POZA_STREFA} with the distance to the zone centre).
     * Success stores the photo, moves the scooter to the point and the zone and makes it {@code dostepna}; when no
     * vehicle is left undelivered the task becomes {@code wykonane}. The photo file is removed if anything fails.
     */
    public RelocationView deliver(CurrentUser user, int taskId, int scooterId, Delivery form)
            throws SQLException, IOException {
        requireService(user);
        Map<String, String> errors = new LinkedHashMap<>();
        byte[] photo = form.zdjecie();
        String extension = photoExtension(photo, form.zdjecieTyp(), errors);
        double lat = coordinate(form.szerokosc(), "szerokosc", -90, 90, errors);
        double lng = coordinate(form.dlugosc(), "dlugosc", -180, 180, errors);
        List<String> checked = checklist(form.checklista(), errors);
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe dane dostawy.", errors);

        String now = Timestamps.nowText();
        String name = uploads.save(photo, extension);
        try {
            return Tx.run(c -> {
                TaskRow task = relocationInProgress(c, taskId, user);
                Pojazd vehicle = vehicle(c, taskId, scooterId);
                if (!"w_vanie".equals(vehicle.status())) {
                    String komunikat = DELIVERED.equals(vehicle.status())
                            ? "Hulajnoga jest już dostarczona."
                            : "Najpierw pobierz hulajnogę do vana.";
                    throw ApiException.konflikt(komunikat);
                }
                if (task.strefaId() == null) throw ApiException.konflikt("Zadanie nie ma strefy docelowej.");
                Zone zone = relocations.findZone(c, task.strefaId())
                        .orElseThrow(() -> ApiException.konflikt("Strefa docelowa zadania nie istnieje."));
                if (!Geo.pointInPolygon(lat, lng, zone.wielokat())) {
                    throw ApiException.pozaStrefa(outsideMessage(zone, lat, lng));
                }
                if (!relocations.markDelivered(c, taskId, scooterId, name, lat, lng, Json.toJson(checked), now)) {
                    throw ApiException.konflikt(RACE);
                }
                if (!relocations.placeScooter(c, scooterId, lat, lng, zone.id(), now)) {
                    throw ApiException.konflikt(RACE);
                }
                tasks.insertHistory(c, "hulajnoga", scooterId, StatusTransitions.W_SERWISIE,
                        StatusTransitions.DOSTEPNA, user.id(),
                        "Relokacja: dostarczona do strefy „" + zone.nazwa() + "”", now);
                if (relocations.countUndelivered(c, taskId) == 0) {
                    if (!tasks.complete(c, taskId, user.id(), now)) throw ApiException.konflikt(RACE);
                    tasks.insertHistory(c, "zadanie", taskId, "w_toku", "wykonane", user.id(), null, now);
                }
                return view(c, taskId);
            });
        } catch (SQLException | RuntimeException e) {
            uploads.deleteQuietly(name);
            throw e;
        }
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    /** The relocation, started and assigned to the caller: 404 for other tasks, 409 when not started, 403 otherwise. */
    private TaskRow relocationInProgress(Connection c, int taskId, CurrentUser user) throws SQLException {
        TaskRow task = relocation(c, taskId);
        if (!"w_toku".equals(task.status())) {
            throw ApiException.konflikt("Relokację trzeba najpierw rozpocząć (status „w_toku”).");
        }
        if (!Objects.equals(task.przypisanyId(), user.id())) {
            throw ApiException.brakUprawnien("Zadanie realizuje inny serwisant.");
        }
        return task;
    }

    private TaskRow relocation(Connection c, int taskId) throws SQLException {
        TaskRow task = tasks.findTask(c, taskId)
                .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono zadania."));
        if (!"relokacja".equals(task.typ())) throw ApiException.nieZnaleziono("Nie znaleziono relokacji.");
        return task;
    }

    private Pojazd vehicle(Connection c, int taskId, int scooterId) throws SQLException {
        return relocations.findVehicle(c, taskId, scooterId)
                .orElseThrow(() -> ApiException.nieZnaleziono("Nie ma takiej hulajnogi w tym zadaniu."));
    }

    private RelocationView view(Connection c, int taskId) throws SQLException {
        TaskRow task = relocation(c, taskId);
        ServiceTask zadanie = ServiceTaskService.toTask(task, tasks.vehicles(c, taskId), null);
        StrefaDocelowa strefa = null;
        if (task.strefaId() != null) {
            Optional<Zone> zone = relocations.findZone(c, task.strefaId());
            if (zone.isPresent()) {
                List<double[]> polygon = zone.get().wielokat();
                strefa = new StrefaDocelowa(zone.get().id(), zone.get().nazwa(), polygon, Geo.centroid(polygon));
            }
        }
        List<PojazdRelokacji> pojazdy = new ArrayList<>();
        for (Pojazd v : relocations.vehicles(c, taskId)) {
            ScooterRef s = v.hulajnoga();
            pojazdy.add(new PojazdRelokacji(
                    new HulajnogaDto(s.id(), s.kodQr(), s.bateria(), s.szerokosc(), s.dlugosc(), s.status()),
                    v.status(), v.zdjecie() == null ? null : "/api/uploads/" + v.zdjecie()));
        }
        return new RelocationView(zadanie, strefa, pojazdy, CHECKLIST);
    }

    /** Distance from the point to the zone centre, in whole metres, is part of the message (absent for no polygon). */
    static String outsideMessage(Zone zone, double lat, double lng) {
        double[] centre = Geo.centroid(zone.wielokat());
        String distance = centre == null ? ""
                : " (" + Math.round(Geo.haversineMeters(lat, lng, centre[0], centre[1])) + " m od jej środka)";
        return "Hulajnoga jest poza strefą docelową „" + zone.nazwa() + "”" + distance + ".";
    }

    /** "jpg" or "png" when the magic bytes and the declared type agree on JPEG or PNG; otherwise a 400 error. */
    static String photoExtension(byte[] data, String declaredType, Map<String, String> errors) {
        if (data == null || data.length == 0) {
            errors.put("zdjecie", "Plik jest wymagany.");
            return null;
        }
        if (data.length > UploadStore.MAX_BYTES) {
            errors.put("zdjecie", "Zdjęcie może mieć najwyżej 5 MB.");
            return null;
        }
        String extension = UploadStore.detectExtension(data);
        String type = declaredType == null ? "" : declaredType.toLowerCase(Locale.ROOT).trim();
        boolean declaredOk = type.equals("image/jpeg") || type.equals("image/png");
        if (extension == null || !declaredOk || type.equals("image/png") != extension.equals("png")) {
            errors.put("zdjecie", "Dozwolone są tylko zdjęcia JPEG lub PNG.");
            return null;
        }
        return extension;
    }

    /** A required coordinate: present, a finite number, within the range. */
    static double coordinate(String raw, String field, double min, double max, Map<String, String> errors) {
        String value = raw == null ? "" : raw.trim();
        if (value.isEmpty()) {
            errors.put(field, "Podaj współrzędną.");
            return 0;
        }
        try {
            double parsed = Double.parseDouble(value);
            if (Double.isFinite(parsed) && parsed >= min && parsed <= max) return parsed;
        } catch (NumberFormatException ignored) {
            // reported below
        }
        errors.put(field, "Wartość musi być liczbą od " + min + " do " + max + ".");
        return 0;
    }

    /**
     * The JSON array of checklist keys: every known key at least once, nothing else. Returns the keys in
     * first-seen order; null when invalid (the reason is in {@code errors}).
     */
    static List<String> checklist(String raw, Map<String, String> errors) {
        if (raw == null || raw.isBlank()) {
            errors.put("checklista", "Potwierdź punkty listy kontrolnej.");
            return null;
        }
        JsonElement parsed;
        try {
            parsed = JsonParser.parseString(raw);
        } catch (JsonParseException e) {
            errors.put("checklista", "Oczekiwano tablicy JSON z kluczami punktów.");
            return null;
        }
        if (!parsed.isJsonArray()) {
            errors.put("checklista", "Oczekiwano tablicy JSON z kluczami punktów.");
            return null;
        }
        Set<String> keys = new LinkedHashSet<>();
        for (JsonElement item : parsed.getAsJsonArray()) {
            if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()
                    || !CHECKLIST_KEYS.contains(item.getAsString())) {
                errors.put("checklista", "Nieznany punkt listy kontrolnej.");
                return null;
            }
            keys.add(item.getAsString());
        }
        if (!keys.containsAll(CHECKLIST_KEYS)) {
            errors.put("checklista", "Potwierdź wszystkie punkty listy kontrolnej.");
            return null;
        }
        return List.copyOf(keys);
    }

    private static void requireService(CurrentUser user) {
        if (user == null || !user.isService()) throw ApiException.brakUprawnien();
    }
}
