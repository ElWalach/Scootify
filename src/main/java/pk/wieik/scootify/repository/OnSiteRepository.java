package pk.wieik.scootify.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQL for the on-site actions of the service team: scooter lookup by id or QR code, the scooter's open tasks and
 * reports, battery swap, closing of tasks and diagnostics. Every method runs on the caller's connection, inside its
 * transaction. Report and history writes shared with #32 and the task reads go through {@link ReportRepository} and
 * {@link ServiceTaskRepository}.
 */
public class OnSiteRepository {
    /** A scooter with its model and zone names. */
    public record ScooterRow(int id, String kodQr, String status, int bateria, double szerokosc, double dlugosc,
                             int modelId, String producent, String model, int strefaId, String strefaNazwa) {}

    /** A task or report id with its status, read before a conditional write. */
    public record Ref(int id, String status) {}

    /** An unresolved report of a scooter; the assignee is null when nobody holds it. */
    public record OpenReportRow(int id, String kategoria, String opis, String priorytet, String status,
                                boolean niezdatna, Integer przypisanyId, String przypisanyImie, String utworzono) {}

    /** One simulated diagnostic run. */
    public record DiagnosticRow(int id, String test, String wynik, int serwisantId, String serwisantImie,
                                String wykonano) {}

    private static final String SCOOTER_SELECT = """
            SELECT h.id, h.kod_qr, h.status, h.bateria, h.szerokosc, h.dlugosc, m.id AS model_id, m.producent,
                   m.nazwa AS model_nazwa, s.id AS strefa_id, s.nazwa AS strefa_nazwa
            FROM hulajnogi h
            JOIN modele m ON m.id = h.model_id
            JOIN strefy s ON s.id = h.strefa_id
            """;

    @FunctionalInterface
    private interface Mapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    // ---- reads -----------------------------------------------------------------------------------------------

    public Optional<ScooterRow> findScooter(Connection c, int id) throws SQLException {
        return queryScooter(c, "h.id = ?", id);
    }

    public Optional<ScooterRow> findScooterByQr(Connection c, String kodQr) throws SQLException {
        return queryScooter(c, "h.kod_qr = ?", kodQr);
    }

    /**
     * Open tasks that concern the scooter: its own, and the relocations that still carry it (not delivered). Oldest
     * first.
     */
    public List<Integer> openTaskIds(Connection c, int scooterId) throws SQLException {
        String sql = """
                SELECT t.id FROM zadania_serwisowe t
                WHERE t.status IN ('otwarte', 'w_toku')
                  AND (t.hulajnoga_id = ? OR t.id IN (SELECT r.zadanie_id FROM relokacje_pojazdy r
                                                      WHERE r.hulajnoga_id = ? AND r.status <> 'dostarczona'))
                ORDER BY t.utworzono, t.id
                """;
        return list(c, sql, rs -> rs.getInt(1), scooterId, scooterId);
    }

    /** Unresolved reports of the scooter, oldest first. */
    public List<OpenReportRow> openReports(Connection c, int scooterId) throws SQLException {
        String sql = """
                SELECT z.id, z.kategoria, z.opis, z.priorytet, z.status, z.niezdatna, z.przypisany_id,
                       u.imie_nazwisko, z.utworzono
                FROM zgloszenia z LEFT JOIN uzytkownicy u ON u.id = z.przypisany_id
                WHERE z.hulajnoga_id = ? AND z.status <> 'rozwiazane'
                ORDER BY z.utworzono, z.id
                """;
        return list(c, sql, rs -> new OpenReportRow(rs.getInt(1), rs.getString(2), rs.getString(3),
                rs.getString(4), rs.getString(5), rs.getInt(6) == 1, nullableInt(rs, 7), rs.getString(8),
                rs.getString(9)), scooterId);
    }

    /** Open tasks of one type that concern the scooter directly (not through a relocation). */
    public List<Ref> openTasksOfScooter(Connection c, int scooterId, String typ) throws SQLException {
        String sql = """
                SELECT id, status FROM zadania_serwisowe
                WHERE hulajnoga_id = ? AND typ = ? AND status IN ('otwarte', 'w_toku') ORDER BY id
                """;
        return list(c, sql, rs -> new Ref(rs.getInt(1), rs.getString(2)), scooterId, typ);
    }

    /** Open {@code naprawa} tasks of a report. */
    public List<Ref> openRepairTasks(Connection c, int reportId) throws SQLException {
        String sql = """
                SELECT id, status FROM zadania_serwisowe
                WHERE zgloszenie_id = ? AND typ = 'naprawa' AND status IN ('otwarte', 'w_toku') ORDER BY id
                """;
        return list(c, sql, rs -> new Ref(rs.getInt(1), rs.getString(2)), reportId);
    }

    /** Ids of the scooter's reports in the given status, oldest first. */
    public List<Integer> reportIdsWithStatus(Connection c, int scooterId, String status) throws SQLException {
        return list(c, "SELECT id FROM zgloszenia WHERE hulajnoga_id = ? AND status = ? ORDER BY id",
                rs -> rs.getInt(1), scooterId, status);
    }

    /** True when the scooter has an unresolved fault report of category {@code hamulec}. */
    public boolean hasOpenBrakeReport(Connection c, int scooterId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT 1 FROM zgloszenia
                WHERE hulajnoga_id = ? AND kategoria = 'hamulec' AND status <> 'rozwiazane' LIMIT 1
                """)) {
            ps.setInt(1, scooterId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public int countDiagnostics(Connection c, int scooterId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM diagnostyka WHERE hulajnoga_id = ?")) {
            ps.setInt(1, scooterId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Diagnostic runs of the scooter, newest first. */
    public List<DiagnosticRow> diagnostics(Connection c, int scooterId, int limit, long offset) throws SQLException {
        String sql = """
                SELECT d.id, d.test, d.wynik, d.serwisant_id, u.imie_nazwisko, d.wykonano
                FROM diagnostyka d JOIN uzytkownicy u ON u.id = d.serwisant_id
                WHERE d.hulajnoga_id = ?
                ORDER BY d.wykonano DESC, d.id DESC
                LIMIT ? OFFSET ?
                """;
        return list(c, sql, rs -> new DiagnosticRow(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getInt(4),
                rs.getString(5), rs.getString(6)), scooterId, limit, offset);
    }

    // ---- writes (caller's transaction) -----------------------------------------------------------------------

    /**
     * Battery swap: sets the battery and the status, conditional on the status read before. False when it changed
     * meanwhile.
     */
    public boolean swapBattery(Connection c, int scooterId, String from, String to, int battery, String now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE hulajnogi SET bateria = ?, status = ?, aktualizacja = ? WHERE id = ? AND status = ?
                """)) {
            ps.setInt(1, battery);
            ps.setString(2, to);
            ps.setString(3, now);
            ps.setInt(4, scooterId);
            ps.setString(5, from);
            return ps.executeUpdate() == 1;
        }
    }

    /**
     * Completes an open task that was {@code from} its status. An unassigned task is assigned to {@code userId}; an
     * assigned one keeps its assignee. False when the task changed meanwhile.
     */
    public boolean finishTask(Connection c, int taskId, String from, int userId, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE zadania_serwisowe SET status = 'wykonane', wykonano = ?, przypisany_id = COALESCE(przypisany_id, ?)
                WHERE id = ? AND status = ?
                """)) {
            ps.setString(1, now);
            ps.setInt(2, userId);
            ps.setInt(3, taskId);
            ps.setString(4, from);
            return ps.executeUpdate() == 1;
        }
    }

    /** The open {@code naprawa} tasks of a report follow the report's assignee. */
    public void reassignRepairTasks(Connection c, int reportId, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE zadania_serwisowe SET przypisany_id = ?
                WHERE zgloszenie_id = ? AND typ = 'naprawa' AND status IN ('otwarte', 'w_toku')
                """)) {
            ps.setInt(1, userId);
            ps.setInt(2, reportId);
            ps.executeUpdate();
        }
    }

    public void insertDiagnostic(Connection c, int scooterId, int serwisantId, String test, String wynik, String now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO diagnostyka (hulajnoga_id, serwisant_id, test, wynik, wykonano) VALUES (?, ?, ?, ?, ?)
                """)) {
            ps.setInt(1, scooterId);
            ps.setInt(2, serwisantId);
            ps.setString(3, test);
            ps.setString(4, wynik);
            ps.setString(5, now);
            ps.executeUpdate();
        }
    }

    // ---- internals -------------------------------------------------------------------------------------------

    private static Optional<ScooterRow> queryScooter(Connection c, String where, Object key) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SCOOTER_SELECT + " WHERE " + where)) {
            ps.setObject(1, key);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new ScooterRow(rs.getInt("id"), rs.getString("kod_qr"), rs.getString("status"),
                        rs.getInt("bateria"), rs.getDouble("szerokosc"), rs.getDouble("dlugosc"),
                        rs.getInt("model_id"), rs.getString("producent"), rs.getString("model_nazwa"),
                        rs.getInt("strefa_id"), rs.getString("strefa_nazwa")));
            }
        }
    }

    private static <T> List<T> list(Connection c, String sql, Mapper<T> mapper, Object... params) throws SQLException {
        List<T> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(mapper.map(rs));
            }
        }
        return rows;
    }

    private static Integer nullableInt(ResultSet rs, int column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }
}
