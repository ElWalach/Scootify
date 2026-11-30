package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** POST/DELETE /api/scooters/{id}/reserve and POST /api/scooters/{id}/rent. Each test uses its own users/scooters. */
class RentalIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String PAST = "2020-01-01T00:00:00";
    private static final String FUTURE = "2099-01-01T00:00:00";

    private static TestDatabase db;
    private static TestServer server;
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final AtomicInteger SCOOTER_SEQ = new AtomicInteger(100);

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        new UserRepository().createUser("serwisant", PASSWORD, 1);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            s.execute("INSERT INTO cennik (id, nazwa, typ, cena, oplata_odblokowanie, aktywny, kolejnosc) "
                    + "VALUES (1, 'Minutowy', 'minutowy', 0.8, 5.0, 1, 1)");
        }
        server = TestServer.start();
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private record Client(HttpClient http, int id) {}

    private static HttpClient newHttp() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    /** Registers a klient through the Auth API (the session cookie stays in the client) and sets the balance. */
    private static Client client(double saldo) throws Exception {
        HttpClient http = newHttp();
        String email = "klient" + SEQ.incrementAndGet() + "@example.com";
        var res = call(http, "POST", "/api/auth/register", Json.toJson(Map.of("imieNazwisko", "Jan Kowalski",
                "email", email, "telefon", "+48 123 456 789", "haslo", PASSWORD, "haslo2", PASSWORD,
                "akceptacjaRegulaminu", true)));
        assertEquals(201, res.statusCode(), res.body());
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(
                "UPDATE uzytkownicy SET saldo = ? WHERE login = ?")) {
            ps.setDouble(1, saldo);
            ps.setString(2, email);
            ps.executeUpdate();
        }
        return new Client(http, Json.parse(res.body(), JsonObject.class).get("id").getAsInt());
    }

    private static HttpClient serwisant() throws Exception {
        HttpClient http = newHttp();
        var res = call(http, "POST", "/api/auth/login", Json.toJson(Map.of("login", "serwisant", "haslo", PASSWORD)));
        assertEquals(200, res.statusCode(), res.body());
        return http;
    }

    private static HttpResponse<String> call(HttpClient client, String method, String path, String json) throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path)).header("Content-Type", "application/json")
                .header("X-Requested-With", "XMLHttpRequest");
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> reserve(Client c, int scooter) throws Exception {
        return call(c.http(), "POST", "/api/scooters/" + scooter + "/reserve", null);
    }

    private static HttpResponse<String> rent(Client c, int scooter) throws Exception {
        return call(c.http(), "POST", "/api/scooters/" + scooter + "/rent", null);
    }

    private static HttpResponse<String> cancel(Client c, int scooter) throws Exception {
        return call(c.http(), "DELETE", "/api/scooters/" + scooter + "/reserve", null);
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static String kod(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").get("kod").getAsString();
    }

    private static String komunikat(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").get("komunikat").getAsString();
    }

    private static int scooter(String status) throws Exception {
        return scooter(status, null, null);
    }

    private static int scooter(String status, Integer reservedBy, String reservedUntil) throws Exception {
        int id = SCOOTER_SEQ.incrementAndGet();
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(
                "INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc, "
                        + "zarezerwowana_przez, zarezerwowana_do) VALUES (?, ?, 1, 1, 80, ?, 52.2297, 21.0122, ?, ?)")) {
            ps.setInt(1, id);
            ps.setString(2, "RT-" + id);
            ps.setString(3, status);
            ps.setObject(4, reservedBy);
            ps.setString(5, reservedUntil);
            ps.executeUpdate();
        }
        return id;
    }

    private static void exec(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            ps.executeUpdate();
        }
    }

    private static String scalar(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getString(1) : null;
            }
        }
    }

    private static String history(int scooter) throws Exception {
        return scalar("SELECT group_concat(z_statusu || '>' || na_status, ',') FROM "
                + "(SELECT * FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ? ORDER BY id)", scooter);
    }

    private static void addPackage(int userId, Integer minutes, String validUntil) throws Exception {
        exec("INSERT OR IGNORE INTO cennik (id, nazwa, typ, cena, minuty, waznosc_dni, aktywny) "
                + "VALUES (2, 'Pakiet', 'pakiet', 20, 60, 30, 1)");
        exec("INSERT INTO pakiety_uzytkownika (uzytkownik_id, cennik_id, pozostale_minuty, kupiono, wazny_do) "
                + "VALUES (?, 2, ?, ?, ?)", userId, minutes, PAST, validUntil);
    }

    // ---- rent ------------------------------------------------------------------------------------------------

    @Test
    void rentHappyPathReturnsRideAndWritesHistory() throws Exception {
        Client a = client(10);
        int s = scooter("dostepna");

        var res = rent(a, s);
        assertEquals(201, res.statusCode(), res.body());
        JsonObject ride = json(res);
        assertEquals("aktywny", ride.get("status").getAsString());
        assertEquals(s, ride.getAsJsonObject("hulajnoga").get("id").getAsInt());
        assertEquals("w_uzyciu", ride.getAsJsonObject("hulajnoga").get("status").getAsString());
        assertTrue(ride.get("zakonczenie").isJsonNull());
        assertTrue(ride.get("koniec").isJsonNull());
        assertEquals(0, ride.get("koszt").getAsDouble());
        assertEquals(0, ride.get("oplataDodatkowa").getAsDouble());
        assertEquals(0, ride.get("dystansKm").getAsDouble());
        assertEquals(52.2297, ride.getAsJsonObject("start").get("szerokosc").getAsDouble());
        assertEquals(21.0122, ride.getAsJsonObject("start").get("dlugosc").getAsDouble());
        assertTrue(Duration.between(Timestamps.parse(ride.get("rozpoczecie").getAsString()), Timestamps.now())
                .abs().getSeconds() < 30);

        assertEquals("w_uzyciu", scalar("SELECT status FROM hulajnogi WHERE id = ?", s));
        assertEquals("dostepna>w_uzyciu", history(s));
        assertEquals("1", scalar("SELECT COUNT(*) FROM przejazdy WHERE hulajnoga_id = ? AND status = 'aktywny'", s));
        // the fee is not charged at rent time (the ride settlement does that)
        assertEquals("10.0", scalar("SELECT saldo FROM uzytkownicy WHERE id = ?", a.id()));
    }

    @Test
    void reserveAndRentRequireAClient() throws Exception {
        int s = scooter("dostepna");
        var anonymous = new Client(newHttp(), 0);
        assertEquals(401, reserve(anonymous, s).statusCode());
        assertEquals(401, rent(anonymous, s).statusCode());
        assertEquals(401, cancel(anonymous, s).statusCode());

        var staff = new Client(serwisant(), 0);
        for (var res : List.of(reserve(staff, s), rent(staff, s), cancel(staff, s))) {
            assertEquals(403, res.statusCode());
            assertEquals("BRAK_UPRAWNIEN", kod(res));
        }
        assertEquals("dostepna", scalar("SELECT status FROM hulajnogi WHERE id = ?", s));
    }

    @Test
    void unknownScooterAndRoutes() throws Exception {
        Client a = client(10);
        assertEquals(404, rent(a, 99999).statusCode());
        assertEquals(404, reserve(a, 99999).statusCode());
        assertEquals(404, call(a.http(), "POST", "/api/scooters/abc/rent", null).statusCode());
        assertEquals(404, call(a.http(), "POST", "/api/scooters/1/unknown", null).statusCode());
        assertEquals(405, call(a.http(), "DELETE", "/api/scooters/1/rent", null).statusCode());
        assertEquals(405, call(a.http(), "POST", "/api/scooters/1", null).statusCode());
    }

    @Test
    void rentRejectsScootersThatAreNotAvailable() throws Exception {
        Client a = client(10);
        for (String status : List.of("w_uzyciu", "w_serwisie", "do_naladowania")) {
            var res = rent(a, scooter(status));
            assertEquals(409, res.statusCode(), status);
            assertEquals("NIEDOSTEPNA", kod(res), status);
        }
    }

    @Test
    void rentRejectsASecondActiveRide() throws Exception {
        Client a = client(50);
        assertEquals(201, rent(a, scooter("dostepna")).statusCode());
        int other = scooter("dostepna");
        var res = rent(a, other);
        assertEquals(409, res.statusCode());
        assertEquals("AKTYWNY_PRZEJAZD", kod(res));
        assertEquals("dostepna", scalar("SELECT status FROM hulajnogi WHERE id = ?", other));
    }

    @Test
    void rentNeedsBalanceForTheUnlockFee() throws Exception {
        Client poor = client(4.99);
        int s = scooter("dostepna");
        var res = rent(poor, s);
        assertEquals(409, res.statusCode());
        assertEquals("BRAK_SRODKOW", kod(res));
        assertTrue(komunikat(res).contains("5,00"), komunikat(res));
        assertEquals("dostepna", scalar("SELECT status FROM hulajnogi WHERE id = ?", s));
        assertEquals("0", scalar("SELECT COUNT(*) FROM przejazdy WHERE uzytkownik_id = ?", poor.id()));

        Client exact = client(5.0);
        assertEquals(201, rent(exact, scooter("dostepna")).statusCode());
    }

    @Test
    void activePackageReplacesTheBalanceRequirement() throws Exception {
        Client withPackage = client(0);
        addPackage(withPackage.id(), 30, FUTURE);
        assertEquals(201, rent(withPackage, scooter("dostepna")).statusCode());

        Client unlimited = client(0);
        addPackage(unlimited.id(), null, FUTURE); // pozostale_minuty NULL = unlimited
        assertEquals(201, rent(unlimited, scooter("dostepna")).statusCode());

        Client expired = client(0);
        addPackage(expired.id(), 30, PAST);
        assertEquals("BRAK_SRODKOW", kod(rent(expired, scooter("dostepna"))));

        Client used = client(0);
        addPackage(used.id(), 0, FUTURE);
        assertEquals("BRAK_SRODKOW", kod(rent(used, scooter("dostepna"))));
    }

    // ---- reserve ---------------------------------------------------------------------------------------------

    @Test
    void reserveHoldsTheScooterForTenMinutes() throws Exception {
        Client a = client(10);
        int s = scooter("dostepna");

        var res = reserve(a, s);
        assertEquals(200, res.statusCode(), res.body());
        JsonObject body = json(res);
        assertEquals("zarezerwowana", body.getAsJsonObject("hulajnoga").get("status").getAsString());
        assertEquals(s, body.getAsJsonObject("hulajnoga").get("id").getAsInt());
        LocalDateTime until = Timestamps.parse(body.get("zarezerwowanaDo").getAsString());
        long minutes = Duration.between(Timestamps.now(), until).toMinutes();
        assertTrue(minutes >= 9 && minutes <= 10, "until=" + until);
        assertEquals(String.valueOf(a.id()), scalar("SELECT zarezerwowana_przez FROM hulajnogi WHERE id = ?", s));
        assertEquals("dostepna>zarezerwowana", history(s));

        // hidden from everyone else
        assertEquals(404, call(newHttp(), "GET", "/api/scooters/" + s, null).statusCode());
        assertEquals(200, call(a.http(), "GET", "/api/scooters/" + s, null).statusCode());
    }

    @Test
    void oneActiveReservationPerUser() throws Exception {
        Client a = client(10);
        assertEquals(200, reserve(a, scooter("dostepna")).statusCode());
        int second = scooter("dostepna");
        var res = reserve(a, second);
        assertEquals(409, res.statusCode());
        assertEquals("AKTYWNA_REZERWACJA", kod(res));
        assertEquals("dostepna", scalar("SELECT status FROM hulajnogi WHERE id = ?", second));
    }

    @Test
    void reserveOnlyWhenAvailable() throws Exception {
        Client a = client(10);
        Client b = client(10);
        int s = scooter("dostepna");
        assertEquals(200, reserve(a, s).statusCode());
        var taken = reserve(b, s);
        assertEquals(409, taken.statusCode());
        assertEquals("NIEDOSTEPNA", kod(taken));
        assertEquals(409, reserve(b, scooter("w_uzyciu")).statusCode());
        assertEquals(409, reserve(b, scooter("w_serwisie")).statusCode());
    }

    @Test
    void reservingUserCanRentButOthersCannot() throws Exception {
        Client a = client(10);
        Client b = client(10);
        int s = scooter("dostepna");
        assertEquals(200, reserve(a, s).statusCode());

        var other = rent(b, s);
        assertEquals(409, other.statusCode());
        assertEquals("NIEDOSTEPNA", kod(other));

        var mine = rent(a, s);
        assertEquals(201, mine.statusCode(), mine.body());
        assertEquals("w_uzyciu", scalar("SELECT status FROM hulajnogi WHERE id = ?", s));
        assertEquals(null, scalar("SELECT zarezerwowana_przez FROM hulajnogi WHERE id = ?", s));
        assertEquals("dostepna>zarezerwowana,zarezerwowana>w_uzyciu", history(s));
    }

    @Test
    void cancelReleasesOnlyOwnReservation() throws Exception {
        Client a = client(10);
        Client b = client(10);
        int s = scooter("dostepna");
        assertEquals(404, cancel(a, s).statusCode(), "nothing reserved yet");
        assertEquals(200, reserve(a, s).statusCode());

        assertEquals(404, cancel(b, s).statusCode(), "somebody else's reservation");
        assertEquals("zarezerwowana", scalar("SELECT status FROM hulajnogi WHERE id = ?", s));

        var res = cancel(a, s);
        assertEquals(204, res.statusCode());
        assertEquals("", res.body());
        assertEquals("dostepna", scalar("SELECT status FROM hulajnogi WHERE id = ?", s));
        assertEquals("dostepna>zarezerwowana,zarezerwowana>dostepna", history(s));
        assertEquals(200, reserve(b, s).statusCode(), "free again");
    }

    // ---- expired reservations ---------------------------------------------------------------------------------

    @Test
    void expiredReservationIsFreeForEveryone() throws Exception {
        Client a = client(10);
        Client b = client(10);
        int s = scooter("zarezerwowana", a.id(), PAST);

        // catalog: visible to anonymous callers and reported as available
        var detail = call(newHttp(), "GET", "/api/scooters/" + s, null);
        assertEquals(200, detail.statusCode());
        assertEquals("dostepna", json(detail).get("status").getAsString());
        var list = call(newHttp(), "GET", "/api/scooters?status=dostepna&q=RT-" + s, null);
        assertEquals(1, json(list).get("razem").getAsInt());
        var reservedList = call(newHttp(), "GET", "/api/scooters?status=zarezerwowana&q=RT-" + s, null);
        assertEquals(0, json(reservedList).get("razem").getAsInt());

        var res = rent(b, s);
        assertEquals(201, res.statusCode(), res.body());
        assertEquals("dostepna>w_uzyciu", history(s), "an expired reservation is recorded as free");
    }

    @Test
    void expiredReservationCanBeReservedByAnotherUserAndDoesNotBlockTheOwner() throws Exception {
        Client a = client(10);
        Client b = client(10);
        int old = scooter("zarezerwowana", a.id(), PAST);
        int s = scooter("zarezerwowana", b.id(), PAST);
        assertEquals(200, reserve(a, s).statusCode(), "a's own expired reservation must not count");
        assertEquals(String.valueOf(a.id()), scalar("SELECT zarezerwowana_przez FROM hulajnogi WHERE id = ?", s));
        assertEquals("dostepna>zarezerwowana", history(s));
        assertEquals(200, call(a.http(), "GET", "/api/scooters/" + old, null).statusCode());
    }

    // ---- concurrency -----------------------------------------------------------------------------------------

    private static List<Integer> race(List<Callable<HttpResponse<String>>> calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.size());
        CountDownLatch ready = new CountDownLatch(calls.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Integer>> futures = new ArrayList<>();
            for (var call : calls) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    return call.call().statusCode();
                }));
            }
            ready.await();
            go.countDown();
            List<Integer> statuses = new ArrayList<>();
            for (var f : futures) statuses.add(f.get());
            Collections.sort(statuses);
            return statuses;
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void twoConcurrentRentsOfOneScooterYieldExactlyOneRide() throws Exception {
        for (int round = 0; round < 3; round++) {
            Client a = client(10);
            Client b = client(10);
            int s = scooter("dostepna");
            List<Integer> statuses = race(List.of(() -> rent(a, s), () -> rent(b, s)));
            assertEquals(List.of(201, 409), statuses, "round " + round);
            assertEquals("1", scalar("SELECT COUNT(*) FROM przejazdy WHERE hulajnoga_id = ?", s));
            assertEquals("w_uzyciu", scalar("SELECT status FROM hulajnogi WHERE id = ?", s));
            assertEquals("dostepna>w_uzyciu", history(s));
        }
    }

    @Test
    void concurrentRentAndReserveOfOneScooterHaveOneWinner() throws Exception {
        Client a = client(10);
        Client b = client(10);
        int s = scooter("dostepna");
        List<Integer> statuses = race(List.of(() -> rent(a, s), () -> reserve(b, s)));
        assertEquals(1, statuses.stream().filter(code -> code == 409).count(), statuses.toString());
        assertEquals(1, statuses.stream().filter(code -> code == 200 || code == 201).count(), statuses.toString());
    }

    @Test
    void sameUserCannotStartTwoRidesAtOnce() throws Exception {
        Client a = client(50);
        int s1 = scooter("dostepna");
        int s2 = scooter("dostepna");
        List<Integer> statuses = race(List.of(() -> rent(a, s1), () -> rent(a, s2)));
        assertEquals(List.of(201, 409), statuses);
        assertEquals("1", scalar("SELECT COUNT(*) FROM przejazdy WHERE uzytkownik_id = ?", a.id()));
        assertFalse(scalar("SELECT group_concat(status) FROM hulajnogi WHERE id IN (?, ?)", s1, s2)
                .equals("w_uzyciu,w_uzyciu"));
    }
}
