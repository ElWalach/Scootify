package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.OnSiteRepository;
import pk.wieik.scootify.repository.OnSiteRepository.DiagnosticRow;
import pk.wieik.scootify.repository.OnSiteRepository.OpenReportRow;
import pk.wieik.scootify.repository.OnSiteRepository.Ref;
import pk.wieik.scootify.repository.OnSiteRepository.ScooterRow;
import pk.wieik.scootify.repository.ReportRepository;
import pk.wieik.scootify.repository.ServiceTaskRepository;
import pk.wieik.scootify.repository.ServiceTaskRepository.TaskRow;
import pk.wieik.scootify.service.ServiceTaskService.OsobaDto;
import pk.wieik.scootify.service.ServiceTaskService.ServiceTask;
import pk.wieik.scootify.service.ServiceTaskService.StrefaDto;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * On-site work of the service team on one scooter: lookup by QR code with its open tasks and reports, battery swap,
 * pick-up to the workshop and simulated remote diagnostics. Every action runs in one {@link Tx} transaction and
 * writes its {@code historia_statusow} rows. Serwisant or administrator only.
 */
public class OnSiteService {
    static final int FULL_BATTERY = 100;
    /** Share of simulated diagnostic runs that pass, in percent. */
    static final int PASS_PERCENT = 85;
    static final Set<String> TESTS = Set.of("sygnal", "swiatla", "blokada", "hamulec");
    static final String WYMIANA_BATERII = "Wymiana baterii";
    static final String ODBIOR_DO_SERWISU = "Odbiór do serwisu";
    private static final String CHANGED = "Dane zmieniły się w międzyczasie – odśwież widok.";

    /** Scooter model as shown in the scooter detail. */
    public record ModelDto(int id, String producent, String nazwa) {}

    /** A report of the scooter that is not resolved yet; {@code przypisany} is null when nobody holds it. */
    public record OtwarteZgloszenie(int id, String kategoria, String opis, String priorytet, String status,
                                    boolean niezdatna, OsobaDto przypisany, String utworzono) {}

    /**
     * The scooter with its open tasks ({@code zadania}, the same shape as the task list) and unresolved reports
     * ({@code zgloszenia}).
     */
    public record ScooterDetail(int id, String kodQr, String status, int bateria, double szerokosc, double dlugosc,
                                ModelDto model, StrefaDto strefa, List<ServiceTask> zadania,
                                List<OtwarteZgloszenie> zgloszenia) {}

    /** Result of a simulated test; {@code wynik} is {@code ok} or {@code blad}. */
    public record TestWynik(String test, String wynik, String komunikat, String wykonano) {}

    /** One entry of the diagnostics history. */
    public record WpisDiagnostyki(int id, String test, String wynik, OsobaDto serwisant, String wykonano) {}

    private final OnSiteRepository onSite = new OnSiteRepository();
    private final ServiceTaskRepository tasks = new ServiceTaskRepository();
    private final ReportRepository reports = new ReportRepository();
    private final TaskGenerator generator = new TaskGenerator();
    private final Random random;

    public OnSiteService() {
        this(new Random());
    }

    /** The random source decides the simulated results; tests inject a seeded one. */
    OnSiteService(Random random) {
        this.random = random;
    }

    /**
     * {@code GET /api/service/scooters/by-code/{kodQr}}: the scooter with its open tasks and unresolved reports. The
     * automatic task rules run first, as on the task list.
     */
    public ScooterDetail byCode(CurrentUser user, String kodQr) throws SQLException {
        requireService(user);
        generator.generate();
        return Tx.run(c -> {
            ScooterRow scooter = onSite.findScooterByQr(c, kodQr.trim()).orElseThrow(
                    () -> ApiException.nieZnaleziono("Nie znaleziono hulajnogi o tym kodzie QR."));
            return detail(c, scooter);
        });
    }

    /**
     * {@code POST …/battery-swap}: battery 100; a {@code do_naladowania} scooter becomes {@code dostepna}, others keep
     * their status. Open {@code bateria} tasks of the scooter are completed. 409 while the scooter is in a ride.
     */
    public ScooterDetail batterySwap(CurrentUser user, int scooterId) throws SQLException {
        requireService(user);
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            ScooterRow scooter = scooter(c, scooterId);
            String from = scooter.status();
            if (StatusTransitions.W_UZYCIU.equals(from)) {
                throw ApiException.konflikt("Hulajnoga jest w trakcie jazdy – nie można wymienić baterii.");
            }
            String to = StatusTransitions.DO_NALADOWANIA.equals(from) ? StatusTransitions.DOSTEPNA : from;
            if (!onSite.swapBattery(c, scooterId, from, to, FULL_BATTERY, now)) throw ApiException.konflikt(CHANGED);
            for (Ref task : onSite.openTasksOfScooter(c, scooterId, "bateria")) {
                finishTask(c, task, user.id(), now, WYMIANA_BATERII);
            }
            reports.insertHistory(c, "hulajnoga", scooterId, from, to, user.id(), WYMIANA_BATERII, now);
            return detail(c, scooter(c, scooterId));
        });
    }

    /**
     * {@code POST …/pickup}: the scooter goes to {@code w_serwisie} (from {@code dostepna} or {@code do_naladowania};
     * 409 while in a ride or reserved). Already in service: no change. Unresolved reports in {@code przypisane} move
     * to {@code w_naprawie}; reports not yet assigned stay as they are.
     */
    public ScooterDetail pickup(CurrentUser user, int scooterId) throws SQLException {
        requireService(user);
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            ScooterRow scooter = scooter(c, scooterId);
            String from = scooter.status();
            if (StatusTransitions.W_UZYCIU.equals(from)) {
                throw ApiException.konflikt("Hulajnoga jest w trakcie jazdy – nie można jej odebrać.");
            }
            if (!StatusTransitions.W_SERWISIE.equals(from)) {
                if (!StatusTransitions.isAllowed(from, StatusTransitions.W_SERWISIE)) {
                    throw ApiException.konflikt("Nie można odebrać hulajnogi o statusie „" + from + "”.");
                }
                if (!reports.setScooterStatus(c, scooterId, from, StatusTransitions.W_SERWISIE, now)) {
                    throw ApiException.konflikt(CHANGED);
                }
                reports.insertHistory(c, "hulajnoga", scooterId, from, StatusTransitions.W_SERWISIE, user.id(),
                        ODBIOR_DO_SERWISU, now);
            }
            for (int reportId : onSite.reportIdsWithStatus(c, scooterId, "przypisane")) {
                if (!reports.updateStatus(c, reportId, "przypisane", "w_naprawie", now)) {
                    throw ApiException.konflikt(CHANGED);
                }
                reports.insertHistory(c, "zgloszenie", reportId, "przypisane", "w_naprawie", user.id(),
                        ODBIOR_DO_SERWISU, now);
            }
            return detail(c, scooter(c, scooterId));
        });
    }

    /**
     * {@code POST …/tests}: a simulated diagnostic run, stored in {@code diagnostyka}. It passes with
     * {@link #PASS_PERCENT} probability; {@code hamulec} fails while an unresolved brake report of the scooter exists.
     */
    public TestWynik runTest(CurrentUser user, int scooterId, String rawTest) throws SQLException {
        requireService(user);
        String test = rawTest == null ? null : rawTest.trim();
        if (test == null || !TESTS.contains(test)) {
            throw ApiException.walidacja("Nieprawidłowe dane testu.",
                    Map.of("test", "Dozwolone wartości: sygnal, swiatla, blokada, hamulec."));
        }
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            scooter(c, scooterId);
            boolean drawPassed = random.nextInt(100) < PASS_PERCENT;
            boolean brakeReport = "hamulec".equals(test) && onSite.hasOpenBrakeReport(c, scooterId);
            boolean passed = drawPassed && !brakeReport;
            String wynik = passed ? "ok" : "blad";
            onSite.insertDiagnostic(c, scooterId, user.id(), test, wynik, now);
            return new TestWynik(test, wynik, komunikat(passed, brakeReport), now);
        });
    }

    /** {@code GET …/tests}: diagnostic runs of the scooter, newest first. */
    public Page<WpisDiagnostyki> testHistory(CurrentUser user, int scooterId, PageRequest page) throws SQLException {
        requireService(user);
        return Tx.run(c -> {
            scooter(c, scooterId);
            List<WpisDiagnostyki> items = new ArrayList<>();
            for (DiagnosticRow row : onSite.diagnostics(c, scooterId, page.liczba(), page.offset())) {
                items.add(new WpisDiagnostyki(row.id(), row.test(), row.wynik(),
                        new OsobaDto(row.serwisantId(), row.serwisantImie()), row.wykonano()));
            }
            return Page.of(items, page, onSite.countDiagnostics(c, scooterId));
        });
    }

    static String komunikat(boolean passed, boolean brakeReport) {
        if (passed) return "Test zakończony wynikiem pozytywnym.";
        return brakeReport ? "Test hamulca nie został zaliczony – otwarte zgłoszenie usterki hamulca."
                : "Test nie został zaliczony.";
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private ScooterDetail detail(Connection c, ScooterRow s) throws SQLException {
        List<ServiceTask> openTasks = new ArrayList<>();
        for (int taskId : onSite.openTaskIds(c, s.id())) {
            TaskRow row = tasks.findTask(c, taskId).orElseThrow(() -> new SQLException("Zadanie zniknęło."));
            openTasks.add(ServiceTaskService.toTask(row, tasks.vehicles(c, taskId), null));
        }
        List<OtwarteZgloszenie> openReports = new ArrayList<>();
        for (OpenReportRow r : onSite.openReports(c, s.id())) {
            OsobaDto assignee = r.przypisanyId() == null ? null : new OsobaDto(r.przypisanyId(), r.przypisanyImie());
            openReports.add(new OtwarteZgloszenie(r.id(), r.kategoria(), r.opis(), r.priorytet(), r.status(),
                    r.niezdatna(), assignee, r.utworzono()));
        }
        return new ScooterDetail(s.id(), s.kodQr(), s.status(), s.bateria(), s.szerokosc(), s.dlugosc(),
                new ModelDto(s.modelId(), s.producent(), s.model()),
                new StrefaDto(s.strefaId(), s.strefaNazwa()), openTasks, openReports);
    }

    private ScooterRow scooter(Connection c, int id) throws SQLException {
        return onSite.findScooter(c, id).orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono hulajnogi."));
    }

    /** Completes a battery task; the task's history row carries {@code note}. */
    private void finishTask(Connection c, Ref task, int userId, String now, String note) throws SQLException {
        if (!onSite.finishTask(c, task.id(), task.status(), userId, now)) throw ApiException.konflikt(CHANGED);
        tasks.insertHistory(c, "zadanie", task.id(), task.status(), "wykonane", userId, note, now);
    }

    private static void requireService(CurrentUser user) {
        if (user == null || !user.isService()) throw ApiException.brakUprawnien();
    }
}
