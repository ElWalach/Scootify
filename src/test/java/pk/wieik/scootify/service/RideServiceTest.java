package pk.wieik.scootify.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.RentalRepository;
import pk.wieik.scootify.repository.RideRepository;
import pk.wieik.scootify.repository.RideSettlementRepository;
import pk.wieik.scootify.repository.ScooterRepository;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.repository.ZoneRepository;
import pk.wieik.scootify.service.RideService.EndRequest;
import pk.wieik.scootify.service.RideService.RideSummary;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Ride end/pause/billing against a temp DB with a controllable clock. Price list: unlock 5.00, 0.50 / min; the
 * parking zone covers lat 52.0–52.4, lng 20.9–21.1. Every test brings its own user and scooter.
 */
class RideServiceTest {
    private static final String PASSWORD = "correct-horse-battery";
    private static final double IN_ZONE_LAT = 52.2;
    private static final double IN_ZONE_LNG = 21.0;
    private static final AtomicInteger SEQ = new AtomicInteger();

    /** Wall clock that only moves when the test says so. */
    private static final class TestClock extends Clock {
        private LocalDateTime time = LocalDateTime.of(2026, 6, 15, 12, 0, 0);

        void advance(Duration d) {
            time = time.plus(d);
        }

        LocalDateTime time() {
            return time;
        }

        @Override
        public ZoneId getZone() {
            return Timestamps.ZONE;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return time.atZone(Timestamps.ZONE).toInstant();
        }
    }

    private static TestDatabase db;
    private final TestClock clock = new TestClock();
    private final RentalService rentals = new RentalService(new RentalRepository(), new RideRepository(),
            new ScooterRepository(), clock);
    private final RideService rides = new RideService(new RideRepository(), new RideSettlementRepository(),
            new RentalRepository(), new ScooterRepository(), new ZoneRepository(), clock, new Random(42));

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'X', 'Y', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', "
                    + "'[[52.0,20.9],[52.0,21.1],[52.4,21.1],[52.4,20.9]]')");
            s.execute("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (2, 'Obszar', 'obszar', "
                    + "'[[51.9,20.8],[51.9,21.2],[52.5,21.2],[52.5,20.8]]')");
            s.execute("INSERT INTO cennik (id, nazwa, typ, cena, oplata_odblokowanie) VALUES (1, 'Minutowy', 'minutowy', 0.5, 5.0)");
            s.execute("INSERT INTO cennik (id, nazwa, typ, cena, minuty, waznosc_dni) VALUES (2, 'Pakiet', 'pakiet', 20, 60, 30)");
            s.execute("INSERT INTO cennik (id, nazwa, typ, cena, minuty, waznosc_dni) VALUES (3, 'Abonament', 'abonament', 99, 30, 30)");
        }
    }

    @AfterAll
    static void stop() throws Exception {
        db.close();
    }

    // ---- fixtures --------------------------------------------------------------------------------------------

    private int user(double saldo) throws Exception {
        String login = "u" + SEQ.incrementAndGet() + "@example.com";
        new UserRepository().createUser(login, PASSWORD, 0);
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE uzytkownicy SET saldo = ? WHERE login = ?")) {
            ps.setDouble(1, saldo);
            ps.setString(2, login);
            ps.executeUpdate();
        }
        return queryInt("SELECT id FROM uzytkownicy WHERE login = '" + login + "'");
    }

    private int scooter(int battery) throws Exception {
        int id = 100 + SEQ.incrementAndGet();
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES (" + id + ", 'RS-" + id + "', 1, 1, " + battery + ", 'dostepna', " + IN_ZONE_LAT + ", "
                    + IN_ZONE_LNG + ")");
        }
        return id;
    }

    private int startRide(int userId, int scooterId) throws Exception {
        return rentals.rent(userId, scooterId).id();
    }

    private void giveCatalogItem(int userId, int cennikId, Integer minutes, String validUntil) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO pakiety_uzytkownika (uzytkownik_id, cennik_id, pozostale_minuty, kupiono, wazny_do) "
                        + "VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, userId);
            ps.setInt(2, cennikId);
            ps.setObject(3, minutes);
            ps.setString(4, Timestamps.format(clock.time().minusDays(1)));
            ps.setString(5, validUntil);
            ps.executeUpdate();
        }
    }

    private static int queryInt(String sql) throws SQLException {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static double queryDouble(String sql) throws SQLException {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getDouble(1);
        }
    }

    private static String queryString(String sql) throws SQLException {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static List<String> transactions(int userId) throws SQLException {
        List<String> rows = new ArrayList<>();
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(
                "SELECT typ, kwota FROM transakcje WHERE uzytkownik_id = " + userId + " ORDER BY id")) {
            while (rs.next()) rows.add(rs.getString(1) + ":" + rs.getDouble(2));
        }
        return rows;
    }

    private RideSummary endInZone(int userId, int rideId) throws Exception {
        return rides.end(userId, rideId, new EndRequest(IN_ZONE_LAT, IN_ZONE_LNG));
    }

    // ---- ending ----------------------------------------------------------------------------------------------

    @Test
    void minutePlanRideInsideAParkingZone() throws Exception {
        int user = user(100);
        int scooter = scooter(80);
        int rideId = startRide(user, scooter);
        clock.advance(Duration.ofSeconds(7 * 60 + 30)); // 8 started minutes

        RideSummary summary = endInZone(user, rideId);

        assertEquals(5.0, summary.rozliczenie().odblokowanie());
        assertEquals(8, summary.rozliczenie().minuty());
        assertEquals(0.5, summary.rozliczenie().stawka());
        assertEquals(0, summary.rozliczenie().zPakietu());
        assertEquals(9.0, summary.rozliczenie().razem());
        assertEquals(91.0, summary.saldoPo());
        assertFalse(summary.pozaStrefa());
        assertEquals("zakonczony", summary.przejazd().status());
        assertEquals(9.0, summary.przejazd().koszt());
        assertEquals(0.0, summary.przejazd().oplataDodatkowa());
        assertEquals(2.0, summary.przejazd().dystansKm());
        assertEquals(450, summary.przejazd().czasSek());
        assertNull(summary.przejazd().kosztBiezacy());
        assertEquals(IN_ZONE_LAT, summary.przejazd().koniec().szerokosc());

        assertEquals(91.0, queryDouble("SELECT saldo FROM uzytkownicy WHERE id = " + user));
        assertEquals(List.of("przejazd:-9.0"), transactions(user));
        assertEquals(rideId, queryInt("SELECT przejazd_id FROM transakcje WHERE uzytkownik_id = " + user));
        assertEquals("dostepna", queryString("SELECT status FROM hulajnogi WHERE id = " + scooter));
        assertEquals(76, queryInt("SELECT bateria FROM hulajnogi WHERE id = " + scooter));
        assertEquals("w_uzyciu", queryString("SELECT z_statusu FROM historia_statusow WHERE encja = 'hulajnoga' "
                + "AND encja_id = " + scooter + " ORDER BY id DESC LIMIT 1"));
        assertEquals(0, queryInt("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = " + scooter));
        assertTrue(rides.active(user).isEmpty());
    }

    @Test
    void endingOutsideEveryParkingZoneAddsTheTwentyZlotyPenalty() throws Exception {
        int user = user(100);
        int scooter = scooter(80);
        int rideId = startRide(user, scooter);
        clock.advance(Duration.ofMinutes(10));

        RideSummary summary = rides.end(user, rideId, new EndRequest(50.0, 19.0));

        assertTrue(summary.pozaStrefa());
        assertEquals(20.0, summary.rozliczenie().oplataDodatkowa());
        assertEquals(30.0, summary.rozliczenie().razem()); // 5 + 10 * 0.5 + 20
        assertEquals(70.0, summary.saldoPo());
        assertEquals(10.0, summary.przejazd().koszt());
        assertEquals(20.0, summary.przejazd().oplataDodatkowa());
        assertEquals(List.of("przejazd:-10.0", "kara:-20.0"), transactions(user));
        assertEquals(50.0, queryDouble("SELECT szerokosc FROM hulajnogi WHERE id = " + scooter));
        assertEquals(1, queryInt("SELECT strefa_id FROM hulajnogi WHERE id = " + scooter)); // zone unchanged
    }

    @Test
    void endingInAnotherParkingZoneMovesTheScooterToIt() throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT OR IGNORE INTO strefy (id, nazwa, typ, wielokat) VALUES (3, 'Wschód', 'parkowanie', "
                    + "'[[52.0,21.2],[52.0,21.4],[52.4,21.4],[52.4,21.2]]')");
        }
        int user = user(100);
        int scooter = scooter(80);
        int rideId = startRide(user, scooter);

        RideSummary summary = rides.end(user, rideId, new EndRequest(52.2, 21.3));

        assertFalse(summary.pozaStrefa());
        assertEquals(3, queryInt("SELECT strefa_id FROM hulajnogi WHERE id = " + scooter));
    }

    @Test
    void lowBatteryScooterNeedsChargingAndGetsOneServiceTask() throws Exception {
        int user = user(100);
        int scooter = scooter(21);
        int rideId = startRide(user, scooter);
        clock.advance(Duration.ofMinutes(10)); // -5 %

        endInZone(user, rideId);

        assertEquals(16, queryInt("SELECT bateria FROM hulajnogi WHERE id = " + scooter));
        assertEquals("do_naladowania", queryString("SELECT status FROM hulajnogi WHERE id = " + scooter));
        assertEquals(1, queryInt("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = " + scooter
                + " AND typ = 'bateria' AND status = 'otwarte'"));
        assertEquals("sredni", queryString("SELECT priorytet FROM zadania_serwisowe WHERE hulajnoga_id = " + scooter));

        // The scooter is charged elsewhere, rented again and ends low again: the open task is reused.
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE hulajnogi SET status = 'dostepna' WHERE id = " + scooter);
        }
        int second = startRide(user, scooter);
        clock.advance(Duration.ofMinutes(4));
        endInZone(user, second);
        assertEquals(1, queryInt("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = " + scooter));
        assertEquals(14, queryInt("SELECT bateria FROM hulajnogi WHERE id = " + scooter));
    }

    @Test
    void packageMinutesAreUsedFirstAndTheRestIsBilledAtTheMinuteRate() throws Exception {
        int user = user(10);
        giveCatalogItem(user, 2, 10, "2026-12-31T00:00:00");
        int scooter = scooter(80);
        int rideId = startRide(user, scooter);
        clock.advance(Duration.ofMinutes(15));

        RideSummary summary = endInZone(user, rideId);

        assertEquals(0.0, summary.rozliczenie().odblokowanie());
        assertEquals(10, summary.rozliczenie().zPakietu());
        assertEquals(2.5, summary.rozliczenie().razem()); // 5 minutes * 0.50
        assertEquals(7.5, summary.saldoPo());
        assertEquals(0, queryInt("SELECT pozostale_minuty FROM pakiety_uzytkownika WHERE uzytkownik_id = " + user));
        assertEquals(queryInt("SELECT id FROM pakiety_uzytkownika WHERE uzytkownik_id = " + user),
                queryInt("SELECT pakiet_id FROM przejazdy WHERE id = " + rideId));
    }

    @Test
    void packageCoveringTheRideIsDecrementedOnlyByTheMinutesUsed() throws Exception {
        int user = user(0);
        giveCatalogItem(user, 2, 60, "2026-12-31T00:00:00");
        int rideId = startRide(user, scooter(80));
        clock.advance(Duration.ofMinutes(12));

        RideSummary summary = endInZone(user, rideId);

        assertEquals(0.0, summary.rozliczenie().razem());
        assertEquals(0.0, summary.saldoPo());
        assertEquals(48, queryInt("SELECT pozostale_minuty FROM pakiety_uzytkownika WHERE uzytkownik_id = " + user));
        assertEquals(List.of("przejazd:0.0"), transactions(user));
    }

    @Test
    void expiredPackageIsIgnored() throws Exception {
        int user = user(100);
        giveCatalogItem(user, 2, 60, "2026-06-01T00:00:00");
        int rideId = startRide(user, scooter(80));
        clock.advance(Duration.ofMinutes(2));

        RideSummary summary = endInZone(user, rideId);

        assertEquals(6.0, summary.rozliczenie().razem());
        assertEquals(60, queryInt("SELECT pozostale_minuty FROM pakiety_uzytkownika WHERE uzytkownik_id = " + user));
    }

    @Test
    void subscriptionHasThirtyFreeMinutesPerDayThenTenPercentOff() throws Exception {
        int user = user(100);
        giveCatalogItem(user, 3, 30, "2026-12-31T00:00:00");
        int first = startRide(user, scooter(90));
        clock.advance(Duration.ofMinutes(20));

        RideSummary one = endInZone(user, first);
        assertEquals(0.0, one.rozliczenie().razem());
        assertEquals(20, one.rozliczenie().zPakietu());

        // 10 free minutes are left today: 25 minutes -> 15 paid = 7.50 - 0.75
        int second = startRide(user, scooter(90));
        clock.advance(Duration.ofMinutes(25));
        RideSummary two = endInZone(user, second);
        assertEquals(10, two.rozliczenie().zPakietu());
        assertEquals(0.75, two.rozliczenie().rabat());
        assertEquals(6.75, two.rozliczenie().razem());
        assertEquals(93.25, two.saldoPo());

        // The allowance is per day: tomorrow it is back.
        clock.advance(Duration.ofDays(1));
        int third = startRide(user, scooter(90));
        clock.advance(Duration.ofMinutes(30));
        assertEquals(0.0, endInZone(user, third).rozliczenie().razem());
    }

    @Test
    void ridesFinishedBeforeBuyingTheSubscriptionDoNotUseUpTheAllowance() throws Exception {
        int user = user(100);
        int before = startRide(user, scooter(90));
        clock.advance(Duration.ofMinutes(40));
        endInZone(user, before);
        clock.advance(Duration.ofMinutes(5));
        giveCatalogItem(user, 3, 30, "2026-12-31T00:00:00");
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE pakiety_uzytkownika SET kupiono = ? WHERE uzytkownik_id = ?")) {
            ps.setString(1, Timestamps.format(clock.time()));
            ps.setInt(2, user);
            ps.executeUpdate();
        }
        clock.advance(Duration.ofMinutes(1));

        int after = startRide(user, scooter(90));
        clock.advance(Duration.ofMinutes(30));
        assertEquals(0.0, endInZone(user, after).rozliczenie().razem());
    }

    @Test
    void rideThatPushesTheBalanceBelowMinusFiftyEndsAsUnpaidButIsStillSettled() throws Exception {
        int user = user(100);
        int scooter = scooter(80);
        int rideId = startRide(user, scooter);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE uzytkownicy SET saldo = -40 WHERE id = " + user);
        }
        clock.advance(Duration.ofMinutes(30)); // 5 + 15 = 20 -> -60

        RideSummary summary = endInZone(user, rideId);

        assertEquals("nieoplacony", summary.przejazd().status());
        assertEquals(-60.0, summary.saldoPo());
        assertEquals(-60.0, queryDouble("SELECT saldo FROM uzytkownicy WHERE id = " + user));
        assertEquals(List.of("przejazd:-20.0"), transactions(user));
        assertEquals("dostepna", queryString("SELECT status FROM hulajnogi WHERE id = " + scooter));
    }

    @Test
    void balanceExactlyAtTheDebtLimitIsStillPaid() throws Exception {
        int user = user(100);
        int rideId = startRide(user, scooter(80));
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE uzytkownicy SET saldo = -30 WHERE id = " + user);
        }
        clock.advance(Duration.ofMinutes(30)); // -30 - 20 = -50

        assertEquals("zakonczony", endInZone(user, rideId).przejazd().status());
    }

    @Test
    void withoutCoordinatesTheEndPointIsSimulatedNearTheStartInsideTheOperatingArea() throws Exception {
        int user = user(100);
        int rideId = startRide(user, scooter(80));
        clock.advance(Duration.ofMinutes(8)); // up to 2 km

        RideSummary summary = rides.end(user, rideId, null);

        var end = summary.przejazd().koniec();
        assertNotNull(end);
        assertTrue(Geo.haversineMeters(IN_ZONE_LAT, IN_ZONE_LNG, end.szerokosc(), end.dlugosc()) <= 2001);
        assertTrue(end.szerokosc() > 51.9 && end.szerokosc() < 52.5 && end.dlugosc() > 20.8 && end.dlugosc() < 21.2);
        assertEquals(2.0, summary.przejazd().dystansKm());
        assertEquals(end.szerokosc(), queryDouble("SELECT szerokosc FROM hulajnogi WHERE id = " + summary.przejazd().hulajnoga().id()));
    }

    @Test
    void invalidEndCoordinatesAreRejectedWithoutChangingAnything() throws Exception {
        int user = user(100);
        int rideId = startRide(user, scooter(80));
        for (EndRequest bad : List.of(new EndRequest(52.0, null), new EndRequest(null, 21.0),
                new EndRequest(91.0, 21.0), new EndRequest(52.0, -181.0))) {
            ApiException e = assertThrows(ApiException.class, () -> rides.end(user, rideId, bad));
            assertEquals(400, e.status());
        }
        assertEquals("aktywny", queryString("SELECT status FROM przejazdy WHERE id = " + rideId));
    }

    @Test
    void onlyTheOwnerMayEndAndAFinishedRideCannotBeEndedAgain() throws Exception {
        int user = user(100);
        int other = user(100);
        int rideId = startRide(user, scooter(80));

        assertEquals(403, assertThrows(ApiException.class, () -> endInZone(other, rideId)).status());
        assertEquals(404, assertThrows(ApiException.class, () -> endInZone(user, 999_999)).status());

        endInZone(user, rideId);
        double saldo = queryDouble("SELECT saldo FROM uzytkownicy WHERE id = " + user);
        assertEquals(409, assertThrows(ApiException.class, () -> endInZone(user, rideId)).status());
        assertEquals(409, assertThrows(ApiException.class, () -> rides.pause(user, rideId)).status());
        assertEquals(saldo, queryDouble("SELECT saldo FROM uzytkownicy WHERE id = " + user));
        assertEquals(1, queryInt("SELECT COUNT(*) FROM transakcje WHERE uzytkownik_id = " + user));
    }

    // ---- active / pause / resume -------------------------------------------------------------------------------

    @Test
    void activeRideShowsLiveTimeCostDistanceAndBattery() throws Exception {
        int user = user(100);
        assertTrue(rides.active(user).isEmpty());
        int scooter = scooter(80);
        int rideId = startRide(user, scooter);
        clock.advance(Duration.ofSeconds(125)); // 3 started minutes

        Ride live = rides.active(user).orElseThrow();

        assertEquals(rideId, live.id());
        assertEquals("aktywny", live.status());
        assertEquals(125, live.czasSek());
        assertEquals(6.5, live.kosztBiezacy()); // 5 + 3 * 0.5
        assertEquals(0.75, live.dystansKm());
        assertEquals(78, live.hulajnoga().bateria());
        assertEquals(80, queryInt("SELECT bateria FROM hulajnogi WHERE id = " + scooter)); // only simulated until the end
        assertEquals(0.0, live.koszt());
    }

    @Test
    void liveCostRespectsThePackage() throws Exception {
        int user = user(100);
        giveCatalogItem(user, 2, 10, "2026-12-31T00:00:00");
        startRide(user, scooter(80));
        clock.advance(Duration.ofMinutes(14));

        assertEquals(2.0, rides.active(user).orElseThrow().kosztBiezacy()); // 4 paid minutes
    }

    @Test
    void pausedRideKeepsBillingAndCanBeResumed() throws Exception {
        int user = user(100);
        int rideId = startRide(user, scooter(80));
        clock.advance(Duration.ofMinutes(2));

        Ride paused = rides.pause(user, rideId);
        assertEquals("wstrzymany", paused.status());
        assertEquals("wstrzymany", rides.active(user).orElseThrow().status());
        assertEquals(409, assertThrows(ApiException.class, () -> rides.pause(user, rideId)).status());

        clock.advance(Duration.ofMinutes(8));
        assertEquals(10.0, rides.active(user).orElseThrow().kosztBiezacy()); // 10 minutes still billed

        Ride resumed = rides.resume(user, rideId);
        assertEquals("aktywny", resumed.status());
        assertEquals(409, assertThrows(ApiException.class, () -> rides.resume(user, rideId)).status());

        RideSummary summary = endInZone(user, rideId); // a paused ride can also be ended directly
        assertEquals(10, summary.rozliczenie().minuty());
    }

    @Test
    void pausedRideCanBeEnded() throws Exception {
        int user = user(100);
        int rideId = startRide(user, scooter(80));
        clock.advance(Duration.ofMinutes(3));
        rides.pause(user, rideId);
        assertEquals("zakonczony", endInZone(user, rideId).przejazd().status());
    }

    @Test
    void pauseAndResumeAreForTheOwnerOnly() throws Exception {
        int user = user(100);
        int other = user(100);
        int rideId = startRide(user, scooter(80));
        assertEquals(403, assertThrows(ApiException.class, () -> rides.pause(other, rideId)).status());
        assertEquals(403, assertThrows(ApiException.class, () -> rides.resume(other, rideId)).status());
        assertEquals(404, assertThrows(ApiException.class, () -> rides.pause(user, 999_999)).status());
        assertEquals("aktywny", queryString("SELECT status FROM przejazdy WHERE id = " + rideId));
    }
}
