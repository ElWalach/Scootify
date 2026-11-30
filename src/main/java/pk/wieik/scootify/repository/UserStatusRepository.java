package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Cheap per-request account checks used by the API security filter. */
public class UserStatusRepository {
    /** Empty if the user no longer exists; otherwise whether the account is blocked ({@code zablokowany}). */
    public Optional<Boolean> isBlocked(int userId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("SELECT zablokowany FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getInt(1) == 1) : Optional.empty();
            }
        }
    }
}
