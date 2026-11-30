package pk.wieik.scootify.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.service.AdminUserService.UpdateRequest;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The last-active-administrator rule against a database, with a stale actor: an administrator whose request was
 * already in flight after another administrator demoted them. The rule must hold on the database state, not on the
 * actor's cached role.
 */
class AdminUserServiceTest {
    private static TestDatabase db;
    private static final AdminUserService service = new AdminUserService();

    // A fresh database per method: the rules count the administrators that exist in the database.
    @BeforeEach
    void start() throws Exception {
        db = TestDatabase.create();
    }

    @AfterEach
    void stop() throws Exception {
        db.close();
    }

    @Test
    void lastActiveAdministratorCannotBeDemotedBlockedOrDeletedByAStaleActor() throws Exception {
        int a = admin("last-a");
        int b = admin("last-b");
        CurrentUser actorA = new CurrentUser(a, "last-a", CurrentUser.ADMINISTRATOR);
        CurrentUser staleB = new CurrentUser(b, "last-b", CurrentUser.ADMINISTRATOR);

        // A demotes B: two active administrators existed, so this is allowed
        assertEquals(CurrentUser.KLIENT, service.update(actorA, b, new UpdateRequest(null, CurrentUser.KLIENT)).rola());

        // B's request (stale role) would now leave A as the only active administrator
        assertConflict(() -> service.update(staleB, a, new UpdateRequest(null, CurrentUser.KLIENT)));
        assertConflict(() -> service.update(staleB, a, new UpdateRequest(true, null)));
        assertConflict(() -> service.delete(staleB, a));

        assertEquals(2, roleOf(a));
        assertEquals(0, blockedOf(a));
    }

    @Test
    void lastAdministratorCannotBeDeletedAfterAnotherAdministratorIsBlocked() throws Exception {
        int a = admin("solo-a");
        int b = admin("solo-b");
        CurrentUser actorA = new CurrentUser(a, "solo-a", CurrentUser.ADMINISTRATOR);
        CurrentUser staleB = new CurrentUser(b, "solo-b", CurrentUser.ADMINISTRATOR);

        // blocking B (not the last one) is allowed; B then no longer counts as an active administrator
        service.update(actorA, b, new UpdateRequest(true, null));
        assertConflict(() -> service.delete(staleB, a));
        assertEquals(2, roleOf(a));
    }

    private static void assertConflict(Executable call) {
        ApiException e = assertThrows(ApiException.class, call);
        assertEquals(409, e.status());
        assertEquals("KONFLIKT", e.kod());
    }

    private static int admin(String login) throws Exception {
        return (int) insert("INSERT INTO uzytkownicy (login, haslo, uprawnienia, email) VALUES (?, 'hash', 2, ?)",
                login, login + "@example.com");
    }

    private static int roleOf(int id) throws Exception {
        return (int) query("SELECT uprawnienia FROM uzytkownicy WHERE id = ?", id);
    }

    private static int blockedOf(int id) throws Exception {
        return (int) query("SELECT zablokowany FROM uzytkownicy WHERE id = ?", id);
    }

    private static long insert(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            ps.executeUpdate();
            try (ResultSet rs = c.createStatement().executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long query(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }
}
