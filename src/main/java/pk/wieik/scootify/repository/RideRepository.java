package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Optional;

/** Rides ({@code przejazdy}): starting, pausing and finishing a ride and looking up the active one. Methods with a connection join a tx. */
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

    public Optional<RideRow> findById(Connection connection, int id) throws SQLException {
        return one(connection, "WHERE id = ?", id);
    }

    /** {@code from → to} only if the ride is still in {@code from}; false when it changed meanwhile. */
    public boolean changeStatus(Connection connection, int id, String from, String to) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "UPDATE przejazdy SET status = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, to);
            ps.setInt(2, id);
            ps.setString(3, from);
            return ps.executeUpdate() == 1;
        }
    }

    /** Closes a running ride; false (nothing written) when it is not {@code aktywny}/{@code wstrzymany} any more. */
    public boolean finish(Connection connection, int id, String status, String endedAt, double km, double cost,
                          double penalty, double endLat, double endLng, Integer packageId) throws SQLException {
        String sql = "UPDATE przejazdy SET status = ?, zakonczenie = ?, dystans_km = ?, koszt = ?, "
                + "oplata_dodatkowa = ?, koniec_szer = ?, koniec_dl = ?, pakiet_id = ? "
                + "WHERE id = ? AND status IN ('aktywny', 'wstrzymany')";
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, endedAt);
            ps.setDouble(3, km);
            ps.setDouble(4, cost);
            ps.setDouble(5, penalty);
            ps.setDouble(6, endLat);
            ps.setDouble(7, endLng);
            ps.setObject(8, packageId);
            ps.setInt(9, id);
            return ps.executeUpdate() == 1;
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
