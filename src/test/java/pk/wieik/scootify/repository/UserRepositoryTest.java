package pk.wieik.scootify.repository;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class UserRepositoryTest {
    private static TestDatabase db;
    private final UserRepository repo = new UserRepository();

    @BeforeAll
    static void setUp() throws Exception {
        db = TestDatabase.create();
    }

    @AfterAll
    static void tearDown() throws Exception {
        db.close();
    }

    @Test
    void createAndAuthenticate() throws Exception {
        repo.createUser("anna", "password-12345", 1);
        var user = repo.authenticate("anna", "password-12345").orElseThrow();
        assertEquals("anna", user.login());
        assertEquals(1, user.uprawnienia());
        assertTrue(repo.authenticate("anna", "wrong-password-1").isEmpty());
        assertTrue(repo.authenticate("nobody", "password-12345").isEmpty());
        assertTrue(repo.countUsers() >= 1);
    }

    @Test
    void duplicateLoginViolatesUnique() throws Exception {
        repo.createUser("dup", "password-12345", 0);
        SQLException ex = assertThrows(SQLException.class, () -> repo.createUser("DUP", "password-12345", 0));
        assertTrue(ex.getMessage().contains("UNIQUE"), ex.getMessage());
    }

    @Test
    void blockedUserCannotAuthenticate() throws Exception {
        repo.createUser("blocked", "password-12345", 0);
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = ?")) {
            ps.setString(1, "blocked");
            assertEquals(1, ps.executeUpdate());
        }
        assertTrue(repo.authenticate("blocked", "password-12345").isEmpty());
    }

    @Test
    void validationErrors() {
        assertThrows(IllegalArgumentException.class, () -> repo.createUser(" ", "password-12345", 0));
        assertThrows(IllegalArgumentException.class, () -> repo.createUser("x".repeat(65), "password-12345", 0));
        assertThrows(IllegalArgumentException.class, () -> repo.createUser("short", "short", 0));
        assertThrows(IllegalArgumentException.class, () -> repo.createUser("badrole", "password-12345", 3));
    }
}
