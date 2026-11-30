package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.ReportRepository;
import pk.wieik.scootify.repository.ReportRepository.AdminRow;
import pk.wieik.scootify.repository.ReportRepository.ScooterSnapshot;
import pk.wieik.scootify.repository.TaskRepository;
import pk.wieik.scootify.repository.TaskRepository.NewTask;
import pk.wieik.scootify.repository.TaskRepository.RelocationRow;
import pk.wieik.scootify.repository.TaskRepository.StaffRef;
import pk.wieik.scootify.repository.TaskRepository.TaskRow;
import pk.wieik.scootify.service.ReportService.AdminReportDetail;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Administrator side of fault reports ({@code PATCH /api/admin/reports/{id}}) and manual service tasks
 * ({@code /api/admin/tasks}, {@code /api/admin/service-staff}). Every write runs in one {@link Tx} transaction.
 */
public class ReportWorkflowService {
    /** Maximum number of scooters in one relocation task. */
    public static final int MAX_RELOCATION = 50;
    static final int MAX_NOTE = 500;
    /** A repaired scooter below this battery level (%) goes to {@code do_naladowania} instead of {@code dostepna}. */
    static final int LOW_BATTERY = 20;
    static final int STAFF_ROLE = 1;
    /** Task types that can be created by hand; {@code naprawa} tasks come only from reports. */
    static final Set<String> MANUAL_TYPES = Set.of("bateria", "relokacja", "poza_strefa", "przeglad");
    static final Set<String> TASK_TYPES = Set.of("bateria", "naprawa", "relokacja", "poza_strefa", "przeglad");
    static final Set<String> TASK_STATUSES = Set.of("otwarte", "w_toku", "wykonane", "anulowane");
    /** Report status machine: from → allowed targets. {@code rozwiazane → przypisane} is the admin's reopen. */
    static final Map<String, Set<String>> REPORT_TRANSITIONS = Map.of(
            "nowe", Set.of("przypisane"),
            "przypisane", Set.of("w_naprawie"),
            "w_naprawie", Set.of("rozwiazane"),
            "rozwiazane", Set.of("przypisane"));

    /**
     * Body of {@code PATCH /api/admin/reports/{id}}. Null means "not sent"; the servlet rejects an explicit JSON null
     * for {@code przypisanyId}, {@code priorytet} and {@code status}.
     */
    public record ReportPatch(Integer przypisanyId, String priorytet, String status, String notatka) {}

    /** Body of {@code POST /api/admin/tasks}. */
    public record TaskInput(String typ, Integer hulajnogaId, Integer strefaDocelowaId, List<Integer> hulajnogaIds,
                            Integer przypisanyId, String priorytet, String notatka) {}

    public record HulajnogaRef(int id, String kodQr) {}

    public record StrefaRef(int id, String nazwa) {}

    public record OsobaRef(int id, String imieNazwisko) {}

    public record RelokacjaPozycja(HulajnogaRef hulajnoga, String status) {}

    /** A service task; {@code hulajnogi} lists the vehicles of a relocation task (empty for other types). */
    public record AdminTask(int id, String typ, String status, String priorytet, String notatka, String utworzono,
                            String wykonano, Integer zgloszenieId, HulajnogaRef hulajnoga, StrefaRef strefaDocelowa,
                            OsobaRef przypisany, List<RelokacjaPozycja> hulajnogi) {}

    public record StaffItem(int id, String imieNazwisko, int otwarteZadania, int otwarteZgloszenia) {}

    private final ReportRepository reports;
    private final TaskRepository tasks;

    public ReportWorkflowService() {
        this(new ReportRepository(), new TaskRepository());
    }

    public ReportWorkflowService(ReportRepository reports, TaskRepository tasks) {
        this.reports = reports;
        this.tasks = tasks;
    }

    // ---- report workflow -------------------------------------------------------------------------------------

    /**
     * Applies the given fields in one transaction, in this order:
     * <ol>
     *   <li>values are validated (400 {@code pola}); at least one field is required;</li>
     *   <li>the report must exist (404); a new assignee must be an active serwisant (400 {@code pola.przypisanyId});
     *       assigning a resolved report is 409;</li>
     *   <li>the target status is {@code status} if sent, otherwise {@code przypisane} when an assignee is set on a
     *       {@code nowe} report (the assignment itself moves it on), otherwise unchanged. Setting the current status
     *       is 409; a change must follow the transition table (409) and {@code przypisane} / {@code w_naprawie}
     *       need an assignee (409);</li>
     *   <li>assignee: written, and the open {@code naprawa} task follows it;</li>
     *   <li>status: written with one {@code historia_statusow} row (with {@code notatka}); on {@code rozwiazane} the
     *       {@code naprawa} task is closed and the scooter is released (see {@link #releaseScooter});</li>
     *   <li>priority: written, no history row.</li>
     * </ol>
     * A {@code notatka} without a status change is 400 {@code pola.notatka}.
     */
    public AdminReportDetail updateReport(CurrentUser actor, int reportId, ReportPatch input) throws SQLException {
        requireAdmin(actor);
        ReportPatch patch = validatePatch(input);
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            AdminRow report = reports.findAdmin(c, reportId)
                    .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono zgłoszenia."));
            String from = report.status();
            Integer newAssignee = patch.przypisanyId();
            if (newAssignee != null) {
                requireAssignable(c, newAssignee);
                if ("rozwiazane".equals(from)) {
                    throw ApiException.konflikt("Zgłoszenie jest rozwiązane – najpierw je ponownie otwórz.");
                }
            }
            Integer assignee = newAssignee != null ? newAssignee
                    : report.przypisany() == null ? null : report.przypisany().id();

            String to = targetStatus(from, patch.status(), newAssignee != null);
            boolean statusChanges = !to.equals(from);
            if (patch.status() != null && !statusChanges) {
                throw ApiException.konflikt("Zgłoszenie ma już status „" + from + "”.");
            }
            if (!statusChanges && patch.notatka() != null) {
                throw ApiException.walidacja("Notatka dotyczy zmiany statusu.",
                        Map.of("notatka", "Notatkę można dodać tylko przy zmianie statusu."));
            }
            if (statusChanges) checkTransition(from, to, assignee);

            if (newAssignee != null) {
                reports.setAssignee(c, reportId, newAssignee, now);
                tasks.reassignRepairTasks(c, reportId, newAssignee);
            }
            if (statusChanges) {
                if (!reports.updateStatus(c, reportId, from, to, now)) {
                    throw ApiException.konflikt("Status zgłoszenia zmienił się w międzyczasie – spróbuj ponownie.");
                }
                reports.insertHistory(c, "zgloszenie", reportId, from, to, actor.id(), patch.notatka(), now);
                if ("rozwiazane".equals(to)) {
                    for (TaskRepository.Closed task : tasks.closeRepairTasks(c, reportId, now)) {
                        reports.insertHistory(c, "zadanie", task.id(), task.from(), "wykonane", actor.id(),
                                "Zgłoszenie #" + reportId + " rozwiązane", now);
                    }
                    releaseScooter(c, actor, report.hulajnogaId(), reportId, now);
                }
            }
            if (patch.priorytet() != null) reports.setPriority(c, reportId, patch.priorytet(), now);
            return ReportService.toDetail(reports.findAdmin(c, reportId).orElseThrow(),
                    reports.history(c, reportId));
        });
    }

    /**
     * A resolved report releases its scooter only when the scooter is {@code w_serwisie} and no other report of it
     * is unresolved. The scooter goes to {@code do_naladowania} when its battery is below {@link #LOW_BATTERY},
     * otherwise to {@code dostepna}. Scooters in any other state (e.g. {@code w_uzyciu}) are not touched.
     */
    private void releaseScooter(Connection c, CurrentUser actor, int scooterId, int reportId, String now)
            throws SQLException {
        ScooterSnapshot scooter = reports.scooterSnapshot(c, scooterId)
                .orElseThrow(() -> new SQLException("Hulajnoga zniknęła w trakcie zmiany zgłoszenia."));
        if (!StatusTransitions.W_SERWISIE.equals(scooter.status())
                || reports.countOtherUnresolved(c, scooterId, reportId) > 0) {
            return;
        }
        String target = scooter.bateria() < LOW_BATTERY ? StatusTransitions.DO_NALADOWANIA : StatusTransitions.DOSTEPNA;
        if (!StatusTransitions.isAllowed(scooter.status(), target)) {
            throw ApiException.konflikt("Nie można zmienić statusu hulajnogi z „" + scooter.status() + "” na „"
                    + target + "”.");
        }
        reports.setScooterStatus(c, scooterId, scooter.status(), target, now);
        reports.insertHistory(c, "hulajnoga", scooterId, scooter.status(), target, actor.id(),
                "Zgłoszenie #" + reportId + " rozwiązane", now);
    }

    static String targetStatus(String from, String requested, boolean assigning) {
        if (requested != null) return requested;
        if (assigning && "nowe".equals(from)) return "przypisane";
        return from;
    }

    private static void checkTransition(String from, String to, Integer assignee) {
        if (!REPORT_TRANSITIONS.getOrDefault(from, Set.of()).contains(to)) {
            throw ApiException.konflikt("Niedozwolona zmiana statusu z „" + from + "” na „" + to + "”.");
        }
        if ((to.equals("przypisane") || to.equals("w_naprawie")) && assignee == null) {
            throw ApiException.konflikt("Najpierw przypisz serwisanta – status „" + to + "” wymaga przypisania.");
        }
    }

    private static ReportPatch validatePatch(ReportPatch in) {
        String note = trimToNull(in.notatka());
        if (in.przypisanyId() == null && in.priorytet() == null && in.status() == null && note == null) {
            throw ApiException.walidacja("Podaj co najmniej jedno pole do zmiany.");
        }
        Map<String, String> errors = new LinkedHashMap<>();
        positive(in.przypisanyId(), "przypisanyId", errors);
        if (in.priorytet() != null && !ReportService.PRIORYTETY.contains(in.priorytet())) {
            errors.put("priorytet", "Dozwolone wartości: niski, sredni, wysoki, pilne.");
        }
        if (in.status() != null && !ReportService.STATUSY.contains(in.status())) {
            errors.put("status", "Dozwolone wartości: nowe, przypisane, w_naprawie, rozwiazane.");
        }
        if (note != null && note.length() > MAX_NOTE) errors.put("notatka", "Maksymalnie " + MAX_NOTE + " znaków.");
        throwIfInvalid(errors, "Nieprawidłowe dane zgłoszenia.");
        return new ReportPatch(in.przypisanyId(), in.priorytet(), in.status(), note);
    }

    // ---- service tasks ---------------------------------------------------------------------------------------

    /**
     * Creates a manual service task ({@code bateria}, {@code poza_strefa}, {@code przeglad}: one scooter;
     * {@code relokacja}: a target zone and up to {@link #MAX_RELOCATION} scooters, one {@code relokacje_pojazdy}
     * row each). Referenced scooters, zone and assignee are checked in the same transaction, so a bad id rolls back
     * the task row as well.
     */
    public AdminTask createTask(CurrentUser actor, TaskInput input) throws SQLException {
        requireAdmin(actor);
        TaskInput in = validateTask(input);
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            if (in.przypisanyId() != null) requireAssignable(c, in.przypisanyId());
            int taskId;
            if ("relokacja".equals(in.typ())) {
                if (!tasks.zoneExists(c, in.strefaDocelowaId())) {
                    throw ApiException.walidacja("Nieprawidłowe dane zadania.",
                            Map.of("strefaDocelowaId", "Nie ma takiej strefy."));
                }
                taskId = tasks.insert(c, new NewTask(in.typ(), null, null, in.przypisanyId(), in.strefaDocelowaId(),
                        in.priorytet(), in.notatka()), now);
                for (int scooterId : in.hulajnogaIds()) {
                    if (!tasks.scooterExists(c, scooterId)) {
                        throw ApiException.walidacja("Nieprawidłowe dane zadania.",
                                Map.of("hulajnogaIds", "Nie ma hulajnogi o id " + scooterId + "."));
                    }
                    tasks.insertRelocation(c, taskId, scooterId);
                }
            } else {
                if (!tasks.scooterExists(c, in.hulajnogaId())) {
                    throw ApiException.walidacja("Nieprawidłowe dane zadania.",
                            Map.of("hulajnogaId", "Nie ma takiej hulajnogi."));
                }
                taskId = tasks.insert(c, new NewTask(in.typ(), in.hulajnogaId(), null, in.przypisanyId(), null,
                        in.priorytet(), in.notatka()), now);
            }
            TaskRow row = tasks.findTask(c, taskId).orElseThrow(() -> new SQLException("Zadanie zniknęło po zapisie."));
            return toAdminTask(row, tasks.relocations(c, taskId));
        });
    }

    /** Paged task list, newest first; {@code status} and {@code typ} are validated, blank means absent. */
    public Page<AdminTask> listTasks(CurrentUser actor, String status, String typ, PageRequest page)
            throws SQLException {
        requireAdmin(actor);
        Map<String, String> errors = new LinkedHashMap<>();
        String st = trimToNull(status);
        if (st != null && !TASK_STATUSES.contains(st)) {
            errors.put("status", "Dozwolone wartości: otwarte, w_toku, wykonane, anulowane.");
        }
        String ty = trimToNull(typ);
        if (ty != null && !TASK_TYPES.contains(ty)) {
            errors.put("typ", "Dozwolone wartości: bateria, naprawa, relokacja, poza_strefa, przeglad.");
        }
        throwIfInvalid(errors, "Nieprawidłowe parametry filtrowania.");
        TaskRepository.TaskRows result = tasks.findAll(new TaskRepository.Filter(st, ty), page.liczba(), page.offset());
        List<AdminTask> items = new ArrayList<>();
        for (TaskRow row : result.rows()) {
            items.add(toAdminTask(row, tasks.relocations(row.id())));
        }
        return Page.of(items, page, result.total());
    }

    /** Active serwisanci for the assignment dropdown, with their open task counts. */
    public Page<StaffItem> staff(CurrentUser actor, PageRequest page) throws SQLException {
        requireAdmin(actor);
        TaskRepository.StaffRows result = tasks.staff(page.liczba(), page.offset());
        List<StaffItem> items = result.rows().stream()
                .map(s -> new StaffItem(s.id(), s.imieNazwisko(), s.otwarteZadania(), s.otwarteZgloszenia()))
                .toList();
        return Page.of(items, page, result.total());
    }

    static TaskInput validateTask(TaskInput in) {
        Map<String, String> errors = new LinkedHashMap<>();
        String typ = trimToNull(in.typ());
        if (typ == null) {
            errors.put("typ", "Podaj typ zadania.");
        } else if ("naprawa".equals(typ)) {
            errors.put("typ", "Zadanie naprawy powstaje automatycznie ze zgłoszenia.");
        } else if (!MANUAL_TYPES.contains(typ)) {
            errors.put("typ", "Dozwolone wartości: bateria, relokacja, poza_strefa, przeglad.");
        }
        if (in.priorytet() == null) {
            errors.put("priorytet", "Podaj priorytet.");
        } else if (!ReportService.PRIORYTETY.contains(in.priorytet())) {
            errors.put("priorytet", "Dozwolone wartości: niski, sredni, wysoki, pilne.");
        }
        String note = trimToNull(in.notatka());
        if (note != null && note.length() > MAX_NOTE) errors.put("notatka", "Maksymalnie " + MAX_NOTE + " znaków.");
        positive(in.przypisanyId(), "przypisanyId", errors);

        boolean relocation = "relokacja".equals(typ);
        List<Integer> ids = in.hulajnogaIds();
        if (relocation) {
            if (in.hulajnogaId() != null) errors.put("hulajnogaId", "Dla relokacji podaj listę hulajnogaIds.");
            if (in.strefaDocelowaId() == null) {
                errors.put("strefaDocelowaId", "Podaj strefę docelową.");
            } else {
                positive(in.strefaDocelowaId(), "strefaDocelowaId", errors);
            }
            if (ids == null || ids.isEmpty()) {
                errors.put("hulajnogaIds", "Podaj co najmniej jedną hulajnogę.");
            } else if (ids.size() > MAX_RELOCATION) {
                errors.put("hulajnogaIds", "Relokacja może objąć najwyżej " + MAX_RELOCATION + " hulajnóg.");
            } else if (ids.stream().anyMatch(id -> id < 1)) {
                errors.put("hulajnogaIds", "Nieprawidłowy identyfikator hulajnogi.");
            } else if (new HashSet<>(ids).size() != ids.size()) {
                errors.put("hulajnogaIds", "Hulajnogi nie mogą się powtarzać.");
            }
        } else {
            if (ids != null) errors.put("hulajnogaIds", "Lista hulajnogaIds dotyczy tylko relokacji.");
            if (in.strefaDocelowaId() != null) errors.put("strefaDocelowaId", "Strefa docelowa dotyczy tylko relokacji.");
            if (in.hulajnogaId() == null) {
                errors.put("hulajnogaId", "Podaj hulajnogaId.");
            } else {
                positive(in.hulajnogaId(), "hulajnogaId", errors);
            }
        }
        throwIfInvalid(errors, "Nieprawidłowe dane zadania.");
        return new TaskInput(typ, relocation ? null : in.hulajnogaId(), relocation ? in.strefaDocelowaId() : null,
                relocation ? ids : null, in.przypisanyId(), in.priorytet(), note);
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    /** The assignee must be an existing, unblocked serwisant (400 on {@code przypisanyId}). */
    private void requireAssignable(Connection c, int userId) throws SQLException {
        Optional<StaffRef> user = tasks.findUser(c, userId);
        if (user.isEmpty() || user.get().uprawnienia() != STAFF_ROLE || user.get().zablokowany()) {
            throw ApiException.walidacja("Wybierz aktywnego serwisanta.",
                    Map.of("przypisanyId", "Wskazany użytkownik nie jest aktywnym serwisantem."));
        }
    }

    private AdminTask toAdminTask(TaskRow r, List<RelocationRow> relocation) {
        HulajnogaRef scooter = r.hulajnogaId() == null ? null : new HulajnogaRef(r.hulajnogaId(), r.kodQr());
        StrefaRef zone = r.strefaId() == null ? null : new StrefaRef(r.strefaId(), r.strefaNazwa());
        OsobaRef assignee = r.przypisanyId() == null ? null : new OsobaRef(r.przypisanyId(), r.przypisanyImie());
        List<RelokacjaPozycja> items = relocation.stream()
                .map(p -> new RelokacjaPozycja(new HulajnogaRef(p.hulajnogaId(), p.kodQr()), p.status())).toList();
        return new AdminTask(r.id(), r.typ(), r.status(), r.priorytet(), r.notatka(), r.utworzono(), r.wykonano(),
                r.zgloszenieId(), scooter, zone, assignee, items);
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !actor.isAdministrator()) throw ApiException.brakUprawnien();
    }

    private static void positive(Integer value, String field, Map<String, String> errors) {
        if (value != null && value < 1) errors.put(field, "Nieprawidłowy identyfikator.");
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
