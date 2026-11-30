package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.repository.ReportRepository;
import pk.wieik.scootify.repository.ReportRepository.NewReport;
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

    public record CreateRequest(Integer hulajnogaId, String kodQr, String kategoria, String opis, Boolean niezdatna) {}

    public record ScooterDto(int id, String kodQr) {}

    public record Report(int id, ScooterDto hulajnoga, String kategoria, String opis, boolean niezdatna,
                         String priorytet, String status, String zdjecie, String utworzono) {}

    /** A stored upload ready to be streamed. */
    public record Upload(Path file, String contentType) {}

    private final ReportRepository repository;
    private final UploadStore uploads;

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

    private static ApiException photoError(String message) {
        return ApiException.walidacja(message, Map.of("zdjecie", message));
    }

    private static Report toReport(ReportRow r) {
        return new Report(r.id(), new ScooterDto(r.hulajnogaId(), r.kodQr()), r.kategoria(), r.opis(), r.niezdatna(),
                r.priorytet(), r.status(), r.zdjecie(), r.utworzono());
    }
}
