package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.repository.ReportRepository;
import pk.wieik.scootify.repository.ReportRepository.AdminRow;
import pk.wieik.scootify.repository.ReportRepository.Filter;
import pk.wieik.scootify.repository.ReportRepository.HistoryRow;
import pk.wieik.scootify.repository.ReportRepository.NewReport;
import pk.wieik.scootify.repository.ReportRepository.Person;
import pk.wieik.scootify.repository.ReportRepository.ReportRow;
import pk.wieik.scootify.repository.ReportRepository.ScooterRef;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Client fault reports: validation, automatic priority, photo attachment and access rules. */
public class ReportService {
    public static final int MAX_OPIS = 1000;
    static final Set<String> KATEGORIE = Set.of("bateria", "hamulec", "opona", "oswietlenie", "kod_qr", "inne");
    /** The four report statuses exactly as stored in {@code zgloszenia.status}. */
    public static final Set<String> STATUSY = Set.of("nowe", "przypisane", "w_naprawie", "rozwiazane");
    /** Report priorities exactly as stored in {@code zgloszenia.priorytet}. */
    public static final Set<String> PRIORYTETY = Set.of("niski", "sredni", "wysoki", "pilne");

    public record CreateRequest(Integer hulajnogaId, String kodQr, String kategoria, String opis, Boolean niezdatna) {}

    public record ScooterDto(int id, String kodQr) {}

    public record Report(int id, ScooterDto hulajnoga, String kategoria, String opis, boolean niezdatna,
                         String priorytet, String status, String zdjecie, String utworzono) {}

    /** Reporter or assignee as shown to staff. */
    public record Osoba(int id, String imieNazwisko) {}

    /** Staff view of a report: names instead of ids, photo as the URL {@code /api/uploads/{name}}. */
    public record AdminReport(int id, ScooterDto hulajnoga, String kategoria, String opis, boolean niezdatna,
                              String priorytet, String status, Osoba zglaszajacy, Osoba przypisany, String zdjecie,
                              String utworzono) {}

    public record Zmienil(int id, String login) {}

    public record HistoriaWpis(int id, String zStatusu, String naStatus, Zmienil zmienil, String notatka,
                               String zmieniono) {}

    /** {@link AdminReport} fields plus the status history ({@code historia}, oldest first). */
    public record AdminReportDetail(int id, ScooterDto hulajnoga, String kategoria, String opis, boolean niezdatna,
                                    String priorytet, String status, Osoba zglaszajacy, Osoba przypisany,
                                    String zdjecie, String utworzono, List<HistoriaWpis> historia) {}

    /** A stored upload ready to be streamed. */
    public record Upload(Path file, String contentType) {}

    private final ReportRepository repository;
    private final UploadStore uploads;
    private final TaskGenerator tasks = new TaskGenerator();

    public ReportService() {
        this(new ReportRepository(), new UploadStore());
    }

    public ReportService(ReportRepository repository, UploadStore uploads) {
        this.repository = repository;
        this.uploads = uploads;
    }

    /** hamulec → pilne; opona, oswietlenie → wysoki; bateria → sredni; kod_qr, inne → niski; niezdatna ≥ wysoki. */
    public static String priority(String kategoria, boolean niezdatna) {
        String base = switch (kategoria) {
            case "hamulec" -> "pilne";
            case "opona", "oswietlenie" -> "wysoki";
            case "bateria" -> "sredni";
            default -> "niski";
        };
        if (niezdatna && (base.equals("niski") || base.equals("sredni"))) return "wysoki";
        return base;
    }

    public Report create(CurrentUser user, CreateRequest req) throws SQLException {
        Map<String, String> errors = new LinkedHashMap<>();
        String kategoria = req.kategoria() == null ? null : req.kategoria().trim();
        if (kategoria == null || !KATEGORIE.contains(kategoria)) {
            errors.put("kategoria", "Wybierz jedną z kategorii: bateria, hamulec, opona, oswietlenie, kod_qr, inne.");
        }
        String opis = req.opis() == null || req.opis().isBlank() ? null : req.opis().trim();
        if (opis != null && opis.length() > MAX_OPIS) {
            errors.put("opis", "Opis może mieć najwyżej " + MAX_OPIS + " znaków.");
        } else if (opis == null && "inne".equals(kategoria)) {
            errors.put("opis", "Opisz usterkę dla kategorii „inne”.");
        }
        String kodQr = req.kodQr() == null || req.kodQr().isBlank() ? null : req.kodQr().trim();
        if (req.hulajnogaId() == null && kodQr == null) {
            errors.put("hulajnogaId", "Podaj hulajnogaId lub kodQr.");
        }
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe zgłoszenie.", errors);

        ScooterRef scooter = resolveScooter(req.hulajnogaId(), kodQr);
        boolean niezdatna = Boolean.TRUE.equals(req.niezdatna());
        ReportRow row = repository.create(new NewReport(scooter.id(), user.id(), kategoria, opis, niezdatna,
                priority(kategoria, niezdatna)));
        tasks.generate();
        return toReport(row);
    }

    private ScooterRef resolveScooter(Integer id, String kodQr) throws SQLException {
        Optional<ScooterRef> byId = id == null ? Optional.empty() : repository.findScooterById(id);
        Optional<ScooterRef> byQr = kodQr == null ? Optional.empty() : repository.findScooterByQr(kodQr);
        if (id != null && byId.isEmpty() || kodQr != null && byQr.isEmpty()) {
            throw ApiException.nieZnaleziono("Nie znaleziono hulajnogi.");
        }
        if (byId.isPresent() && byQr.isPresent() && byId.get().id() != byQr.get().id()) {
            throw ApiException.walidacja("hulajnogaId i kodQr wskazują różne hulajnogi.",
                    Map.of("kodQr", "Kod QR nie pasuje do hulajnogaId."));
        }
        return byId.orElseGet(byQr::orElseThrow);
    }

    public Page<Report> mine(CurrentUser user, PageRequest page) throws SQLException {
        var result = repository.findByReporter(user.id(), page.liczba(), page.offset());
        List<Report> items = result.rows().stream().map(ReportService::toReport).toList();
        return Page.of(items, page, result.total());
    }

    public Optional<ScooterDto> lastScooter(CurrentUser user) throws SQLException {
        return repository.findLastRiddenScooter(user.id()).map(s -> new ScooterDto(s.id(), s.kodQr()));
    }

    /**
     * Stores {@code data} as the report's photo (replacing an earlier one). Owner or staff only. The declared
     * content type and the magic bytes must both say JPEG or PNG.
     */
    public Report attachPhoto(CurrentUser user, int reportId, byte[] data, String declaredType)
            throws SQLException, IOException {
        ReportRow row = repository.findById(reportId)
                .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono zgłoszenia."));
        if (row.zglaszajacyId() != user.id() && !user.isService()) {
            throw ApiException.brakUprawnien("Zdjęcie może dodać tylko autor zgłoszenia.");
        }
        if (data.length == 0) throw photoError("Plik jest pusty.");
        if (data.length > UploadStore.MAX_BYTES) throw photoError("Zdjęcie może mieć najwyżej 5 MB.");
        String extension = UploadStore.detectExtension(data);
        String type = declaredType == null ? "" : declaredType.toLowerCase(Locale.ROOT).trim();
        if (extension == null || !(type.equals("image/jpeg") || type.equals("image/png"))
                || type.equals("image/png") != extension.equals("png")) {
            throw photoError("Dozwolone są tylko zdjęcia JPEG lub PNG.");
        }

        String name = uploads.save(data, extension);
        try {
            repository.replacePhoto(reportId, name).ifPresent(uploads::deleteQuietly);
        } catch (SQLException | RuntimeException e) {
            uploads.deleteQuietly(name);
            throw e;
        }
        return toReport(repository.findById(reportId).orElseThrow());
    }

    /** Owner of a report referencing {@code name}, or staff; 404 when the file doesn't exist. */
    public Upload openUpload(CurrentUser user, String name) throws SQLException {
        if (!UploadStore.isValidName(name)) throw ApiException.nieZnaleziono("Nie znaleziono pliku.");
        if (!user.isService() && !repository.isPhotoOwnedBy(name, user.id())) {
            throw ApiException.brakUprawnien("Brak dostępu do tego pliku.");
        }
        Path file = uploads.resolve(name);
        if (!Files.isRegularFile(file)) throw ApiException.nieZnaleziono("Nie znaleziono pliku.");
        return new Upload(file, UploadStore.contentType(name));
    }

    /**
     * Staff listing ({@code GET /api/reports}), newest first. Filters are validated before the query; blank values
     * count as absent. Administrator and serwisant only.
     */
    public Page<AdminReport> list(CurrentUser actor, String status, String priorytet, String hulajnoga,
                                  String przypisany, PageRequest page) throws SQLException {
        requireStaff(actor);
        Map<String, String> errors = new LinkedHashMap<>();
        String st = blankToNull(status);
        if (st != null && !STATUSY.contains(st)) {
            errors.put("status", "Dozwolone wartości: nowe, przypisane, w_naprawie, rozwiazane.");
        }
        String pr = blankToNull(priorytet);
        if (pr != null && !PRIORYTETY.contains(pr)) {
            errors.put("priorytet", "Dozwolone wartości: niski, sredni, wysoki, pilne.");
        }
        Integer scooterId = positiveId(hulajnoga, "hulajnoga", errors);
        Integer assigneeId = positiveId(przypisany, "przypisany", errors);
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe parametry filtrowania.", errors);

        ReportRepository.AdminRows result = repository.findAdmin(new Filter(st, pr, scooterId, assigneeId),
                page.liczba(), page.offset());
        return Page.of(result.rows().stream().map(ReportService::toAdmin).toList(), page, result.total());
    }

    /** Detail with the status history ({@code GET /api/reports/{id}}); administrator and serwisant only. */
    public AdminReportDetail detail(CurrentUser actor, int id) throws SQLException {
        requireStaff(actor);
        AdminRow row = repository.findAdmin(id).orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono zgłoszenia."));
        return toDetail(row, repository.history(id));
    }

    public static AdminReportDetail toDetail(AdminRow r, List<HistoryRow> history) {
        AdminReport base = toAdmin(r);
        return new AdminReportDetail(base.id(), base.hulajnoga(), base.kategoria(), base.opis(), base.niezdatna(),
                base.priorytet(), base.status(), base.zglaszajacy(), base.przypisany(), base.zdjecie(),
                base.utworzono(), history.stream().map(ReportService::historia).toList());
    }

    static AdminReport toAdmin(AdminRow r) {
        return new AdminReport(r.id(), new ScooterDto(r.hulajnogaId(), r.kodQr()), r.kategoria(), r.opis(),
                r.niezdatna(), r.priorytet(), r.status(), osoba(r.zglaszajacy()), osoba(r.przypisany()),
                r.zdjecie() == null ? null : "/api/uploads/" + r.zdjecie(), r.utworzono());
    }

    private static HistoriaWpis historia(HistoryRow h) {
        Zmienil by = h.zmienilId() == null ? null : new Zmienil(h.zmienilId(), h.zmienilLogin());
        return new HistoriaWpis(h.id(), h.zStatusu(), h.naStatus(), by, h.notatka(), h.zmieniono());
    }

    private static Osoba osoba(Person p) {
        return p == null ? null : new Osoba(p.id(), p.imieNazwisko());
    }

    private static void requireStaff(CurrentUser actor) {
        if (actor == null || !actor.isService()) throw ApiException.brakUprawnien();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }

    private static Integer positiveId(String raw, String field, Map<String, String> errors) {
        String value = blankToNull(raw);
        if (value == null) return null;
        try {
            int id = Integer.parseInt(value);
            if (id >= 1) return id;
        } catch (NumberFormatException notANumber) {
            // reported below
        }
        errors.put(field, "Wartość musi być dodatnią liczbą całkowitą.");
        return null;
    }

    private static ApiException photoError(String message) {
        return ApiException.walidacja(message, Map.of("zdjecie", message));
    }

    private static Report toReport(ReportRow r) {
        return new Report(r.id(), new ScooterDto(r.hulajnogaId(), r.kodQr()), r.kategoria(), r.opis(), r.niezdatna(),
                r.priorytet(), r.status(), r.zdjecie(), r.utworzono());
    }
}
