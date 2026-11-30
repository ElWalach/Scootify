package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Read-only ride history of one user (finished and unpaid rides; active/cancelled ones are not history). */
public class RideHistoryRepository {
    private static final String HISTORY = "r.uzytkownik_id = ? AND r.status IN ('zakonczony', 'nieoplacony') "
            + "AND r.rozpoczecie >= ? AND r.rozpoczecie < ?";

    /** Start/end coordinates are null for stage-1 rides that never recorded them. */
    public record RideRow(int id, String rozpoczecie, String zakonczenie, double dystansKm, double koszt,
                          double oplataDodatkowa, String status, int hulajnogaId, String kodQr,
                          Double startSzer, Double startDl, Double koniecSzer, Double koniecDl) {}

    public record Totals(long liczba, double km, double kwota) {}

    /** Totals over the same filter as {@link #find}; {@code kwota} = fare + extra fees. */
    public Totals totals(int userId, String from, String to) throws SQLException {
        String sql = "SELECT COUNT(*), COALESCE(SUM(r.dystans_km), 0), COALESCE(SUM(r.koszt + r.oplata_dodatkowa), 0) "
                + "FROM przejazdy r WHERE " + HISTORY;
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, userId, from, to);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return new Totals(rs.getLong(1), rs.getDouble(2), rs.getDouble(3));
            }
        }
    }

    /** Rides started in [{@code from}, {@code to}) (ISO strings), newest first. */
    public List<RideRow> find(int userId, String from, String to, long offset, int limit) throws SQLException {
        String sql = """
                SELECT r.id, r.rozpoczecie, r.zakonczenie, r.dystans_km, r.koszt, r.oplata_dodatkowa, r.status,
                       r.hulajnoga_id, h.kod_qr, r.start_szer, r.start_dl, r.koniec_szer, r.koniec_dl
                FROM przejazdy r JOIN hulajnogi h ON h.id = r.hulajnoga_id
                WHERE\s""" + HISTORY + " ORDER BY r.rozpoczecie DESC, r.id DESC LIMIT ? OFFSET ?";
        List<RideRow> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, userId, from, to);
            ps.setInt(4, limit);
            ps.setLong(5, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new RideRow(rs.getInt("id"), rs.getString("rozpoczecie"), rs.getString("zakonczenie"),
                            rs.getDouble("dystans_km"), rs.getDouble("koszt"), rs.getDouble("oplata_dodatkowa"),
                            rs.getString("status"), rs.getInt("hulajnoga_id"), rs.getString("kod_qr"),
                            nullableDouble(rs, "start_szer"), nullableDouble(rs, "start_dl"),
                            nullableDouble(rs, "koniec_szer"), nullableDouble(rs, "koniec_dl")));
                }
            }
        }
        return rows;
    }

    private static void bind(PreparedStatement ps, int userId, String from, String to) throws SQLException {
        ps.setInt(1, userId);
        ps.setString(2, from);
        ps.setString(3, to);
    }

    private static Double nullableDouble(ResultSet rs, String column) throws SQLException {
        double value = rs.getDouble(column);
        return rs.wasNull() ? null : value;
    }
}
