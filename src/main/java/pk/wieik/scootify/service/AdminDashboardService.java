package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.AdminStatsRepository;
import pk.wieik.scootify.repository.AdminStatsRepository.OpenReport;
import pk.wieik.scootify.repository.AdminStatsRepository.ScooterRef;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** KPIs, status distribution and the top open fault reports for the admin dashboard. */
public class AdminDashboardService {
    static final List<String> STATUSES = List.of("dostepna", "zarezerwowana", "w_uzyciu", "do_naladowania", "w_serwisie");
    static final int OPEN_REPORTS = 5;

    public record Kpi(int wUzyciu, int dostepne, int wSerwisie, int doNaladowania, int zarezerwowane,
                      double przychodDzis, double przychodWczoraj, int noweZgloszeniaDzis, int krytyczneBaterie) {}

    public record StatusCount(String status, int liczba) {}

    public record Report(int id, ScooterRef hulajnoga, String kategoria, String priorytet, String utworzono) {}

    public record Dashboard(Kpi kpi, List<StatusCount> rozkladStatusow, List<Report> biezaceZgloszenia) {}

    private final AdminStatsRepository stats;
    private final Supplier<LocalDateTime> clock;

    public AdminDashboardService() {
        this(new AdminStatsRepository(), Timestamps::now);
    }

    public AdminDashboardService(AdminStatsRepository stats, Supplier<LocalDateTime> clock) {
        this.stats = stats;
        this.clock = clock;
    }

    public Dashboard dashboard(CurrentUser user) throws SQLException {
        if (user == null || !user.isAdministrator()) throw ApiException.brakUprawnien();
        LocalDate today = clock.get().toLocalDate();
        String yesterdayStart = start(today.minusDays(1));
        String todayStart = start(today);
        String tomorrowStart = start(today.plusDays(1));

        Map<String, Integer> byStatus = stats.scootersByStatus();
        List<StatusCount> distribution = STATUSES.stream()
                .map(s -> new StatusCount(s, byStatus.getOrDefault(s, 0))).toList();
        Kpi kpi = new Kpi(
                byStatus.getOrDefault("w_uzyciu", 0), byStatus.getOrDefault("dostepna", 0),
                byStatus.getOrDefault("w_serwisie", 0), byStatus.getOrDefault("do_naladowania", 0),
                byStatus.getOrDefault("zarezerwowana", 0),
                Money.round(stats.revenue(todayStart, tomorrowStart)),
                Money.round(stats.revenue(yesterdayStart, todayStart)),
                stats.reportsCreatedBetween(todayStart, tomorrowStart), stats.criticalBatteries());
        List<Report> open = stats.openReports(OPEN_REPORTS).stream()
                .map((OpenReport r) -> new Report(r.id(), r.hulajnoga(), r.kategoria(), r.priorytet(), r.utworzono()))
                .toList();
        return new Dashboard(kpi, distribution, open);
    }

    private static String start(LocalDate day) {
        return Timestamps.format(day.atStartOfDay());
    }
}
