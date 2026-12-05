package pk.wieik.scootify.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link SimulationScheduler} ticks against a temp database, and its configuration rules. */
class SimulationSchedulerTest {
    /** 12:00 in Warsaw (CEST) – fixed, so reservations expire deterministically. */
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-01T10:00:00Z"), Timestamps.ZONE);
    private static final double START_LAT = 52.23;
    private static final double START_LNG = 21.01;

    private static TestDatabase db;
    private static int userId;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        new UserRepository().createUser("sim-klient", "correct-horse-battery", 0);
        userId = Integer.parseInt(text("SELECT id FROM uzytkownicy WHERE login = 'sim-klient'"));
        update("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        update("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
    }

    @AfterAll
    static void stop() throws Exception {
        db.close();
    }

    @BeforeEach
    void clean() throws Exception {
        update("DELETE FROM przejazdy");
        update("DELETE FROM historia_statusow");
        update("DELETE FROM hulajnogi");
    }

    private static SimulationScheduler scheduler(long seed) {
        return new SimulationScheduler(Duration.ofSeconds(15), CLOCK, new Random(seed));
    }

    // ---- ticks -------------------------------------------------------------------------------------------------

    @Test
    void anExpiredReservationIsReleasedWithAHistoryRowWithoutAUser() throws Exception {
        scooter(1, "zarezerwowana", 90, "2026-06-01T11:50:00", 52.20, START_LNG);
        scooter(2, "zarezerwowana", 90, "2026-06-01T12:30:00", 52.20, START_LNG);

        scheduler(5).runTick();

        assertEquals("dostepna", text("SELECT status FROM hulajnogi WHERE id = 1"));
        assertNull(text("SELECT zarezerwowana_przez FROM hulajnogi WHERE id = 1"));
        assertNull(text("SELECT zarezerwowana_do FROM hulajnogi WHERE id = 1"));
        assertEquals("zarezerwowana", text("SELECT status FROM hulajnogi WHERE id = 2"));
        assertEquals(String.valueOf(userId), text("SELECT zarezerwowana_przez FROM hulajnogi WHERE id = 2"));

        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 1 "
                + "AND z_statusu = 'zarezerwowana' AND na_status = 'dostepna' AND zmienil_id IS NULL "
                + "AND notatka = 'Wygaśnięcie rezerwacji (do 2026-06-01T11:50:00)'"));
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja_id = 2"));
    }

    @Test
    void aTickAfterTheReservationWasReleasedChangesNothingMore() throws Exception {
        scooter(1, "zarezerwowana", 90, "2026-06-01T11:50:00", 52.20, START_LNG);
        SimulationScheduler scheduler = scheduler(5);

        scheduler.runTick();
        scheduler.runTick();

        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja_id = 1"));
    }

    @Test
    void aRidingScooterMovesButItsBatteryAndStatusStayAsTheyWereBeforeTheRideEnds() throws Exception {
        scooter(3, "w_uzyciu", 64, null, START_LAT, START_LNG);
        update("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status, start_szer, start_dl) "
                + "VALUES (?, 3, '2026-06-01T11:30:00', 'aktywny', ?, ?)", userId, START_LAT, START_LNG);
        SimulationScheduler scheduler = scheduler(8);

        for (int tick = 0; tick < 10; tick++) scheduler.runTick();

        assertEquals(64, Integer.parseInt(text("SELECT bateria FROM hulajnogi WHERE id = 3")));
        assertEquals("w_uzyciu", text("SELECT status FROM hulajnogi WHERE id = 3"));
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja_id = 3"));

        double lat = Double.parseDouble(text("SELECT szerokosc FROM hulajnogi WHERE id = 3"));
        double lng = Double.parseDouble(text("SELECT dlugosc FROM hulajnogi WHERE id = 3"));
        double metres = Geo.haversineMeters(START_LAT, START_LNG, lat, lng);
        assertTrue(metres > 0 && metres <= 10 * SimulationTick.STEP_METERS + 0.5, "moved " + metres + " m");
    }

    @Test
    void anIdleScooterKeepsItsPosition() throws Exception {
        scooter(4, "dostepna", 80, null, 52.20, START_LNG);
        SimulationScheduler scheduler = scheduler(2);

        for (int tick = 0; tick < 20; tick++) scheduler.runTick();

        assertEquals(52.20, Double.parseDouble(text("SELECT szerokosc FROM hulajnogi WHERE id = 4")), 1e-9);
        assertEquals(START_LNG, Double.parseDouble(text("SELECT dlugosc FROM hulajnogi WHERE id = 4")), 1e-9);
    }

    // ---- lifecycle ---------------------------------------------------------------------------------------------

    @Test
    void theBackgroundThreadRunsTicksAndStopsWhenStopped() throws Exception {
        scooter(5, "zarezerwowana", 90, "2026-06-01T11:00:00", 52.20, START_LNG);
        SimulationScheduler scheduler = new SimulationScheduler(Duration.ofMillis(20), CLOCK, new Random(4));

        scheduler.start();
        assertTrue(scheduler.isRunning());
        awaitTrue(() -> "dostepna".equals(text("SELECT status FROM hulajnogi WHERE id = 5")));

        scheduler.stop();
        assertFalse(scheduler.isRunning());
        awaitTrue(() -> simulationThreads() == 0);
    }

    @Test
    void startAndStopCanBeRepeatedAndStopWithoutStartDoesNothing() throws Exception {
        SimulationScheduler scheduler = new SimulationScheduler(Duration.ofSeconds(15), CLOCK, new Random(4));
        scheduler.stop();
        scheduler.start();
        scheduler.start();
        assertTrue(scheduler.isRunning());
        scheduler.stop();
        scheduler.stop();
        assertFalse(scheduler.isRunning());
    }

    // ---- configuration -----------------------------------------------------------------------------------------

    @Test
    void theFlagIsReadLikeTheSeedFlagPropertyFirstThenEnv() {
        assertTrue(SimulationScheduler.isEnabled("true", null));
        assertTrue(SimulationScheduler.isEnabled(null, "TRUE"));
        assertFalse(SimulationScheduler.isEnabled("false", "true"));
        assertFalse(SimulationScheduler.isEnabled(null, null));
        assertFalse(SimulationScheduler.isEnabled(" ", "no"));
    }

    @Test
    void theIntervalDefaultsToFifteenSecondsAndMustBeAPositiveNumber() {
        assertEquals(Duration.ofSeconds(15), SimulationScheduler.interval(null));
        assertEquals(Duration.ofSeconds(3), SimulationScheduler.interval(" 3 "));
        assertThrows(IllegalArgumentException.class, () -> SimulationScheduler.interval("0"));
        assertThrows(IllegalArgumentException.class, () -> SimulationScheduler.interval("-5"));
        assertThrows(IllegalArgumentException.class, () -> SimulationScheduler.interval("szybko"));
    }

    // ---- helpers -----------------------------------------------------------------------------------------------

    /** Inserts a scooter; {@code until == null} means no reservation. */
    private static void scooter(int id, String status, int battery, String until, double lat, double lng)
            throws SQLException {
        update("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc, "
                + "zarezerwowana_przez, zarezerwowana_do) VALUES (?, ?, 1, 1, ?, ?, ?, ?, ?, ?)",
                id, "SC-" + id, battery, status, lat, lng, until == null ? null : userId, until);
    }

    private static int simulationThreads() {
        return (int) Thread.getAllStackTraces().keySet().stream()
                .filter(t -> t.isAlive() && t.getName().equals("scootify-simulation")).count();
    }

    private interface Check {
        boolean holds() throws Exception;
    }

    private static void awaitTrue(Check condition) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        while (!condition.holds()) {
            if (System.nanoTime() > deadline) throw new AssertionError("condition not met in time");
            Thread.sleep(10);
        }
    }

    private static void update(String sql, Object... params) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            ps.executeUpdate();
        }
    }

    private static String text(String sql, Object... params) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static long count(String sql, Object... params) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
    }
}
