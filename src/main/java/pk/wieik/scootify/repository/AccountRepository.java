package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/** Self-service account writes: profile fields and password hash. */
public class AccountRepository {
    /** Profile columns that the user edits; {@code powiadomienia} is not part of {@code UserAccount}. */
    public record Profile(String imieNazwisko, String email, String telefon, boolean powiadomienia) {}

    public Optional<Profile> findProfile(int userId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT imie_nazwisko, email, telefon, powiadomienia FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new Profile(rs.getString(1), rs.getString(2), rs.getString(3),
                        rs.getInt(4) == 1)) : Optional.empty();
            }
        }
    }

    /** True if another account already uses {@code email} as e-mail or login (case-insensitive). */
    public boolean emailTakenByOther(int userId, String email) throws SQLException {
        String sql = "SELECT 1 FROM uzytkownicy WHERE id <> ? AND (login = ? OR email = ? COLLATE NOCASE) LIMIT 1";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, email);
            ps.setString(3, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Overwrites the four profile columns. Throws {@link SQLException} containing "UNIQUE" on a duplicate e-mail. */
    public void updateProfile(int userId, Profile profile) throws SQLException {
        String sql = "UPDATE uzytkownicy SET imie_nazwisko = ?, email = ?, telefon = ?, powiadomienia = ? WHERE id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, profile.imieNazwisko());
            ps.setString(2, profile.email());
            ps.setString(3, profile.telefon());
            ps.setInt(4, profile.powiadomienia() ? 1 : 0);
            ps.setInt(5, userId);
            ps.executeUpdate();
        }
    }

    public Optional<String> findPasswordHash(int userId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("SELECT haslo FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getString(1)) : Optional.empty();
            }
        }
    }

    public void updatePasswordHash(int userId, String hash) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("UPDATE uzytkownicy SET haslo = ? WHERE id = ?")) {
            ps.setString(1, hash);
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }
}
