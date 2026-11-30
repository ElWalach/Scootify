package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQL for service tasks ({@code zadania_serwisowe}), relocation vehicles ({@code relokacje_pojazdy}) and the
 * service staff list. Write methods take the caller's connection; the caller runs them inside {@code Tx.run}.
 */
public class TaskRepository {
    /** A user as needed for assignment checks. */
    public record StaffRef(int id, String imieNazwisko, int uprawnienia, boolean zablokowany) {}

    public record NewTask(String typ, Integer hulajnogaId, Integer zgloszenieId, Integer przypisanyId,
                          Integer strefaDocelowaId, String priorytet, String notatka) {}

    /** Task listing filters; a null field is not filtered. */
    public record Filter(String status, String typ) {}

    public record TaskRow(int id, String typ, String status, String priorytet, String notatka, String utworzono,
                          String wykonano, Integer zgloszenieId, Integer hulajnogaId, String kodQr,
                          Integer strefaId, String strefaNazwa, Integer przypisanyId, String przypisanyImie) {}

    public record TaskRows(List<TaskRow> rows, long total) {}

    public record RelocationRow(int hulajnogaId, String kodQr, String status) {}

    public record StaffRow(int id, String imieNazwisko, int otwarteZadania, int otwarteZgloszenia) {}

    public record StaffRows(List<StaffRow> rows, long total) {}

    private static final String TASK_SELECT = """
            SELECT t.id, t.typ, t.status, t.priorytet, t.notatka, t.utworzono, t.wykonano, t.zgloszenie_id,
                   t.hulajnoga_id, h.kod_qr, t.strefa_docelowa_id, s.nazwa AS strefa_nazwa, t.przypisany_id,
                   u.imie_nazwisko AS przypisany_imie
            FROM zadania_serwisowe t
            LEFT JOIN hulajnogi h ON h.id = t.hulajnoga_id
            LEFT JOIN strefy s ON s.id = t.strefa_docelowa_id
            LEFT JOIN uzytkownicy u ON u.id = t.przypisany_id
            """;

    // ---- reads (own connection) ------------------------------------------------------------------------------

    public TaskRows findAll(Filter filter, int limit, long offset) throws SQLException {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (filter.status() != null) {
            where.append(" AND t.status = ?");
            params.add(filter.status());
        }
        if (filter.typ() != null) {
            where.append(" AND t.typ = ?");
            params.add(filter.typ());
        }
        try (Connection c = Database.getConnection()) {
            long total;
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM zadania_serwisowe t" + where)) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    total = rs.getLong(1);
                }
            }
            List<Object> pageParams = new ArrayList<>(params);
            pageParams.add(limit);
            pageParams.add(offset);
            List<TaskRow> rows = new ArrayList<>();
            try (PreparedStatement ps = c.prepareStatement(
                    TASK_SELECT + where + " ORDER BY t.utworzono DESC, t.id DESC LIMIT ? OFFSET ?")) {
                bind(ps, pageParams);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) rows.add(mapTask(rs));
                }
            }
            return new TaskRows(rows, total);
        }
    }

    public List<RelocationRow> relocations(int taskId) throws SQLException {
        try (Connection c = Database.getConnection()) {
            return relocations(c, taskId);
        }
    }

    public StaffRows staff(int limit, long offset) throws SQLException {
        try (Connection c = Database.getConnection()) {
            long total;
            try (PreparedStatement ps = c.prepareStatement(
                    "SELECT COUNT(*) FROM uzytkownicy WHERE uprawnienia = 1 AND zablokowany = 0");
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                total = rs.getLong(1);
            }
            List<StaffRow> rows = new ArrayList<>();
            String sql = """
                    SELECT u.id, u.imie_nazwisko,
                           (SELECT COUNT(*) FROM zadania_serwisowe z
                             WHERE z.przypisany_id = u.id AND z.status IN ('otwarte', 'w_toku')) AS otwarte_zadania,
                           (SELECT COUNT(*) FROM zgloszenia g
                             WHERE g.przypisany_id = u.id AND g.status IN ('przypisane', 'w_naprawie')) AS otwarte_zgloszenia
                    FROM uzytkownicy u
                    WHERE u.uprawnienia = 1 AND u.zablokowany = 0
                    ORDER BY u.id
                    LIMIT ? OFFSET ?
                    """;
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, limit);
                ps.setLong(2, offset);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        rows.add(new StaffRow(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getInt(4)));
                    }
                }
            }
            return new StaffRows(rows, total);
        }
    }

    // ---- reads (caller's connection) -------------------------------------------------------------------------

    public Optional<TaskRow> findTask(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(TASK_SELECT + " WHERE t.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapTask(rs)) : Optional.empty();
            }
        }
    }

    public List<RelocationRow> relocations(Connection c, int taskId) throws SQLException {
        String sql = """
                SELECT r.hulajnoga_id, h.kod_qr, r.status
                FROM relokacje_pojazdy r JOIN hulajnogi h ON h.id = r.hulajnoga_id
                WHERE r.zadanie_id = ?
                ORDER BY r.hulajnoga_id
                """;
        List<RelocationRow> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(new RelocationRow(rs.getInt(1), rs.getString(2), rs.getString(3)));
            }
        }
        return rows;
    }

    public Optional<StaffRef> findUser(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id, imie_nazwisko, uprawnienia, zablokowany FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? Optional.of(new StaffRef(rs.getInt(1), rs.getString(2), rs.getInt(3), rs.getInt(4) == 1))
                        : Optional.empty();
            }
        }
    }

    public boolean scooterExists(Connection c, int id) throws SQLException {
        return exists(c, "SELECT 1 FROM hulajnogi WHERE id = ?", id);
    }

    public boolean zoneExists(Connection c, int id) throws SQLException {
        return exists(c, "SELECT 1 FROM strefy WHERE id = ?", id);
    }

    // ---- writes (caller's transaction) -----------------------------------------------------------------------

    /** Inserts a task with status {@code otwarte} and returns its id. */
    public int insert(Connection c, NewTask t, String now) throws SQLException {
        String sql = """
                INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, przypisany_id, strefa_docelowa_id,
                                               priorytet, status, notatka, utworzono)
                VALUES (?, ?, ?, ?, ?, ?, 'otwarte', ?, ?)
                """;
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, t.typ());
            setNullableInt(ps, 2, t.hulajnogaId());
            setNullableInt(ps, 3, t.zgloszenieId());
            setNullableInt(ps, 4, t.przypisanyId());
            setNullableInt(ps, 5, t.strefaDocelowaId());
            ps.setString(6, t.priorytet());
            ps.setString(7, t.notatka());
            ps.setString(8, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Brak wygenerowanego id zadania.");
                return keys.getInt(1);
            }
        }
    }

    public void insertRelocation(Connection c, int taskId, int scooterId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (?, ?, 'do_pobrania')")) {
            ps.setInt(1, taskId);
            ps.setInt(2, scooterId);
            ps.executeUpdate();
        }
    }

    /** A task that was closed, with the status it had before. */
    public record Closed(int id, String from) {}

    /**
     * Closes the open {@code naprawa} tasks of a report (resolved report) and returns them with their previous
     * status, so the caller can write one {@code historia_statusow} row per task.
     */
    public List<Closed> closeRepairTasks(Connection c, int reportId, String now) throws SQLException {
        List<Closed> closed = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("""
                SELECT id, status FROM zadania_serwisowe
                WHERE zgloszenie_id = ? AND typ = 'naprawa' AND status IN ('otwarte', 'w_toku')
                ORDER BY id
                """)) {
            ps.setInt(1, reportId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) closed.add(new Closed(rs.getInt(1), rs.getString(2)));
            }
        }
        for (Closed task : closed) {
            try (PreparedStatement ps = c.prepareStatement("""
                    UPDATE zadania_serwisowe SET status = 'wykonane', wykonano = ?
                    WHERE id = ? AND status = ?
                    """)) {
                ps.setString(1, now);
                ps.setInt(2, task.id());
                ps.setString(3, task.from());
                ps.executeUpdate();
            }
        }
        return closed;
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

    // ---- internals -------------------------------------------------------------------------------------------

    private static TaskRow mapTask(ResultSet rs) throws SQLException {
        return new TaskRow(rs.getInt("id"), rs.getString("typ"), rs.getString("status"), rs.getString("priorytet"),
                rs.getString("notatka"), rs.getString("utworzono"), rs.getString("wykonano"),
                nullableInt(rs, "zgloszenie_id"), nullableInt(rs, "hulajnoga_id"), rs.getString("kod_qr"),
                nullableInt(rs, "strefa_docelowa_id"), rs.getString("strefa_nazwa"),
                nullableInt(rs, "przypisany_id"), rs.getString("przypisany_imie"));
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setInt(index, value);
        }
    }

    private static boolean exists(Connection c, String sql, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
    }
}
