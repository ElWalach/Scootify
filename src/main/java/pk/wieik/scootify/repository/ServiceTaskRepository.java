package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Types;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * SQL for the service team's task view ({@code zadania_serwisowe}, {@code relokacje_pojazdy}, the map) and for the
 * automatic task rules of {@link pk.wieik.scootify.service.TaskGenerator}. Methods without a {@code Connection}
 * parameter open their own; the others run on the caller's connection, inside its transaction.
 */
public class ServiceTaskRepository {
    /** A scooter as the service team sees it; {@code id} is the scooter's id. */
    public record ScooterRef(int id, String kodQr, int bateria, double szerokosc, double dlugosc, String status) {}

    /**
     * One task with its scooter (null for relocations), report category, target zone and assignee (each null when
     * absent).
     */
    public record TaskRow(int id, String typ, String priorytet, String status, String notatka, String utworzono,
                          String wykonano, ScooterRef hulajnoga, Integer zgloszenieId, String kategoria,
                          Integer strefaId, String strefaNazwa, Integer przypisanyId, String przypisanyImie) {}

    /** A vehicle of a relocation task with its state in that task ({@code status}: do_pobrania, w_vanie, dostarczona). */
    public record VehicleRow(int zadanieId, ScooterRef hulajnoga, String status) {}

    /** Task listing filter: statuses (never empty), an optional type and an optional assignee. */
    public record Filter(List<String> statusy, String typ, Integer przypisanyId) {}

    public record NewTask(String typ, Integer hulajnogaId, Integer zgloszenieId, Integer przypisanyId,
                          String priorytet, String notatka) {}

    /** A report without a repair task. */
    public record OpenReport(int id, int hulajnogaId, String kategoria, String opis, String priorytet,
                             Integer przypisanyId) {}

    public record ZoneShape(int id, String nazwa, String typ, List<double[]> wielokat) {}

    public record LowBattery(int id, int bateria) {}

    /** A scooter that needs intervention because of one open task of type {@code typ}. */
    public record MapPin(ScooterRef hulajnoga, String typ) {}

    private static final String TASK_SELECT = """
            SELECT t.id, t.typ, t.priorytet, t.status, t.notatka, t.utworzono, t.wykonano, t.zgloszenie_id,
                   t.strefa_docelowa_id AS strefa_id, s.nazwa AS strefa_nazwa, t.przypisany_id,
                   u.imie_nazwisko AS przypisany_imie, g.kategoria,
                   h.id AS h_id, h.kod_qr AS h_kod_qr, h.bateria AS h_bateria, h.szerokosc AS h_szerokosc,
                   h.dlugosc AS h_dlugosc, h.status AS h_status
            FROM zadania_serwisowe t
            LEFT JOIN hulajnogi h ON h.id = t.hulajnoga_id
            LEFT JOIN zgloszenia g ON g.id = t.zgloszenie_id
            LEFT JOIN strefy s ON s.id = t.strefa_docelowa_id
            LEFT JOIN uzytkownicy u ON u.id = t.przypisany_id
            """;

    private static final String VEHICLE_SELECT = """
            SELECT r.zadanie_id, h.id AS h_id, h.kod_qr AS h_kod_qr, h.bateria AS h_bateria,
                   h.szerokosc AS h_szerokosc, h.dlugosc AS h_dlugosc, h.status AS h_status, r.status AS r_status
            FROM relokacje_pojazdy r JOIN hulajnogi h ON h.id = r.hulajnoga_id
            """;

    // ---- reads (own connection) ------------------------------------------------------------------------------

    /** Tasks matching the filter, unsorted and unpaged (the service sorts by distance and pages). */
    public List<TaskRow> findTasks(Filter filter) throws SQLException {
        List<Object> params = new ArrayList<>();
        String where = where(filter, params);
        List<TaskRow> rows = new ArrayList<>();
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(TASK_SELECT + where)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(mapTask(rs));
            }
        }
        return rows;
    }

    /** Relocation vehicles of all tasks matching the filter. */
    public List<VehicleRow> vehicles(Filter filter) throws SQLException {
        List<Object> params = new ArrayList<>();
        String where = where(filter, params);
        String sql = VEHICLE_SELECT + " WHERE r.zadanie_id IN (SELECT t.id FROM zadania_serwisowe t" + where
                + ") ORDER BY r.zadanie_id, r.hulajnoga_id";
        List<VehicleRow> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(mapVehicle(rs));
            }
        }
        return rows;
    }

    /** Number of open tasks (otwarte, w_toku) per type. */
    public Map<String, Integer> openCountByType() throws SQLException {
        Map<String, Integer> counts = new HashMap<>();
        String sql = "SELECT typ, COUNT(*) FROM zadania_serwisowe WHERE status IN ('otwarte', 'w_toku') GROUP BY typ";
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) counts.put(rs.getString(1), rs.getInt(2));
        }
        return counts;
    }

    /** Tasks completed in {@code [from, to)} (ISO local times). */
    public int countDone(String from, String to) throws SQLException {
        String sql = "SELECT COUNT(*) FROM zadania_serwisowe WHERE status = 'wykonane' AND wykonano >= ? AND wykonano < ?";
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            ps.setString(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /**
     * Scooters with an open task that needs intervention: battery, repair, out of zone, and the vehicles of open
     * relocations that are not delivered yet. A scooter can appear once per matching task.
     */
    public List<MapPin> mapPins() throws SQLException {
        String sql = """
                SELECT h.id AS h_id, h.kod_qr AS h_kod_qr, h.bateria AS h_bateria, h.szerokosc AS h_szerokosc,
                       h.dlugosc AS h_dlugosc, h.status AS h_status, z.typ
                FROM zadania_serwisowe z JOIN hulajnogi h ON h.id = z.hulajnoga_id
                WHERE z.status IN ('otwarte', 'w_toku') AND z.typ IN ('bateria', 'naprawa', 'poza_strefa')
                UNION ALL
                SELECT h.id AS h_id, h.kod_qr AS h_kod_qr, h.bateria AS h_bateria, h.szerokosc AS h_szerokosc,
                       h.dlugosc AS h_dlugosc, h.status AS h_status, z.typ
                FROM zadania_serwisowe z
                JOIN relokacje_pojazdy r ON r.zadanie_id = z.id
                JOIN hulajnogi h ON h.id = r.hulajnoga_id
                WHERE z.status IN ('otwarte', 'w_toku') AND z.typ = 'relokacja' AND r.status <> 'dostarczona'
                """;
        List<MapPin> pins = new ArrayList<>();
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) pins.add(new MapPin(scooter(rs, "h_"), rs.getString("typ")));
        }
        return pins;
    }

    /** Every zone with its polygon (empty for unreadable polygons). */
    public List<ZoneShape> zones() throws SQLException {
        try (Connection c = Database.getConnection()) {
            return zones(c);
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

    public List<VehicleRow> vehicles(Connection c, int taskId) throws SQLException {
        List<VehicleRow> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                VEHICLE_SELECT + " WHERE r.zadanie_id = ? ORDER BY r.hulajnoga_id")) {
            ps.setInt(1, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(mapVehicle(rs));
            }
        }
        return rows;
    }

    public List<ZoneShape> zones(Connection c) throws SQLException {
        List<ZoneShape> zones = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT id, nazwa, typ, wielokat FROM strefy ORDER BY id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                zones.add(new ZoneShape(rs.getInt("id"), rs.getString("nazwa"), rs.getString("typ"),
                        ZoneRepository.parsePolygon(rs.getString("wielokat"))));
            }
        }
        return zones;
    }

    /** Scooters the zone rule checks: available or to-be-charged, without an open {@code poza_strefa} task. */
    public List<ScooterRef> zoneCheckCandidates(Connection c) throws SQLException {
        String sql = """
                SELECT h.id AS h_id, h.kod_qr AS h_kod_qr, h.bateria AS h_bateria, h.szerokosc AS h_szerokosc,
                       h.dlugosc AS h_dlugosc, h.status AS h_status
                FROM hulajnogi h
                WHERE h.status IN ('dostepna', 'do_naladowania')
                  AND NOT EXISTS (SELECT 1 FROM zadania_serwisowe z
                                  WHERE z.hulajnoga_id = h.id AND z.typ = 'poza_strefa'
                                    AND z.status IN ('otwarte', 'w_toku'))
                ORDER BY h.id
                """;
        List<ScooterRef> scooters = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) scooters.add(scooter(rs, "h_"));
        }
        return scooters;
    }

    /** Scooters with battery below {@code threshold} (exclusive), by id. */
    public List<LowBattery> lowBattery(Connection c, int threshold) throws SQLException {
        List<LowBattery> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT id, bateria FROM hulajnogi WHERE bateria < ? ORDER BY id")) {
            ps.setInt(1, threshold);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(new LowBattery(rs.getInt(1), rs.getInt(2)));
            }
        }
        return rows;
    }

    /** Unresolved reports that have no {@code naprawa} task at all (a reopened report keeps its closed one). */
    public List<OpenReport> openReportsWithoutRepairTask(Connection c) throws SQLException {
        String sql = """
                SELECT g.id, g.hulajnoga_id, g.kategoria, g.opis, g.priorytet, g.przypisany_id
                FROM zgloszenia g
                WHERE g.status <> 'rozwiazane'
                  AND NOT EXISTS (SELECT 1 FROM zadania_serwisowe z WHERE z.zgloszenie_id = g.id AND z.typ = 'naprawa')
                ORDER BY g.id
                """;
        List<OpenReport> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new OpenReport(rs.getInt(1), rs.getInt(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), nullableInt(rs, 6)));
            }
        }
        return rows;
    }

    public boolean hasOpenTask(Connection c, int scooterId, String typ) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM zadania_serwisowe WHERE hulajnoga_id = ? "
                + "AND typ = ? AND status IN ('otwarte', 'w_toku')")) {
            ps.setInt(1, scooterId);
            ps.setString(2, typ);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // ---- writes (caller's transaction) -----------------------------------------------------------------------

    /** Inserts a task with status {@code otwarte} and returns its id. */
    public int insertTask(Connection c, NewTask t, String now) throws SQLException {
        String sql = """
                INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, przypisany_id, priorytet, status,
                                               notatka, utworzono)
                VALUES (?, ?, ?, ?, ?, 'otwarte', ?, ?)
                """;
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, t.typ());
            setNullableInt(ps, 2, t.hulajnogaId());
            setNullableInt(ps, 3, t.zgloszenieId());
            setNullableInt(ps, 4, t.przypisanyId());
            ps.setString(5, t.priorytet());
            ps.setString(6, t.notatka());
            ps.setString(7, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Brak wygenerowanego id zadania.");
                return keys.getInt(1);
            }
        }
    }

    /** One {@code historia_statusow} row; {@code encja} is one of the table's values ({@code zadanie} here). */
    public void insertHistory(Connection c, String encja, int encjaId, String from, String to, Integer userId,
                              String note, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, notatka, zmieniono)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)) {
            ps.setString(1, encja);
            ps.setInt(2, encjaId);
            ps.setString(3, from);
            ps.setString(4, to);
            setNullableInt(ps, 5, userId);
            ps.setString(6, note);
            ps.setString(7, now);
            ps.executeUpdate();
        }
    }

    /**
     * Starts an open task: {@code w_toku}, assigned to {@code userId}. Conditional on the task still being open and
     * unassigned or already the user's; false when that changed meanwhile.
     */
    public boolean start(Connection c, int taskId, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE zadania_serwisowe SET status = 'w_toku', przypisany_id = ?
                WHERE id = ? AND status = 'otwarte' AND (przypisany_id IS NULL OR przypisany_id = ?)
                """)) {
            ps.setInt(1, userId);
            ps.setInt(2, taskId);
            ps.setInt(3, userId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Completes a task that is {@code w_toku} and assigned to {@code userId}; false when that no longer holds. */
    public boolean complete(Connection c, int taskId, int userId, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE zadania_serwisowe SET status = 'wykonane', wykonano = ?
                WHERE id = ? AND status = 'w_toku' AND przypisany_id = ?
                """)) {
            ps.setString(1, now);
            ps.setInt(2, taskId);
            ps.setInt(3, userId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Puts the scooter at the given position in the given zone. */
    public void moveScooter(Connection c, int scooterId, double lat, double lng, int zoneId, String now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE hulajnogi SET szerokosc = ?, dlugosc = ?, strefa_id = ?, aktualizacja = ? WHERE id = ?
                """)) {
            ps.setDouble(1, lat);
            ps.setDouble(2, lng);
            ps.setInt(3, zoneId);
            ps.setString(4, now);
            ps.setInt(5, scooterId);
            ps.executeUpdate();
        }
    }

    // ---- internals -------------------------------------------------------------------------------------------

    /** {@code WHERE} clause on alias {@code t} for the filter; adds its parameters to {@code params}. */
    private static String where(Filter filter, List<Object> params) {
        StringBuilder where = new StringBuilder(" WHERE t.status IN (")
                .append(String.join(", ", Collections.nCopies(filter.statusy().size(), "?")))
                .append(")");
        params.addAll(filter.statusy());
        if (filter.typ() != null) {
            where.append(" AND t.typ = ?");
            params.add(filter.typ());
        }
        if (filter.przypisanyId() != null) {
            where.append(" AND t.przypisany_id = ?");
            params.add(filter.przypisanyId());
        }
        return where.toString();
    }

    private static TaskRow mapTask(ResultSet rs) throws SQLException {
        return new TaskRow(rs.getInt("id"), rs.getString("typ"), rs.getString("priorytet"), rs.getString("status"),
                rs.getString("notatka"), rs.getString("utworzono"), rs.getString("wykonano"), scooter(rs, "h_"),
                nullableInt(rs, "zgloszenie_id"), rs.getString("kategoria"), nullableInt(rs, "strefa_id"),
                rs.getString("strefa_nazwa"), nullableInt(rs, "przypisany_id"), rs.getString("przypisany_imie"));
    }

    private static VehicleRow mapVehicle(ResultSet rs) throws SQLException {
        return new VehicleRow(rs.getInt("zadanie_id"), scooter(rs, "h_"), rs.getString("r_status"));
    }

    /** The scooter whose columns are aliased with {@code prefix}; null when the join found none. */
    private static ScooterRef scooter(ResultSet rs, String prefix) throws SQLException {
        int id = rs.getInt(prefix + "id");
        if (rs.wasNull()) return null;
        return new ScooterRef(id, rs.getString(prefix + "kod_qr"), rs.getInt(prefix + "bateria"),
                rs.getDouble(prefix + "szerokosc"), rs.getDouble(prefix + "dlugosc"), rs.getString(prefix + "status"));
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    private static Integer nullableInt(ResultSet rs, int column) throws SQLException {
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

    private static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
    }
}
