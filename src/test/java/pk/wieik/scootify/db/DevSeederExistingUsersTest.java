package pk.wieik.scootify.db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Accounts that already exist (e.g. the ADMIN_LOGIN bootstrap) must never break or be changed by the seeder. */
class DevSeederExistingUsersTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 12, 0, 0);
    private TestDatabase db;

    @BeforeEach
    void setUp() throws Exception {
        db = TestDatabase.create();
    }

    @AfterEach
    void tearDown() throws Exception {
        db.close();
    }

    private static String scalar(String sql, String arg) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            if (arg != null) ps.setString(1, arg);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static void seed() throws SQLException {
        try (Connection c = Database.getConnection()) {
            assertTrue(DevSeeder.seed(c, NOW));
        }
    }

    @Test
    void existingAdminKeepsItsPassword() throws Exception {
        new UserRepository().createUser("admin", "bootstrap-pass-1", 2);
        String hash = scalar("SELECT haslo FROM uzytkownicy WHERE login = ?", "admin");

        seed();

        assertEquals("50", scalar("SELECT COUNT(*) FROM hulajnogi", null));
        assertEquals(hash, scalar("SELECT haslo FROM uzytkownicy WHERE login = ?", "admin"));
        assertEquals("1", scalar("SELECT COUNT(*) FROM uzytkownicy WHERE login = ?", "admin"));
        assertEquals("5", scalar("SELECT COUNT(*) FROM uzytkownicy", null));
        assertTrue(new UserRepository().authenticate("admin", "bootstrap-pass-1").isPresent());
    }

    @Test
    void emailOrRoleClashSkipsOnlyThatAccount() throws Exception {
        UserRepository users = new UserRepository();
        users.createUser("someone", "password-12345", 0);
        users.createUser("serwis", "password-12345", 0); // same login, different role
        try (Connection c = Database.getConnection(); PreparedStatement ps =
                c.prepareStatement("UPDATE uzytkownicy SET email = 'admin@scootify.pl' WHERE login = 'someone'")) {
            ps.executeUpdate();
        }

        seed();

        assertEquals("50", scalar("SELECT COUNT(*) FROM hulajnogi", null));
        assertEquals("40", scalar("SELECT COUNT(*) FROM przejazdy", null));
        assertEquals("0", scalar("SELECT COUNT(*) FROM uzytkownicy WHERE login = ?", "admin"));
        assertEquals("0", scalar("SELECT uprawnienia FROM uzytkownicy WHERE login = ?", "serwis"));
        assertEquals("0", scalar("SELECT COUNT(*) FROM zgloszenia WHERE przypisany_id IS NOT NULL", null));
    }

    @Test
    void noClientsMeansNoRides() throws Exception {
        UserRepository users = new UserRepository();
        users.createUser("JanKowalski", "password-12345", 1); // wrong role -> skipped
        users.createUser("AnnaNowak", "password-12345", 2);

        seed();

        assertEquals("50", scalar("SELECT COUNT(*) FROM hulajnogi", null));
        assertEquals("0", scalar("SELECT COUNT(*) FROM przejazdy", null));
    }
}
