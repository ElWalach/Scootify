package pk.wieik.scootify.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Simulated diagnostics with an injected random source, and their storage. */
class OnSiteServiceTest {
    private static TestDatabase db;
    private static CurrentUser serwisant;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        new UserRepository().createUser("kasia", "correct-horse-battery", 1);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'X', 'Y', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES (1, 'SC-1', 1, 1, 80, 'dostepna', 52.0, 21.0)");
            try (ResultSet rs = s.executeQuery("SELECT id FROM uzytkownicy WHERE login = 'kasia'")) {
                rs.next();
                serwisant = new CurrentUser(rs.getInt(1), "kasia", CurrentUser.SERWISANT);
            }
        }
    }

    @AfterAll
    static void stop() throws Exception {
        db.close();
    }

    @Test
    void seededSimulationPassesAboutEightyFivePercentOfRuns() throws Exception {
        OnSiteService service = new OnSiteService(new Random(42));
        int passed = 0;
        for (int i = 0; i < 300; i++) {
            if ("ok".equals(service.runTest(serwisant, 1, "sygnal").wynik())) passed++;
        }
        assertTrue(passed >= 230 && passed <= 280, "expected about 85 % of 300 runs, got " + passed);
        assertEquals(300, count("SELECT COUNT(*) FROM diagnostyka WHERE hulajnoga_id = 1 AND test = 'sygnal'"));
    }

    @Test
    void brakeTestFailsWhileAnOpenBrakeReportExists() throws Exception {
        int report = insertBrakeReport("nowe");
        OnSiteService service = new OnSiteService(new Random(7));
        for (int i = 0; i < 20; i++) {
            var result = service.runTest(serwisant, 1, "hamulec");
            assertEquals("blad", result.wynik());
            assertTrue(result.komunikat().contains("hamulca"));
        }

        exec("UPDATE zgloszenia SET status = 'rozwiazane' WHERE id = " + report);
        boolean someOk = false;
        for (int i = 0; i < 50 && !someOk; i++) {
            someOk = "ok".equals(service.runTest(serwisant, 1, "hamulec").wynik());
        }
        assertTrue(someOk, "once the report is resolved the brake test is random again");
    }

    @Test
    void rejectsUnknownTestNames() {
        OnSiteService service = new OnSiteService(new Random(1));
        ApiException e = assertThrows(ApiException.class, () -> service.runTest(serwisant, 1, "silnik"));
        assertTrue(e.pola().containsKey("test"));
        assertThrows(ApiException.class, () -> service.runTest(serwisant, 1, null));
    }

    private static int insertBrakeReport(String status) throws Exception {
        try (Connection c = Database.getConnection();
             var ps = c.prepareStatement("INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, priorytet, "
                     + "status, utworzono) VALUES (1, ?, 'hamulec', 'pilne', ?, '2026-05-01T08:00:00')",
                     Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, serwisant.id());
            ps.setString(2, status);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    private static void exec(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate(sql);
        }
    }

    private static int count(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }
}
