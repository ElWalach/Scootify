package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.RentalRepository;
import pk.wieik.scootify.repository.RentalRepository.ScooterState;
import pk.wieik.scootify.repository.ScooterQuery;
import pk.wieik.scootify.repository.ScooterRepository;
import pk.wieik.scootify.repository.ScooterRepository.AdminData;
import pk.wieik.scootify.repository.ScooterRepository.AdminExtras;
import pk.wieik.scootify.repository.ScooterRepository.CatalogRow;
import pk.wieik.scootify.repository.ScooterRepository.HistoryRow;
import pk.wieik.scootify.repository.ScooterRepository.Visibility;
import pk.wieik.scootify.service.ScooterService.Model;
import pk.wieik.scootify.service.ScooterService.Strefa;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

/** Admin fleet management: validated scooter CRUD, status changes with history, history listing. */
public class AdminScooterService {
    /** Body of POST/PUT {@code /api/admin/scooters}; every field is validated here, never trusted. */
    public record ScooterInput(String kodQr, Integer modelId, String numerSeryjny, String dataZakupu,
                               Integer strefaId, Integer bateria, Double szerokosc, Double dlugosc, String status) {}

    /** Body of PATCH {@code /api/admin/scooters/{id}/status}. */
    public record StatusInput(String status, String notatka) {}

    public record AdminScooter(int id, String kodQr, String status, int bateria, double szerokosc, double dlugosc,
                               double zasiegKm, Model model, Strefa strefa, String numerSeryjny, String dataZakupu,
                               boolean online, String ostatniPrzejazd, int otwarteZgloszenia, Integer odleglosc) {}

    public record Zmienil(int id, String login) {}

    public record HistoryEntry(int id, String zStatusu, String naStatus, Zmienil zmienil, String notatka,
                               String zmieniono) {}

    static final int MAX_CODE = 32;
    static final int MAX_SERIAL = 64;
    static final int MAX_NOTE = 500;
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9_-]+");
    /** Statuses an admin may give a brand-new scooter ({@code w_uzyciu}/{@code zarezerwowana} need a user). */
    private static final Set<String> CREATE_STATUSES = Set.of("dostepna", "do_naladowania", "w_serwisie");

    private final ScooterRepository scooters;
    private final RentalRepository rentals;

    public AdminScooterService() {
        this(new ScooterRepository(), new RentalRepository());
    }

    public AdminScooterService(ScooterRepository scooters, RentalRepository rentals) {
        this.scooters = scooters;
        this.rentals = rentals;
    }

    // ---- reads -----------------------------------------------------------------------------------------------

    public Page<AdminScooter> search(ScooterQuery query, String text) throws SQLException {
        var result = scooters.searchAdmin(query, text);
        Map<Integer, AdminExtras> extras = scooters.findAdminExtras(result.rows().stream().map(CatalogRow::id).toList());
        List<AdminScooter> items = result.rows().stream().map(r -> toAdmin(r, extras.get(r.id()))).toList();
        return Page.of(items, new PageRequest(query.strona(), query.liczba()), result.total());
    }

    public AdminScooter get(int id) throws SQLException {
        CatalogRow row = scooters.findById(id, Visibility.EVERYTHING).orElseThrow(AdminScooterService::notFound);
        return toAdmin(row, scooters.findAdminExtras(List.of(id)).get(id));
    }

    public Page<HistoryEntry> history(int id, PageRequest page) throws SQLException {
        if (!scooters.exists(id)) throw notFound();
        var result = scooters.findHistory(id, page.offset(), page.liczba());
        List<HistoryEntry> items = result.rows().stream().map(AdminScooterService::toEntry).toList();
        return Page.of(items, page, result.total());
    }

    // ---- writes ----------------------------------------------------------------------------------------------

    public AdminScooter create(ScooterInput in, int adminId) throws SQLException {
        Validated v = validate(in, true);
        String now = Timestamps.nowText();
        int id = inTransaction(c -> {
            checkReferences(c, v.data(), new LinkedHashMap<>());
            String code = v.data().kodQr() != null ? v.data().kodQr() : scooters.nextCode(c);
            checkUnique(c, code, v.data().numerSeryjny(), 0);
            int newId = scooters.insert(c, v.data().withCode(code), now);
            rentals.addScooterHistory(c, newId, null, v.data().status(), adminId, "Dodanie hulajnogi", now);
            return newId;
        });
        return get(id);
    }

    /** Full update of the form fields. The status can only be changed through {@link #changeStatus}. */
    public AdminScooter update(int id, ScooterInput in) throws SQLException {
        Validated v = validate(in, false);
        String now = Timestamps.nowText();
        inTransaction(c -> {
            ScooterState current = rentals.findScooter(c, id).orElseThrow(AdminScooterService::notFound);
            Map<String, String> errors = new LinkedHashMap<>();
            if (v.data().status() != null && !v.data().status().equals(current.effectiveStatus(now))) {
                errors.put("status", "Status zmienia się osobno: PATCH /api/admin/scooters/{id}/status.");
            }
            checkReferences(c, v.data(), errors);
            String code = v.data().kodQr() != null ? v.data().kodQr() : currentCode(c, id);
            checkUnique(c, code, v.data().numerSeryjny(), id);
            scooters.update(c, id, v.data().withCode(code), now);
        });
        return get(id);
    }

    public void delete(int id) throws SQLException {
        inTransaction(c -> {
            ScooterState state = rentals.findScooter(c, id).orElseThrow(AdminScooterService::notFound);
            if ("w_uzyciu".equals(state.status()) || scooters.hasActiveRide(c, id)) {
                throw ApiException.konflikt("Hulajnoga jest w użyciu – nie można jej usunąć.");
            }
            if (scooters.hasRides(c, id)) {
                throw ApiException.konflikt(
                        "Hulajnoga ma historię przejazdów – zmień status na W serwisie zamiast usuwać.");
            }
            scooters.deleteHistory(c, id);
            try {
                scooters.delete(c, id);
            } catch (SQLException e) {
                if (e.getMessage() != null && e.getMessage().contains("FOREIGN KEY")) {
                    throw ApiException.konflikt("Hulajnoga ma powiązane zgłoszenia lub zadania serwisowe "
                            + "– zmień status na W serwisie zamiast usuwać.");
                }
                throw e;
            }
        });
    }

    public AdminScooter changeStatus(int id, StatusInput in, int adminId) throws SQLException {
        String to = in.status() == null ? null : in.status().trim();
        if (to == null || to.isEmpty()) {
            throw ApiException.walidacja("Nieprawidłowy status.", Map.of("status", "Status jest wymagany."));
        }
        if (!StatusTransitions.isStatus(to)) {
            throw ApiException.walidacja("Nieprawidłowy status.", Map.of("status",
                    "Dozwolone wartości: " + String.join(", ", new TreeSet<>(StatusTransitions.all())) + "."));
        }
        String note = in.notatka() == null ? null : in.notatka().trim();
        if (note != null && note.length() > MAX_NOTE) {
            throw ApiException.walidacja("Nieprawidłowa notatka.", Map.of("notatka", "Maksymalnie " + MAX_NOTE + " znaków."));
        }
        if (note != null && note.isEmpty()) note = null;
        String finalNote = note;
        String now = Timestamps.nowText();

        inTransaction(c -> {
            ScooterState state = rentals.findScooter(c, id).orElseThrow(AdminScooterService::notFound);
            String from = state.effectiveStatus(now);
            if (from.equals(to)) throw ApiException.konflikt("Hulajnoga ma już status „" + to + "”.");
            if (to.equals("w_uzyciu")) {
                throw ApiException.konflikt("Status „w_uzyciu” ustawia rozpoczęcie przejazdu – nie można go nadać ręcznie.");
            }
            if (to.equals("zarezerwowana")) {
                throw ApiException.konflikt("Rezerwację tworzy klient – nie można jej ustawić ręcznie.");
            }
            if (!StatusTransitions.isAllowed(from, to)) {
                throw ApiException.konflikt("Zmiana statusu z „" + from + "” na „" + to + "” jest niedozwolona. Dozwolone: "
                        + String.join(", ", new TreeSet<>(StatusTransitions.allowedFrom(from))) + ".");
            }
            if (scooters.hasActiveRide(c, id)) {
                throw ApiException.konflikt("Hulajnoga ma trwający przejazd – najpierw zakończ przejazd.");
            }
            if (!scooters.changeStatus(c, id, state.status(), to, now)) {
                throw ApiException.konflikt("Status hulajnogi zmienił się w międzyczasie – spróbuj ponownie.");
            }
            rentals.addScooterHistory(c, id, from, to, adminId, finalNote, now);
        });
        return get(id);
    }

    // ---- validation ------------------------------------------------------------------------------------------

    private record Validated(AdminData data) {}

    /** Field-level validation without touching the DB; {@code status} is null on update when absent. */
    private static Validated validate(ScooterInput in, boolean create) {
        Map<String, String> errors = new LinkedHashMap<>();

        String code = trimToNull(in.kodQr());
        if (code != null && (code.length() > MAX_CODE || !CODE.matcher(code).matches())) {
            errors.put("kodQr", "Dozwolone litery, cyfry, „-” i „_”, maksymalnie " + MAX_CODE + " znaków.");
        }
        String serial = trimToNull(in.numerSeryjny());
        if (serial == null) {
            errors.put("numerSeryjny", "Numer seryjny jest wymagany.");
        } else if (serial.length() > MAX_SERIAL) {
            errors.put("numerSeryjny", "Maksymalnie " + MAX_SERIAL + " znaków.");
        }
        String date = trimToNull(in.dataZakupu());
        if (date == null) {
            errors.put("dataZakupu", "Data zakupu jest wymagana.");
        } else {
            try {
                if (LocalDate.parse(date).isAfter(Timestamps.now().toLocalDate())) {
                    errors.put("dataZakupu", "Data zakupu nie może być z przyszłości.");
                }
            } catch (DateTimeParseException e) {
                errors.put("dataZakupu", "Oczekiwano daty w formacie RRRR-MM-DD.");
            }
        }
        if (in.modelId() == null || in.modelId() < 1) errors.put("modelId", "Wybierz model.");
        if (in.strefaId() == null || in.strefaId() < 1) errors.put("strefaId", "Wybierz strefę.");
        if (in.bateria() == null || in.bateria() < 0 || in.bateria() > 100) {
            errors.put("bateria", "Poziom baterii musi być liczbą od 0 do 100.");
        }
        if (in.szerokosc() == null || !Double.isFinite(in.szerokosc()) || in.szerokosc() < -90 || in.szerokosc() > 90) {
            errors.put("szerokosc", "Szerokość geograficzna musi być liczbą od -90 do 90.");
        }
        if (in.dlugosc() == null || !Double.isFinite(in.dlugosc()) || in.dlugosc() < -180 || in.dlugosc() > 180) {
            errors.put("dlugosc", "Długość geograficzna musi być liczbą od -180 do 180.");
        }
        String status = trimToNull(in.status());
        if (create) {
            if (status == null) status = "dostepna";
            if (!CREATE_STATUSES.contains(status)) {
                errors.put("status", "Nowa hulajnoga może mieć status: " + String.join(", ", new TreeSet<>(CREATE_STATUSES)) + ".");
            }
        }
        throwIfInvalid(errors);
        return new Validated(new AdminData(code, in.modelId(), serial, date, in.strefaId(), in.bateria(),
                in.szerokosc(), in.dlugosc(), status));
    }

    private void checkReferences(Connection c, AdminData d, Map<String, String> errors) throws SQLException {
        if (!scooters.modelExists(c, d.modelId())) errors.put("modelId", "Nie ma takiego modelu.");
        if (!scooters.zoneExists(c, d.strefaId())) errors.put("strefaId", "Nie ma takiej strefy.");
        throwIfInvalid(errors);
    }

    /** Unique code / serial (case-insensitive) → 409 KONFLIKT naming the offending fields in {@code pola}. */
    private void checkUnique(Connection c, String code, String serial, int exceptId) throws SQLException {
        Map<String, String> taken = new LinkedHashMap<>();
        if (scooters.codeTaken(c, code, exceptId)) taken.put("kodQr", "Ten kod QR jest już zajęty.");
        if (scooters.serialTaken(c, serial, exceptId)) taken.put("numerSeryjny", "Ten numer seryjny jest już zajęty.");
        if (!taken.isEmpty()) {
            throw ApiException.konflikt("Hulajnoga o takim kodzie lub numerze seryjnym już istnieje.", taken);
        }
    }

    private String currentCode(Connection c, int id) throws SQLException {
        try (var ps = c.prepareStatement("SELECT kod_qr FROM hulajnogi WHERE id = ?")) {
            ps.setInt(1, id);
            try (var rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static void throwIfInvalid(Map<String, String> errors) {
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe dane hulajnogi.", errors);
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }

    // ---- mapping ---------------------------------------------------------------------------------------------

    private static ApiException notFound() {
        return ApiException.nieZnaleziono("Nie znaleziono hulajnogi.");
    }

    private static AdminScooter toAdmin(CatalogRow r, AdminExtras extras) {
        AdminExtras e = extras == null ? new AdminExtras(null, 0) : extras;
        return new AdminScooter(r.id(), r.kodQr(), r.status(), r.bateria(), r.szerokosc(), r.dlugosc(),
                ScooterService.zasiegKm(r), new Model(r.modelId(), r.producent(), r.modelNazwa(), r.maxPredkosc()),
                new Strefa(r.strefaId(), r.strefaNazwa(), r.strefaTyp()), r.numerSeryjny(), r.dataZakupu(),
                r.online(), e.ostatniPrzejazd(), e.otwarteZgloszenia(), r.odleglosc());
    }

    private static HistoryEntry toEntry(HistoryRow r) {
        Zmienil by = r.zmienilId() == null ? null : new Zmienil(r.zmienilId(), r.zmienilLogin());
        return new HistoryEntry(r.id(), r.zStatusu(), r.naStatus(), by, r.notatka(), r.zmieniono());
    }

    // ---- transaction helper ----------------------------------------------------------------------------------

    private interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private interface VoidWork {
        void run(Connection connection) throws SQLException;
    }

    private void inTransaction(VoidWork work) throws SQLException {
        inTransaction(c -> {
            work.run(c);
            return null;
        });
    }

    /** One {@code BEGIN IMMEDIATE} transaction (same approach as {@code RentalService}): writers queue on the lock. */
    private <T> T inTransaction(Work<T> work) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            try (Statement st = connection.createStatement()) {
                st.execute("BEGIN IMMEDIATE");
            }
            try {
                T result = work.run(connection);
                try (Statement st = connection.createStatement()) {
                    st.execute("COMMIT");
                }
                return result;
            } catch (Throwable t) {
                try (Statement st = connection.createStatement()) {
                    st.execute("ROLLBACK");
                } catch (SQLException rollbackFailure) {
                    t.addSuppressed(rollbackFailure);
                }
                throw t;
            }
        }
    }
}
