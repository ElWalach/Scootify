package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class StatsRepository {
    public record FleetCounts(int pojazdy, int dostepne) {}

    /** Total scooters and those currently available ({@code status = 'dostepna'}). */
    public FleetCounts fleetCounts() throws SQLException {
        String sql = "SELECT COUNT(*), COALESCE(SUM(status = 'dostepna'), 0) FROM hulajnogi";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            rs.next();
            return new FleetCounts(rs.getInt(1), rs.getInt(2));
        }
    }
}
