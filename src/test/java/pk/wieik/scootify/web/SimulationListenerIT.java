package pk.wieik.scootify.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.service.SimulationScheduler;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AppListener starts the fleet simulation with the context and stops its thread when the context is destroyed. */
class SimulationListenerIT {
    private static TestDatabase db;

    @BeforeAll
    static void setUp() throws Exception {
        System.setProperty(SimulationScheduler.ENABLED_PROPERTY, "true");
        System.setProperty(SimulationScheduler.INTERVAL_PROPERTY, "1");
        db = TestDatabase.create();
        new UserRepository().createUser("sim-listener", "correct-horse-battery", 0);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc, "
                    + "zarezerwowana_przez, zarezerwowana_do) VALUES (1, 'SC-0001', 1, 1, 90, 'zarezerwowana', 52.2, 21.0, "
                    + "(SELECT id FROM uzytkownicy WHERE login = 'sim-listener'), '2020-01-01T00:00:00')");
        }
    }

    @AfterAll
    static void tearDown() throws Exception {
        db.close();
        System.clearProperty(SimulationScheduler.ENABLED_PROPERTY);
        System.clearProperty(SimulationScheduler.INTERVAL_PROPERTY);
    }

    @Test
    void theSimulationRunsWithTheAppAndStopsWhenItIsDestroyed() throws Exception {
        try (TestServer server = TestServer.start()) {
            awaitTrue(() -> "dostepna".equals(status()), Duration.ofSeconds(15));
            assertTrue(simulationThreads() > 0, "the simulation thread should run while the app is up");
        }

        awaitTrue(() -> simulationThreads() == 0, Duration.ofSeconds(15));
        assertEquals(0, simulationThreads());
    }

    private static String status() throws Exception {
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement("SELECT status FROM hulajnogi WHERE id = 1");
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getString(1) : null;
        }
    }

    private static int simulationThreads() {
        return (int) Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.isAlive() && t.getName().equals("scootify-simulation")).count();
    }

    private interface Check {
        boolean holds() throws Exception;
    }

    private static void awaitTrue(Check condition, Duration timeout) throws Exception {
        long deadline = System.nanoTime() + timeout.toNanos();
        while (!condition.holds()) {
            if (System.nanoTime() > deadline) throw new AssertionError("condition not met within " + timeout);
            Thread.sleep(50);
        }
    }
}
