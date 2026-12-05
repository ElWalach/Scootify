package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.OnSiteRepository;
import pk.wieik.scootify.repository.OnSiteRepository.Ref;
import pk.wieik.scootify.repository.ReportRepository;
import pk.wieik.scootify.repository.ReportRepository.AdminRow;
import pk.wieik.scootify.repository.ReportRepository.ScooterSnapshot;
import pk.wieik.scootify.repository.ServiceTaskRepository;
import pk.wieik.scootify.service.ReportService.AdminReportDetail;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Service-team side of fault reports ({@code PATCH /api/service/reports/{id}}): take a report, start the repair and
 * finish it. The service vocabulary maps onto #32's statuses ({@code przyjete → przypisane}, {@code w_naprawie},
 * {@code naprawione → rozwiazane}) and its transition table. Only the assignee may move a report on; each change is
 * one transaction with its history row.
 */
public class OnSiteReportService {
    /** Service-team status → stored report status. */
    static final Map<String, String> TARGETS = Map.of(
            "przyjete", "przypisane", "w_naprawie", "w_naprawie", "naprawione", "rozwiazane");

    private final ReportRepository reports = new ReportRepository();
    private final OnSiteRepository onSite = new OnSiteRepository();
    private final ServiceTaskRepository tasks = new ServiceTaskRepository();

    /**
     * Moves the report to the status given by {@code rawStatus}; {@code rawNote} goes into its history row. Returns the
     * staff view of the report (as {@code GET /api/reports/{id}}).
     */
    public AdminReportDetail update(CurrentUser user, int reportId, String rawStatus, String rawNote)
            throws SQLException {
        requireService(user);
        String target = rawStatus == null ? null : TARGETS.get(rawStatus.trim());
        if (target == null) {
            throw ApiException.walidacja("Nieprawidłowe dane zgłoszenia.",
                    Map.of("status", "Dozwolone wartości: przyjete, w_naprawie, naprawione."));
        }
        String note = trimToNull(rawNote);
        if (note != null && note.length() > ReportWorkflowService.MAX_NOTE) {
            throw ApiException.walidacja("Nieprawidłowe dane zgłoszenia.",
                    Map.of("notatka", "Maksymalnie " + ReportWorkflowService.MAX_NOTE + " znaków."));
        }
        String now = Timestamps.nowText();
        return Tx.run(c -> {
            AdminRow report = reports.findAdmin(c, reportId)
                    .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono zgłoszenia."));
            Integer assignee = report.przypisany() == null ? null : report.przypisany().id();
            if (assignee != null && !Objects.equals(assignee, user.id())) {
                throw ApiException.brakUprawnien("Zgłoszenie prowadzi inny serwisant.");
            }
            String from = report.status();
            if (from.equals(target)) throw ApiException.konflikt("Zgłoszenie ma już status „" + from + "”.");
            if ("rozwiazane".equals(from)) {
                throw ApiException.konflikt("Zgłoszenie jest rozwiązane – ponowne otwarcie wymaga administratora.");
            }
            if (!ReportWorkflowService.REPORT_TRANSITIONS.getOrDefault(from, Set.of()).contains(target)) {
                throw ApiException.konflikt(
                        "Nie można zmienić statusu zgłoszenia z „" + from + "” na „" + target + "”.");
            }
            if (!"przypisane".equals(target) && !Objects.equals(assignee, user.id())) {
                throw ApiException.konflikt("Najpierw przyjmij zgłoszenie.");
            }

            if ("przypisane".equals(target)) {
                reports.setAssignee(c, reportId, user.id(), now);
                onSite.reassignRepairTasks(c, reportId, user.id());
            }
            if (!reports.updateStatus(c, reportId, from, target, now)) {
                throw ApiException.konflikt("Status zgłoszenia zmienił się w międzyczasie – odśwież widok.");
            }
            reports.insertHistory(c, "zgloszenie", reportId, from, target, user.id(), note, now);
            if ("rozwiazane".equals(target)) {
                for (Ref task : onSite.openRepairTasks(c, reportId)) {
                    String taskNote = "Zgłoszenie #" + reportId + " rozwiązane";
                    if (!onSite.finishTask(c, task.id(), task.status(), user.id(), now)) {
                        throw ApiException.konflikt("Zadanie zmieniło się w międzyczasie – odśwież widok.");
                    }
                    tasks.insertHistory(c, "zadanie", task.id(), task.status(), "wykonane", user.id(), taskNote, now);
                }
                releaseScooter(c, user, report.hulajnogaId(), reportId, now);
            }
            return ReportService.toDetail(reports.findAdmin(c, reportId).orElseThrow(),
                    reports.history(c, reportId));
        });
    }

    /**
     * A resolved report releases its scooter only when the scooter is {@code w_serwisie} and no other report of it is
     * unresolved. Below {@link ReportWorkflowService#LOW_BATTERY} % it goes to {@code do_naladowania}, otherwise to
     * {@code dostepna} (the rule of #32).
     */
    private void releaseScooter(Connection c, CurrentUser user, int scooterId, int reportId, String now)
            throws SQLException {
        ScooterSnapshot scooter = reports.scooterSnapshot(c, scooterId)
                .orElseThrow(() -> new SQLException("Hulajnoga zniknęła w trakcie zmiany zgłoszenia."));
        if (!StatusTransitions.W_SERWISIE.equals(scooter.status())
                || reports.countOtherUnresolved(c, scooterId, reportId) > 0) {
            return;
        }
        String target = scooter.bateria() < ReportWorkflowService.LOW_BATTERY
                ? StatusTransitions.DO_NALADOWANIA : StatusTransitions.DOSTEPNA;
        if (!reports.setScooterStatus(c, scooterId, scooter.status(), target, now)) {
            throw ApiException.konflikt("Status hulajnogi zmienił się w międzyczasie – odśwież widok.");
        }
        reports.insertHistory(c, "hulajnoga", scooterId, scooter.status(), target, user.id(),
                "Zgłoszenie #" + reportId + " rozwiązane", now);
    }

    private static void requireService(CurrentUser user) {
        if (user == null || !user.isService()) throw ApiException.brakUprawnien();
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
