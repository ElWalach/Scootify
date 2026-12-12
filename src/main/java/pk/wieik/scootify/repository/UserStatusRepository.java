package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Cheap per-request account checks used by the API security filter. */
public class UserStatusRepository {
    /** Current blocked flag and role level ({@code uprawnienia}) of an existing account. */
    public record State(boolean zablokowany, int uprawnienia, String login) {}

    /** Empty if the user no longer exists; otherwise the current blocked flag, role and login. */
    public Optional<State> state(int userId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT zablokowany, uprawnienia, login FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? Optional.of(new State(rs.getInt(1) == 1, rs.getInt(2), rs.getString(3)))
                        : Optional.empty();
            }
        }
    }
}
