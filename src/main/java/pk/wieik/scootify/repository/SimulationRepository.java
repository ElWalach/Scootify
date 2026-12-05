package pk.wieik.scootify.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * Statements of the fleet simulation ({@code service.SimulationScheduler}). Every method takes the tick's connection,
 * so one tick is one transaction. Only the scooter's own row is written; rides, wallets and battery are not touched.
 */
public class SimulationRepository {
    /** One scooter as the tick sees it; {@code rideStatus} is {@code aktywny}, {@code wstrzymany} or null. */
    public record FleetRow(int id, String status, Integer zarezerwowanaPrzez, String zarezerwowanaDo,
                           double szerokosc, double dlugosc, boolean online, String rideStatus) {}

    /** All scooters with the status of their running ride, if any (at most one: unique index on przejazdy). */
    public List<FleetRow> loadFleet(Connection c) throws SQLException {
        String sql = """
                SELECT h.id, h.status, h.zarezerwowana_przez, h.zarezerwowana_do, h.szerokosc, h.dlugosc, h.online,
                       (SELECT p.status FROM przejazdy p
                        WHERE p.hulajnoga_id = h.id AND p.status IN ('aktywny', 'wstrzymany')) AS ride_status
                FROM hulajnogi h
                ORDER BY h.id
                """;
        List<FleetRow> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                int by = rs.getInt("zarezerwowana_przez");
                rows.add(new FleetRow(rs.getInt("id"), rs.getString("status"),
                        rs.wasNull() ? null : by, rs.getString("zarezerwowana_do"),
                        rs.getDouble("szerokosc"), rs.getDouble("dlugosc"), rs.getInt("online") == 1,
                        rs.getString("ride_status")));
            }
        }
        return rows;
    }

    /**
     * Frees a reservation that ran out before {@code now} and writes its history row (no user: made by the system).
     * Conditional on the expired state, so a reservation renewed meanwhile is left alone; false then.
     */
    public boolean releaseExpired(Connection c, int scooterId, String reservedUntil, String now) throws SQLException {
        String update = "UPDATE hulajnogi SET status = 'dostepna', zarezerwowana_przez = NULL, "
                + "zarezerwowana_do = NULL, aktualizacja = ? "
                + "WHERE id = ? AND status = 'zarezerwowana' AND zarezerwowana_do < ?";
        try (PreparedStatement ps = c.prepareStatement(update)) {
            ps.setString(1, now);
            ps.setInt(2, scooterId);
            ps.setString(3, now);
            if (ps.executeUpdate() != 1) return false;
        }
        String history = "INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, notatka, "
                + "zmieniono) VALUES ('hulajnoga', ?, 'zarezerwowana', 'dostepna', NULL, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(history)) {
            ps.setInt(1, scooterId);
            ps.setString(2, "Wygaśnięcie rezerwacji (do " + reservedUntil + ")");
            ps.setString(3, now);
            ps.executeUpdate();
        }
        return true;
    }

    /** New position of a scooter that is moving with a ride. */
    public void move(Connection c, int scooterId, double lat, double lng, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE hulajnogi SET szerokosc = ?, dlugosc = ?, aktualizacja = ? WHERE id = ?")) {
            ps.setDouble(1, lat);
            ps.setDouble(2, lng);
            ps.setString(3, now);
            ps.setInt(4, scooterId);
            ps.executeUpdate();
        }
    }

    public void setOnline(Connection c, int scooterId, boolean online, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE hulajnogi SET online = ?, aktualizacja = ? WHERE id = ?")) {
            ps.setInt(1, online ? 1 : 0);
            ps.setString(2, now);
            ps.setInt(3, scooterId);
            ps.executeUpdate();
        }
    }
}
