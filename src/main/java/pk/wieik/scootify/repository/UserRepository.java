package pk.wieik.scootify.repository;

import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

public class UserRepository {
    public record AuthUser(int id, String login, int uprawnienia) {}

    /** Full account row without the password hash (safe to hand to the API layer). */
    public record UserAccount(int id, String login, String imieNazwisko, String email, String telefon,
                              int uprawnienia, double saldo, boolean zablokowany, String utworzono) {}

    /** Account plus its stored password hash; only for verifying a login attempt. */
    public record Credentials(UserAccount account, String hash) {}

    private static final String ACCOUNT_COLUMNS =
            "id, login, haslo, imie_nazwisko, email, telefon, uprawnienia, saldo, zablokowany, utworzono";

    public int countUsers() throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("SELECT COUNT(*) FROM uzytkownicy");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public void createUser(String login, String password, int uprawnienia) throws SQLException {
        if (login == null || login.isBlank() || login.length() > 64) {
            throw new IllegalArgumentException("Login musi mieć od 1 do 64 znaków");
        }
        if (password == null || password.length() < 12) {
            throw new IllegalArgumentException("Hasło musi mieć co najmniej 12 znaków");
        }
        if (uprawnienia < 0 || uprawnienia > 2) {
            throw new IllegalArgumentException("Nieznany poziom uprawnień");
        }
        String sql = "INSERT INTO uzytkownicy (login, haslo, uprawnienia) VALUES (?, ?, ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, login.trim());
            ps.setString(2, PasswordUtil.hashPassword(password));
            ps.setInt(3, uprawnienia);
            ps.executeUpdate();
        }
    }

    public Optional<AuthUser> authenticate(String login, String password) throws SQLException {
        if (login == null || login.isBlank() || login.length() > 64 || password == null) {
            return Optional.empty();
        }
        String sql = "SELECT id, login, haslo, uprawnienia, zablokowany FROM uzytkownicy WHERE login = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, login.trim());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                if (!PasswordUtil.verifyPassword(password, rs.getString("haslo"))) return Optional.empty();
                if (rs.getInt("zablokowany") == 1) return Optional.empty();
                return Optional.of(new AuthUser(
                        rs.getInt("id"), rs.getString("login"), rs.getInt("uprawnienia")));
            }
        }
    }

    /** Finds an account by login, else by e-mail (both case-insensitive). */
    public Optional<Credentials> findCredentials(String loginOrEmail) throws SQLException {
        if (loginOrEmail == null || loginOrEmail.isBlank()) return Optional.empty();
        String value = loginOrEmail.trim();
        try (Connection connection = Database.getConnection()) {
            Optional<Credentials> byLogin = queryCredentials(connection, "login = ?", value);
            return byLogin.isPresent() ? byLogin
                    : queryCredentials(connection, "email = ? COLLATE NOCASE", value);
        }
    }

    private static Optional<Credentials> queryCredentials(Connection connection, String where, String value)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "SELECT " + ACCOUNT_COLUMNS + " FROM uzytkownicy WHERE " + where)) {
            ps.setString(1, value);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new Credentials(account(rs), rs.getString("haslo")))
                        : Optional.empty();
            }
        }
    }

    public Optional<UserAccount> findById(int id) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT " + ACCOUNT_COLUMNS + " FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(account(rs)) : Optional.empty();
            }
        }
    }

    /** True if {@code email} is already used as an e-mail or as a (stage-1) login. */
    public boolean emailOrLoginTaken(String email) throws SQLException {
        String sql = "SELECT 1 FROM uzytkownicy WHERE login = ? OR email = ? COLLATE NOCASE LIMIT 1";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, email);
            ps.setString(2, email);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /**
     * Inserts a new klient (login = e-mail, saldo 0) with an already hashed password and returns its id.
     * Throws {@link SQLException} (message contains "UNIQUE") if the login or e-mail is taken.
     */
    public int insertClient(String email, String passwordHash, String imieNazwisko, String telefon,
                            boolean zgodaMarketing, String utworzono) throws SQLException {
        String sql = "INSERT INTO uzytkownicy (login, haslo, uprawnienia, imie_nazwisko, email, telefon, "
                + "zgoda_marketing, utworzono) VALUES (?, ?, 0, ?, ?, ?, ?, ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql, java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, email);
            ps.setString(2, passwordHash);
            ps.setString(3, imieNazwisko);
            ps.setString(4, email);
            ps.setString(5, telefon);
            ps.setInt(6, zgodaMarketing ? 1 : 0);
            ps.setString(7, utworzono);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Brak identyfikatora nowego użytkownika");
                return keys.getInt(1);
            }
        }
    }

    private static UserAccount account(ResultSet rs) throws SQLException {
        return new UserAccount(rs.getInt("id"), rs.getString("login"), rs.getString("imie_nazwisko"),
                rs.getString("email"), rs.getString("telefon"), rs.getInt("uprawnienia"), rs.getDouble("saldo"),
                rs.getInt("zablokowany") == 1, rs.getString("utworzono"));
    }
}
