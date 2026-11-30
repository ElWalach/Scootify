package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Read-only aggregates and listings for the admin dashboard and the rentals table. */
public class AdminStatsRepository {
    /** Battery level below which a scooter counts as critical. */
    public static final int CRITICAL_BATTERY = 10;
    public static final int CSV_MAX_ROWS = 10_000;

    /** Sort whitelist: public sort key → SQL alias/column (never taken from user input directly). */
    private static final Map<String, String> SORTS = Map.of(
            "rozpoczecie", "r.rozpoczecie",
            "koszt", "koszt_razem",
            "czas", "czas_sek");

    /** Rentals filter; every field except {@code sort} may be null. {@code from}/{@code toExclusive} are ISO times. */
    public record RentalFilter(String status, String q, String from, String toExclusive, String sort,
                               boolean descending) {}

    public record ScooterRef(int id, String kodQr) {}

    public record OpenReport(int id, ScooterRef hulajnoga, String kategoria, String priorytet, String utworzono) {}

    public record RentalRow(int id, int klientId, String imieNazwisko, String email, ScooterRef hulajnoga,
                            String rozpoczecie, long czasSek, double koszt, String status) {}

    /** Scooter count per status (only statuses that occur). */
    public Map<String, Integer> scootersByStatus() throws SQLException {
        Map<String, Integer> result = new LinkedHashMap<>();
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT status, COUNT(*) FROM hulajnogi GROUP BY status");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) result.put(rs.getString(1), rs.getInt(2));
        }
        return result;
    }

    public int criticalBatteries() throws SQLException {
        return count("SELECT COUNT(*) FROM hulajnogi WHERE bateria < ?", CRITICAL_BATTERY);
    }

    /** Sum of |kwota| of ride, penalty and package transactions created in [{@code from}, {@code to}). */
    public double revenue(String from, String to) throws SQLException {
        String sql = "SELECT COALESCE(SUM(ABS(kwota)), 0) FROM transakcje "
                + "WHERE typ IN ('przejazd', 'kara', 'pakiet') AND utworzono >= ? AND utworzono < ?";
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, from);
            ps.setString(2, to);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getDouble(1);
            }
        }
    }

    public int reportsCreatedBetween(String from, String to) throws SQLException {
        return count("SELECT COUNT(*) FROM zgloszenia WHERE utworzono >= ? AND utworzono < ?", from, to);
    }

    /** Unresolved reports: most urgent first, then oldest first. */
    public List<OpenReport> openReports(int limit) throws SQLException {
        String sql = """
                SELECT z.id, z.hulajnoga_id, h.kod_qr, z.kategoria, z.priorytet, z.utworzono
                FROM zgloszenia z JOIN hulajnogi h ON h.id = z.hulajnoga_id
                WHERE z.status <> 'rozwiazane'
                ORDER BY CASE z.priorytet WHEN 'pilne' THEN 0 WHEN 'wysoki' THEN 1 WHEN 'sredni' THEN 2 ELSE 3 END,
                         z.utworzono, z.id
                LIMIT ?""";
        List<OpenReport> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, limit);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new OpenReport(rs.getInt(1), new ScooterRef(rs.getInt(2), rs.getString(3)),
                            rs.getString(4), rs.getString(5), rs.getString(6)));
                }
            }
        }
        return rows;
    }

    // ---- rentals ----------------------------------------------------------------------------------------------

    public long countRentals(RentalFilter filter) throws SQLException {
        Where where = where(filter);
        String sql = "SELECT COUNT(*) FROM przejazdy r JOIN uzytkownicy u ON u.id = r.uzytkownik_id "
                + "JOIN hulajnogi h ON h.id = r.hulajnoga_id" + where.sql();
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, where.params(), 1);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    /** One page of rentals; {@code now} (ISO) is the end of still-running rides (cancelled ones last 0 s). */
    public List<RentalRow> findRentals(RentalFilter filter, String now, long offset, int limit) throws SQLException {
        Where where = where(filter);
        String column = SORTS.getOrDefault(filter.sort(), SORTS.get("rozpoczecie"));
        String sql = """
                SELECT r.id, r.uzytkownik_id, COALESCE(NULLIF(u.imie_nazwisko, ''), u.login) AS klient, u.email,
                       r.hulajnoga_id, h.kod_qr, r.rozpoczecie, r.status,
                       r.koszt + r.oplata_dodatkowa AS koszt_razem,
                       MAX(0, CAST(strftime('%s', CASE
                                  WHEN r.zakonczenie IS NOT NULL THEN r.zakonczenie
                                  WHEN r.status IN ('aktywny', 'wstrzymany') THEN ?
                                  ELSE r.rozpoczecie END) AS INTEGER)
                              - CAST(strftime('%s', r.rozpoczecie) AS INTEGER)) AS czas_sek
                FROM przejazdy r JOIN uzytkownicy u ON u.id = r.uzytkownik_id
                JOIN hulajnogi h ON h.id = r.hulajnoga_id""" + where.sql()
                + " ORDER BY " + column + (filter.descending() ? " DESC" : " ASC") + ", r.id DESC LIMIT ? OFFSET ?";
        List<RentalRow> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, now);
            int next = bind(ps, where.params(), 2);
            ps.setInt(next, limit);
            ps.setLong(next + 1, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new RentalRow(rs.getInt("id"), rs.getInt("uzytkownik_id"), rs.getString("klient"),
                            rs.getString("email"), new ScooterRef(rs.getInt("hulajnoga_id"), rs.getString("kod_qr")),
                            rs.getString("rozpoczecie"), rs.getLong("czas_sek"), rs.getDouble("koszt_razem"),
                            rs.getString("status")));
                }
            }
        }
        return rows;
    }

    private record Where(String sql, List<Object> params) {}

    private static Where where(RentalFilter f) {
        List<String> clauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        if (f.status() != null) {
            clauses.add("r.status = ?");
            params.add(f.status());
        }
        if (f.q() != null) {
            String like = "%" + f.q().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
            clauses.add("(u.imie_nazwisko LIKE ? ESCAPE '\\' OR u.email LIKE ? ESCAPE '\\' "
                    + "OR h.kod_qr LIKE ? ESCAPE '\\')");
            params.add(like);
            params.add(like);
            params.add(like);
        }
        if (f.from() != null) {
            clauses.add("r.rozpoczecie >= ?");
            params.add(f.from());
        }
        if (f.toExclusive() != null) {
            clauses.add("r.rozpoczecie < ?");
            params.add(f.toExclusive());
        }
        return new Where(clauses.isEmpty() ? "" : " WHERE " + String.join(" AND ", clauses), params);
    }

    /** Binds {@code params} from {@code index}; returns the next free index. */
    private static int bind(PreparedStatement ps, List<Object> params, int index) throws SQLException {
        for (Object param : params) ps.setObject(index++, param);
        return index;
    }

    private static int count(String sql, Object... params) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, List.of(params), 1);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }
}
