package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.Tx;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** SQL for fault reports ({@code zgloszenia}) and the side-effects of an unusable ("niezdatna") scooter. */
public class ReportRepository {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    public record ScooterRef(int id, String kodQr) {}

    public record NewReport(int hulajnogaId, int zglaszajacyId, String kategoria, String opis, boolean niezdatna,
                            String priorytet) {}

    public record ReportRow(int id, int hulajnogaId, String kodQr, int zglaszajacyId, String kategoria, String opis,
                            boolean niezdatna, String priorytet, String status, String zdjecie, String utworzono) {}

    public record MyReports(List<ReportRow> rows, long total) {}

    /** Staff listing filters; a null field is not filtered. */
    public record Filter(String status, String priorytet, Integer hulajnogaId, Integer przypisanyId) {}

    public record Person(int id, String imieNazwisko) {}

    /** A report with the names of its reporter and assignee (null when not set). */
    public record AdminRow(int id, int hulajnogaId, String kodQr, Person zglaszajacy, String kategoria, String opis,
                           boolean niezdatna, String priorytet, String status, Person przypisany, String zdjecie,
                           String utworzono) {}

    public record AdminRows(List<AdminRow> rows, long total) {}

    /** One entry of {@code historia_statusow} for a report. */
    public record HistoryRow(int id, String zStatusu, String naStatus, Integer zmienilId, String zmienilLogin,
                             String notatka, String zmieniono) {}

    /** Scooter status and battery, read inside a report transaction. */
    public record ScooterSnapshot(String status, int bateria) {}

    private static final String SELECT = """
            SELECT z.id, z.hulajnoga_id, h.kod_qr, z.zglaszajacy_id, z.kategoria, z.opis, z.niezdatna, z.priorytet,
                   z.status, z.zdjecie, z.utworzono
            FROM zgloszenia z JOIN hulajnogi h ON h.id = z.hulajnoga_id
            """;

    public Optional<ScooterRef> findScooterById(int id) throws SQLException {
        return findScooter("SELECT id, kod_qr FROM hulajnogi WHERE id = ?", ps -> ps.setInt(1, id));
    }

    public Optional<ScooterRef> findScooterByQr(String kodQr) throws SQLException {
        return findScooter("SELECT id, kod_qr FROM hulajnogi WHERE kod_qr = ?", ps -> ps.setString(1, kodQr));
    }

    /**
     * Inserts the report and, for {@code niezdatna}, moves the scooter to {@code w_serwisie} (unless it is being
     * ridden), writes the status history and opens a {@code naprawa} service task – all in one transaction.
     */
    public ReportRow create(NewReport report) throws SQLException {
        String now = LocalDateTime.now(ZONE).format(TIMESTAMP);
        return Tx.run(c -> {
            // Insert first: it takes SQLite's write lock, so the status read below can't go stale.
            int id = insertReport(c, report, now);
            if (report.niezdatna()) {
                markOutOfService(c, report, id, now);
                insertRepairTask(c, report, id, now);
            }
            return findById(c, id).orElseThrow(() -> new SQLException("Zgłoszenie zniknęło po zapisie."));
        });
    }

    public Optional<ReportRow> findById(int id) throws SQLException {
        try (Connection c = Database.getConnection()) {
            return findById(c, id);
        }
    }

    /** Reports filed by {@code userId}, newest first. */
    public MyReports findByReporter(int userId, int limit, long offset) throws SQLException {
        try (Connection c = Database.getConnection()) {
            long total;
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM zgloszenia WHERE zglaszajacy_id = ?")) {
                ps.setInt(1, userId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    total = rs.getLong(1);
                }
            }
            List<ReportRow> rows = new ArrayList<>();
            String sql = SELECT + " WHERE z.zglaszajacy_id = ? ORDER BY z.utworzono DESC, z.id DESC LIMIT ? OFFSET ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                ps.setInt(1, userId);
                ps.setInt(2, limit);
                ps.setLong(3, offset);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) rows.add(map(rs));
                }
            }
            return new MyReports(rows, total);
        }
    }

    /** Sets the photo file name; returns the previous one (null when there was none). */
    public Optional<String> replacePhoto(int reportId, String fileName) throws SQLException {
        return Tx.run(c -> {
            String previous;
            try (PreparedStatement ps = c.prepareStatement("SELECT zdjecie FROM zgloszenia WHERE id = ?")) {
                ps.setInt(1, reportId);
                try (ResultSet rs = ps.executeQuery()) {
                    previous = rs.next() ? rs.getString(1) : null;
                }
            }
            try (PreparedStatement ps = c.prepareStatement(
                    "UPDATE zgloszenia SET zdjecie = ?, zaktualizowano = ? WHERE id = ?")) {
                ps.setString(1, fileName);
                ps.setString(2, LocalDateTime.now(ZONE).format(TIMESTAMP));
                ps.setInt(3, reportId);
                ps.executeUpdate();
            }
            return Optional.ofNullable(previous);
        });
    }

    // ---- staff side: listing, detail, workflow writes ---------------------------------------------------------

    private static final String ADMIN_SELECT = """
            SELECT z.id, z.hulajnoga_id, h.kod_qr, z.zglaszajacy_id, zg.imie_nazwisko, z.kategoria, z.opis,
                   z.niezdatna, z.priorytet, z.status, z.przypisany_id, pz.imie_nazwisko AS przypisany_imie,
                   z.zdjecie, z.utworzono
            FROM zgloszenia z
            JOIN hulajnogi h ON h.id = z.hulajnoga_id
            LEFT JOIN uzytkownicy zg ON zg.id = z.zglaszajacy_id
            LEFT JOIN uzytkownicy pz ON pz.id = z.przypisany_id
            """;

    /** All reports matching {@code filter}, newest first. */
    public AdminRows findAdmin(Filter filter, int limit, long offset) throws SQLException {
        StringBuilder where = new StringBuilder(" WHERE 1 = 1");
        List<Object> params = new ArrayList<>();
        if (filter.status() != null) {
            where.append(" AND z.status = ?");
            params.add(filter.status());
        }
        if (filter.priorytet() != null) {
            where.append(" AND z.priorytet = ?");
            params.add(filter.priorytet());
        }
        if (filter.hulajnogaId() != null) {
            where.append(" AND z.hulajnoga_id = ?");
            params.add(filter.hulajnogaId());
        }
        if (filter.przypisanyId() != null) {
            where.append(" AND z.przypisany_id = ?");
            params.add(filter.przypisanyId());
        }
        try (Connection c = Database.getConnection()) {
            long total;
            try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM zgloszenia z" + where)) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    total = rs.getLong(1);
                }
            }
            List<Object> pageParams = new ArrayList<>(params);
            pageParams.add(limit);
            pageParams.add(offset);
            List<AdminRow> rows = new ArrayList<>();
            String sql = ADMIN_SELECT + where + " ORDER BY z.utworzono DESC, z.id DESC LIMIT ? OFFSET ?";
            try (PreparedStatement ps = c.prepareStatement(sql)) {
                bind(ps, pageParams);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) rows.add(mapAdmin(rs));
                }
            }
            return new AdminRows(rows, total);
        }
    }

    public Optional<AdminRow> findAdmin(int id) throws SQLException {
        try (Connection c = Database.getConnection()) {
            return findAdmin(c, id);
        }
    }

    public Optional<AdminRow> findAdmin(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(ADMIN_SELECT + " WHERE z.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapAdmin(rs)) : Optional.empty();
            }
        }
    }

    /** Status history of a report, oldest first. */
    public List<HistoryRow> history(int reportId) throws SQLException {
        try (Connection c = Database.getConnection()) {
            return history(c, reportId);
        }
    }

    public List<HistoryRow> history(Connection c, int reportId) throws SQLException {
        String sql = """
                SELECT hs.id, hs.z_statusu, hs.na_status, hs.zmienil_id, u.login, hs.notatka, hs.zmieniono
                FROM historia_statusow hs
                LEFT JOIN uzytkownicy u ON u.id = hs.zmienil_id
                WHERE hs.encja = 'zgloszenie' AND hs.encja_id = ?
                ORDER BY hs.zmieniono, hs.id
                """;
        List<HistoryRow> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, reportId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new HistoryRow(rs.getInt("id"), rs.getString("z_statusu"), rs.getString("na_status"),
                            (Integer) rs.getObject("zmienil_id"), rs.getString("login"), rs.getString("notatka"),
                            rs.getString("zmieniono")));
                }
            }
        }
        return rows;
    }

    /** Moves the report from {@code from} to {@code to}; false when its status changed meanwhile. */
    public boolean updateStatus(Connection c, int id, String from, String to, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE zgloszenia SET status = ?, zaktualizowano = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, to);
            ps.setString(2, now);
            ps.setInt(3, id);
            ps.setString(4, from);
            return ps.executeUpdate() == 1;
        }
    }

    public void setAssignee(Connection c, int id, int userId, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE zgloszenia SET przypisany_id = ?, zaktualizowano = ? WHERE id = ?")) {
            ps.setInt(1, userId);
            ps.setString(2, now);
            ps.setInt(3, id);
            ps.executeUpdate();
        }
    }

    public void setPriority(Connection c, int id, String priorytet, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE zgloszenia SET priorytet = ?, zaktualizowano = ? WHERE id = ?")) {
            ps.setString(1, priorytet);
            ps.setString(2, now);
            ps.setInt(3, id);
            ps.executeUpdate();
        }
    }

    /** Unresolved reports of a scooter other than {@code exceptReportId}. */
    public int countOtherUnresolved(Connection c, int scooterId, int exceptReportId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM zgloszenia WHERE hulajnoga_id = ? AND id <> ? AND status <> 'rozwiazane'")) {
            ps.setInt(1, scooterId);
            ps.setInt(2, exceptReportId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    public Optional<ScooterSnapshot> scooterSnapshot(Connection c, int scooterId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT status, bateria FROM hulajnogi WHERE id = ?")) {
            ps.setInt(1, scooterId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new ScooterSnapshot(rs.getString(1), rs.getInt(2))) : Optional.empty();
            }
        }
    }

    /** Conditional on {@code from}; false when the scooter changed meanwhile. */
    public boolean setScooterStatus(Connection c, int scooterId, String from, String to, String now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE hulajnogi SET status = ?, aktualizacja = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, to);
            ps.setString(2, now);
            ps.setInt(3, scooterId);
            ps.setString(4, from);
            return ps.executeUpdate() == 1;
        }
    }

    /** One {@code historia_statusow} row; {@code encja} is 'zgloszenie' or 'hulajnoga'. */
    public void insertHistory(Connection c, String encja, int encjaId, String from, String to, int userId,
                              String note, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, notatka, zmieniono)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """)) {
            ps.setString(1, encja);
            ps.setInt(2, encjaId);
            ps.setString(3, from);
            ps.setString(4, to);
            ps.setInt(5, userId);
            ps.setString(6, note);
            ps.setString(7, now);
            ps.executeUpdate();
        }
    }

    private static AdminRow mapAdmin(ResultSet rs) throws SQLException {
        int reporterId = rs.getInt("zglaszajacy_id");
        Person reporter = rs.wasNull() ? null : new Person(reporterId, rs.getString("imie_nazwisko"));
        int assigneeId = rs.getInt("przypisany_id");
        Person assignee = rs.wasNull() ? null : new Person(assigneeId, rs.getString("przypisany_imie"));
        return new AdminRow(rs.getInt("id"), rs.getInt("hulajnoga_id"), rs.getString("kod_qr"), reporter,
                rs.getString("kategoria"), rs.getString("opis"), rs.getInt("niezdatna") == 1,
                rs.getString("priorytet"), rs.getString("status"), assignee, rs.getString("zdjecie"),
                rs.getString("utworzono"));
    }

    private static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
    }

    /** True when {@code userId} filed a report that references the uploaded file {@code fileName}. */
    public boolean isPhotoOwnedBy(String fileName, int userId) throws SQLException {
        String sql = "SELECT 1 FROM zgloszenia WHERE zdjecie = ? AND zglaszajacy_id = ? LIMIT 1";
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, fileName);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** The scooter of the user's most recent (non-cancelled) ride. */
    public Optional<ScooterRef> findLastRiddenScooter(int userId) throws SQLException {
        String sql = """
                SELECT h.id, h.kod_qr FROM przejazdy p JOIN hulajnogi h ON h.id = p.hulajnoga_id
                WHERE p.uzytkownik_id = ? AND p.status <> 'anulowany'
                ORDER BY p.rozpoczecie DESC, p.id DESC LIMIT 1
                """;
        return findScooter(sql, ps -> ps.setInt(1, userId));
    }

    // ---- internals --------------------------------------------------------------------------------------------

    private interface Binder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    private static Optional<ScooterRef> findScooter(String sql, Binder binder) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            binder.bind(ps);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new ScooterRef(rs.getInt(1), rs.getString(2))) : Optional.empty();
            }
        }
    }

    private static int insertReport(Connection c, NewReport r, String now) throws SQLException {
        String sql = """
                INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, opis, niezdatna, priorytet, status,
                                        utworzono)
                VALUES (?, ?, ?, ?, ?, ?, 'nowe', ?)
                """;
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, r.hulajnogaId());
            ps.setInt(2, r.zglaszajacyId());
            ps.setString(3, r.kategoria());
            ps.setString(4, r.opis());
            ps.setInt(5, r.niezdatna() ? 1 : 0);
            ps.setString(6, r.priorytet());
            ps.setString(7, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Brak wygenerowanego id zgłoszenia.");
                return keys.getInt(1);
            }
        }
    }

    private static void markOutOfService(Connection c, NewReport r, int reportId, String now) throws SQLException {
        String previous;
        try (PreparedStatement ps = c.prepareStatement("SELECT status FROM hulajnogi WHERE id = ?")) {
            ps.setInt(1, r.hulajnogaId());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Hulajnoga zniknęła w trakcie zgłoszenia.");
                previous = rs.getString(1);
            }
        }
        if ("w_uzyciu".equals(previous) || "w_serwisie".equals(previous)) return; // ride goes on / already in service

        String update = """
                UPDATE hulajnogi SET status = 'w_serwisie', zarezerwowana_przez = NULL, zarezerwowana_do = NULL
                WHERE id = ? AND status = ?
                """;
        try (PreparedStatement ps = c.prepareStatement(update)) {
            ps.setInt(1, r.hulajnogaId());
            ps.setString(2, previous);
            if (ps.executeUpdate() == 0) return; // changed concurrently – leave it to the other writer
        }
        String history = """
                INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, notatka, zmieniono)
                VALUES ('hulajnoga', ?, ?, 'w_serwisie', ?, ?, ?)
                """;
        try (PreparedStatement ps = c.prepareStatement(history)) {
            ps.setInt(1, r.hulajnogaId());
            ps.setString(2, previous);
            ps.setInt(3, r.zglaszajacyId());
            ps.setString(4, "Zgłoszenie #" + reportId + ": hulajnoga niezdatna do jazdy");
            ps.setString(5, now);
            ps.executeUpdate();
        }
    }

    private static void insertRepairTask(Connection c, NewReport r, int reportId, String now) throws SQLException {
        String sql = """
                INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, priorytet, status, notatka, utworzono)
                VALUES ('naprawa', ?, ?, ?, 'otwarte', ?, ?)
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, r.hulajnogaId());
            ps.setInt(2, reportId);
            ps.setString(3, r.priorytet());
            ps.setString(4, r.opis() == null ? r.kategoria() : r.kategoria() + ": " + r.opis());
            ps.setString(5, now);
            ps.executeUpdate();
        }
    }

    private static Optional<ReportRow> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(SELECT + " WHERE z.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    private static ReportRow map(ResultSet rs) throws SQLException {
        return new ReportRow(rs.getInt("id"), rs.getInt("hulajnoga_id"), rs.getString("kod_qr"),
                rs.getInt("zglaszajacy_id"), rs.getString("kategoria"), rs.getString("opis"),
                rs.getInt("niezdatna") == 1, rs.getString("priorytet"), rs.getString("status"),
                rs.getString("zdjecie"), rs.getString("utworzono"));
    }
}
