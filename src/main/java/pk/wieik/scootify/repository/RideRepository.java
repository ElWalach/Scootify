package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

/** Rides ({@code przejazdy}): starting a ride and looking up the active one. Methods with a connection join a tx. */
public class RideRepository {
    public record RideRow(int id, int uzytkownikId, int hulajnogaId, String status, String rozpoczecie,
                          String zakonczenie, double dystansKm, double koszt, double oplataDodatkowa,
                          double startSzer, double startDl, Double koniecSzer, Double koniecDl) {}

    private static final String SELECT = """
            SELECT id, uzytkownik_id, hulajnoga_id, status, rozpoczecie, zakonczenie, dystans_km, koszt,
                   oplata_dodatkowa, start_szer, start_dl, koniec_szer, koniec_dl
            FROM przejazdy
            """;

    /** The user's ride in status {@code aktywny} or {@code wstrzymany}, if any. */
    public Optional<RideRow> findActiveByUser(Connection connection, int userId) throws SQLException {
        return one(connection, "WHERE uzytkownik_id = ? AND status IN ('aktywny', 'wstrzymany')", userId);
    }

    public Optional<RideRow> findById(int id) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            return one(connection, "WHERE id = ?", id);
        }
    }

    /** Inserts a new {@code aktywny} ride starting at the given coordinates; returns its id. */
    public int insertActive(Connection connection, int userId, int scooterId, String startedAt, double lat,
                            double lng) throws SQLException {
        String sql = "INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status, start_szer, start_dl) "
                + "VALUES (?, ?, ?, 'aktywny', ?, ?)";
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, userId);
            ps.setInt(2, scooterId);
            ps.setString(3, startedAt);
            ps.setDouble(4, lat);
            ps.setDouble(5, lng);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    private static Optional<RideRow> one(Connection connection, String where, int param) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(SELECT + where)) {
            ps.setInt(1, param);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                return Optional.of(new RideRow(rs.getInt("id"), rs.getInt("uzytkownik_id"), rs.getInt("hulajnoga_id"),
                        rs.getString("status"), rs.getString("rozpoczecie"), rs.getString("zakonczenie"),
                        rs.getDouble("dystans_km"), rs.getDouble("koszt"), rs.getDouble("oplata_dodatkowa"),
                        rs.getDouble("start_szer"), rs.getDouble("start_dl"),
                        nullableDouble(rs, "koniec_szer"), nullableDouble(rs, "koniec_dl")));
            }
        }
    }

    private static Double nullableDouble(ResultSet rs, String column) throws SQLException {
        double value = rs.getDouble(column);
        return rs.wasNull() ? null : value;
    }
}
