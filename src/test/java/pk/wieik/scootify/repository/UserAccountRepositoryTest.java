package pk.wieik.scootify.repository;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;

class UserAccountRepositoryTest {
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
    void insertClientThenFindByLoginEmailAndId() throws Exception {
        int id = repo.insertClient("ola@example.com", "hash", "Ola Nowak", "123456789", true, "2026-01-02T03:04:05");

        var byEmail = repo.findCredentials("OLA@Example.com").orElseThrow();
        assertEquals(id, byEmail.account().id());
        assertEquals("hash", byEmail.hash());
        assertEquals(id, repo.findCredentials("ola@example.COM ").orElseThrow().account().id());

        var account = repo.findById(id).orElseThrow();
        assertEquals("ola@example.com", account.login());
        assertEquals("Ola Nowak", account.imieNazwisko());
        assertEquals(0, account.uprawnienia());
        assertEquals(0.0, account.saldo());
        assertFalse(account.zablokowany());
        assertEquals("2026-01-02T03:04:05", account.utworzono());
    }

    @Test
    void legacyUserFoundByLoginCaseInsensitively() throws Exception {
        repo.createUser("Legacy", "password-12345", 1);
        var found = repo.findCredentials("lEGACY").orElseThrow();
        assertEquals("Legacy", found.account().login());
        assertNull(found.account().email());
        assertTrue(repo.findCredentials("nobody").isEmpty());
        assertTrue(repo.findCredentials("  ").isEmpty());
    }

    @Test
    void emailOrLoginTakenAndUniqueness() throws Exception {
        repo.insertClient("dup@example.com", "h", "Dup Dup", "123456789", false, "2026-01-01T00:00:00");
        assertTrue(repo.emailOrLoginTaken("DUP@example.com"));
        assertFalse(repo.emailOrLoginTaken("free@example.com"));
        SQLException e = assertThrows(SQLException.class,
                () -> repo.insertClient("Dup@Example.com", "h", "Dup Dup", "123456789", false, "2026-01-01T00:00:00"));
        assertTrue(e.getMessage().contains("UNIQUE"), e.getMessage());
    }
}
