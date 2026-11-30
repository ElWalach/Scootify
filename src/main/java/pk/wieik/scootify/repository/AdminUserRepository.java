package pk.wieik.scootify.repository;

import org.sqlite.Function;
import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * SQL for the admin users API. Every connection registers {@code scootify_zawiera(haystack, needle)}: SQLite's
 * {@code LIKE} folds only ASCII, so the search is a Java substring test instead (Unicode-aware, and {@code %} and
 * {@code _} are plain characters). Writes that must be atomic run through {@link #inTransaction} ({@code BEGIN
 * IMMEDIATE}); the table and column names in the SQL are constants, user input is always bound.
 */
public class AdminUserRepository {
    static final String CONTAINS = "scootify_zawiera";

    /** Work done on one connection; any exception rolls back an {@link #inTransaction} call. */
    public interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    /** Listing filter; null = not set. {@code uprawnienia}: 0 klient, 1 serwisant, 2 administrator. */
    public record Filter(String q, Integer uprawnienia, Boolean zablokowany) {}

    public record Account(int id, String login, String imieNazwisko, String email, String telefon, int uprawnienia,
                          double saldo, boolean zablokowany, String utworzono) {
        /** Administrator who is not blocked: the only kind that counts for the last-admin rule. */
        public boolean aktywnyAdministrator() {
            return uprawnienia == 2 && !zablokowany;
        }
    }

    public record Row(Account account, int liczbaPrzejazdow, String ostatniPrzejazd) {}

    public record RideRow(int id, String rozpoczecie, String zakonczenie, String status, double koszt,
                          int hulajnogaId, String kodQr) {}

    public record TransactionTotals(int liczba, double suma, String ostatnia) {}

    /** Every column that references {@code uzytkownicy(id)} (see V1–V3); a user with any of them cannot be deleted. */
    private static final String[][] REFERENCES = {
            {"przejazdy", "uzytkownik_id"},
            {"transakcje", "uzytkownik_id"},
            {"pakiety_uzytkownika", "uzytkownik_id"},
            {"zgloszenia", "zglaszajacy_id"},
            {"zgloszenia", "przypisany_id"},
            {"zadania_serwisowe", "przypisany_id"},
            {"diagnostyka", "serwisant_id"},
            {"historia_statusow", "zmienil_id"},
            {"hulajnogi", "zarezerwowana_przez"},
    };

    private static final String ROW_SELECT = """
            SELECT u.id, u.login, u.imie_nazwisko, u.email, u.telefon, u.uprawnienia, u.saldo, u.zablokowany,
                   u.utworzono,
                   (SELECT COUNT(*) FROM przejazdy p WHERE p.uzytkownik_id = u.id) AS liczba_przejazdow,
                   (SELECT MAX(p.rozpoczecie) FROM przejazdy p WHERE p.uzytkownik_id = u.id) AS ostatni_przejazd
            FROM uzytkownicy u""";

    /** Runs {@code work} on a fresh connection without a transaction (reads). */
    public <T> T read(Work<T> work) throws SQLException {
        try (Connection connection = open()) {
            return work.run(connection);
        }
    }

    /** Runs {@code work} in one {@code BEGIN IMMEDIATE} transaction: the write lock is taken before any read. */
    public <T> T inTransaction(Work<T> work) throws SQLException {
        try (Connection connection = open()) {
            try (Statement st = connection.createStatement()) {
                st.execute("BEGIN IMMEDIATE");
            }
            try {
                T result = work.run(connection);
                try (Statement st = connection.createStatement()) {
                    st.execute("COMMIT");
                }
                return result;
            } catch (Throwable t) {
                try (Statement st = connection.createStatement()) {
                    st.execute("ROLLBACK");
                } catch (SQLException rollbackFailure) {
                    t.addSuppressed(rollbackFailure);
                }
                throw t;
            }
        }
    }

    static Connection open() throws SQLException {
        Connection connection = Database.getConnection();
        try {
            Function.create(connection, CONTAINS, new Contains());
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
        return connection;
    }

    // ---- listing and reads ------------------------------------------------------------------------------------

    public long count(Connection c, Filter filter) throws SQLException {
        List<Object> params = new ArrayList<>();
        String sql = "SELECT COUNT(*) FROM uzytkownicy u" + where(filter, params);
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    public List<Row> findPage(Connection c, Filter filter, long offset, int limit) throws SQLException {
        List<Object> params = new ArrayList<>();
        String sql = ROW_SELECT + where(filter, params) + " ORDER BY u.id LIMIT ? OFFSET ?";
        params.add(limit);
        params.add(offset);
        return rows(c, sql, params);
    }

    public Optional<Row> findRow(Connection c, int id) throws SQLException {
        List<Row> found = rows(c, ROW_SELECT + " WHERE u.id = ?", List.of(id));
        return found.isEmpty() ? Optional.empty() : Optional.of(found.get(0));
    }

    public Optional<Account> findAccount(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id, login, imie_nazwisko, email, telefon, uprawnienia, saldo, zablokowany, utworzono "
                        + "FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(account(rs)) : Optional.empty();
            }
        }
    }

    /** Most recent rides of the user (newest first), with the scooter's QR code. */
    public List<RideRow> recentRides(Connection c, int userId, int limit) throws SQLException {
        String sql = """
                SELECT p.id, p.rozpoczecie, p.zakonczenie, p.status, p.koszt + p.oplata_dodatkowa AS koszt_razem,
                       h.id AS hulajnoga_id, h.kod_qr
                FROM przejazdy p JOIN hulajnogi h ON h.id = p.hulajnoga_id
                WHERE p.uzytkownik_id = ?
                ORDER BY p.rozpoczecie DESC, p.id DESC
                LIMIT ?""";
        List<RideRow> result = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new RideRow(rs.getInt("id"), rs.getString("rozpoczecie"), rs.getString("zakonczenie"),
                            rs.getString("status"), rs.getDouble("koszt_razem"), rs.getInt("hulajnoga_id"),
                            rs.getString("kod_qr")));
                }
            }
        }
        return result;
    }

    public TransactionTotals transactionTotals(Connection c, int userId) throws SQLException {
        String sql = "SELECT COUNT(*), COALESCE(SUM(kwota), 0), MAX(utworzono) FROM transakcje WHERE uzytkownik_id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new TransactionTotals(rs.getInt(1), rs.getDouble(2), rs.getString(3));
            }
        }
    }

    // ---- checks used by the service rules --------------------------------------------------------------------

    public long countActiveAdmins(Connection c) throws SQLException {
        return scalar(c, "SELECT COUNT(*) FROM uzytkownicy WHERE uprawnienia = 2 AND zablokowany = 0");
    }

    /** Rides that are still running (or paused) for this user. */
    public long countRunningRides(Connection c, int userId) throws SQLException {
        return scalar(c,
                "SELECT COUNT(*) FROM przejazdy WHERE uzytkownik_id = ? AND status IN ('aktywny', 'wstrzymany')",
                userId);
    }

    /** True if the e-mail is already a login or an e-mail of another account (case-insensitive). */
    public boolean emailOrLoginTaken(Connection c, String email) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM uzytkownicy WHERE login = ? OR email = ? COLLATE NOCASE LIMIT 1")) {
            ps.setString(1, email);
            ps.setString(2, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Number of rows that still reference the user through any foreign key. */
    public long countReferences(Connection c, int userId) throws SQLException {
        long total = 0;
        for (String[] ref : REFERENCES) {
            total += scalar(c, "SELECT COUNT(*) FROM " + ref[0] + " WHERE " + ref[1] + " = ?", userId);
        }
        return total;
    }

    // ---- writes (inside a transaction) -------------------------------------------------------------------------

    /**
     * Releases the scooters the user has reserved (status {@code zarezerwowana} → {@code dostepna}) and writes a
     * {@code historia_statusow} row for each. Returns the number of released scooters.
     */
    public int releaseReservations(Connection c, int userId, int actorId, String now) throws SQLException {
        List<Integer> scooters = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT id FROM hulajnogi WHERE zarezerwowana_przez = ? AND status = 'zarezerwowana'")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) scooters.add(rs.getInt(1));
            }
        }
        if (scooters.isEmpty()) return 0;
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE hulajnogi SET status = 'dostepna', zarezerwowana_przez = NULL, zarezerwowana_do = NULL "
                        + "WHERE zarezerwowana_przez = ? AND status = 'zarezerwowana'")) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, notatka, zmieniono) "
                        + "VALUES ('hulajnoga', ?, 'zarezerwowana', 'dostepna', ?, ?, ?)")) {
            for (int scooterId : scooters) {
                ps.setInt(1, scooterId);
                ps.setInt(2, actorId);
                ps.setString(3, "Zablokowanie konta użytkownika #" + userId);
                ps.setString(4, now);
                ps.addBatch();
            }
            ps.executeBatch();
        }
        return scooters.size();
    }

    public void setBlocked(Connection c, int userId, boolean blocked) throws SQLException {
        update(c, "UPDATE uzytkownicy SET zablokowany = ? WHERE id = ?", blocked ? 1 : 0, userId);
    }

    public void setRole(Connection c, int userId, int uprawnienia) throws SQLException {
        update(c, "UPDATE uzytkownicy SET uprawnienia = ? WHERE id = ?", uprawnienia, userId);
    }

    /** Inserts an account with login = e-mail and saldo 0; returns its id. */
    public int insertUser(Connection c, String email, String passwordHash, String imieNazwisko, String telefon,
                          int uprawnienia, String utworzono) throws SQLException {
        String sql = "INSERT INTO uzytkownicy (login, haslo, uprawnienia, imie_nazwisko, email, telefon, "
                + "zgoda_marketing, utworzono) VALUES (?, ?, ?, ?, ?, ?, 0, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, email);
            ps.setString(2, passwordHash);
            ps.setInt(3, uprawnienia);
            ps.setString(4, imieNazwisko);
            ps.setString(5, email);
            ps.setString(6, telefon);
            ps.setString(7, utworzono);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Brak identyfikatora nowego użytkownika");
                return keys.getInt(1);
            }
        }
    }

    public void deleteUser(Connection c, int userId) throws SQLException {
        update(c, "DELETE FROM uzytkownicy WHERE id = ?", userId);
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    private static String where(Filter filter, List<Object> params) {
        List<String> clauses = new ArrayList<>();
        if (filter.q() != null) {
            clauses.add("(" + CONTAINS + "(u.imie_nazwisko, ?) = 1 OR " + CONTAINS + "(u.login, ?) = 1 OR "
                    + CONTAINS + "(u.email, ?) = 1 OR " + CONTAINS + "(u.telefon, ?) = 1)");
            for (int i = 0; i < 4; i++) params.add(filter.q());
        }
        if (filter.uprawnienia() != null) {
            clauses.add("u.uprawnienia = ?");
            params.add(filter.uprawnienia());
        }
        if (filter.zablokowany() != null) {
            clauses.add("u.zablokowany = ?");
            params.add(filter.zablokowany() ? 1 : 0);
        }
        return clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses);
    }

    private static List<Row> rows(Connection c, String sql, List<Object> params) throws SQLException {
        List<Row> result = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new Row(account(rs), rs.getInt("liczba_przejazdow"), rs.getString("ostatni_przejazd")));
                }
            }
        }
        return result;
    }

    private static Account account(ResultSet rs) throws SQLException {
        return new Account(rs.getInt("id"), rs.getString("login"), rs.getString("imie_nazwisko"),
                rs.getString("email"), rs.getString("telefon"), rs.getInt("uprawnienia"), rs.getDouble("saldo"),
                rs.getInt("zablokowany") == 1, rs.getString("utworzono"));
    }

    private static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) ps.setObject(i + 1, params.get(i));
    }

    private static long scalar(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, List.of(params));
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static void update(Connection c, String sql, Object... params) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, List.of(params));
            ps.executeUpdate();
        }
    }

    /** Case-insensitive (Unicode) substring test; NULL on either side never matches. */
    private static final class Contains extends Function {
        @Override
        protected void xFunc() throws SQLException {
            String haystack = value_text(0); // sqlite-jdbc argument indexes are zero-based
            String needle = value_text(1);
            result(haystack != null && needle != null && fold(haystack).contains(fold(needle)) ? 1 : 0);
        }

        private static String fold(String text) {
            return Normalizer.normalize(text, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        }
    }
}
