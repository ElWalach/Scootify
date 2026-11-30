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
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /api/rides/*: active ride, pause/resume and ending with billing. Time is moved by editing {@code rozpoczecie}. */
class RidesIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static final AtomicInteger SCOOTER_SEQ = new AtomicInteger(200);

    private static TestDatabase db;
    private static TestServer server;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        new UserRepository().createUser("serwisant", PASSWORD, 1);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', "
                    + "'[[52.0,20.9],[52.0,21.1],[52.4,21.1],[52.4,20.9]]')");
            s.execute("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (2, 'Obszar', 'obszar', "
                    + "'[[51.9,20.8],[51.9,21.2],[52.5,21.2],[52.5,20.8]]')");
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

    /** Registers a klient (Auth API) and tops up the wallet through the Wallet API. */
    private static Client client(int topUp) throws Exception {
        HttpClient http = newHttp();
        String email = "jazda" + SEQ.incrementAndGet() + "@example.com";
        var res = call(http, "POST", "/api/auth/register", Json.toJson(Map.of("imieNazwisko", "Jan Kowalski",
                "email", email, "telefon", "+48 123 456 789", "haslo", PASSWORD, "haslo2", PASSWORD,
                "akceptacjaRegulaminu", true)));
        assertEquals(201, res.statusCode(), res.body());
        if (topUp > 0) {
            var top = call(http, "POST", "/api/me/wallet/topup", "{\"kwota\":" + topUp + "}");
            assertEquals(200, top.statusCode(), top.body());
        }
        return new Client(http, Json.parse(res.body(), JsonObject.class).get("id").getAsInt());
    }

    private static HttpResponse<String> call(HttpClient client, String method, String path, String json) throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path)).header("Content-Type", "application/json")
                .header("X-Requested-With", "XMLHttpRequest");
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static String kod(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").get("kod").getAsString();
    }

    private static int scooter(int battery) throws Exception {
        int id = SCOOTER_SEQ.incrementAndGet();
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES (" + id + ", 'RI-" + id + "', 1, 1, " + battery + ", 'dostepna', 52.2297, 21.0122)");
        }
        return id;
    }

    /** Rents the scooter and moves the ride's start back so that it has been running for {@code minutes}. */
    private static int rentAndRide(Client c, int scooter, int minutes) throws Exception {
        var res = call(c.http(), "POST", "/api/scooters/" + scooter + "/rent", null);
        assertEquals(201, res.statusCode(), res.body());
        int rideId = json(res).get("id").getAsInt();
        try (Connection db = Database.getConnection(); PreparedStatement ps = db.prepareStatement(
                "UPDATE przejazdy SET rozpoczecie = ? WHERE id = ?")) {
            ps.setString(1, Timestamps.format(Timestamps.now().minusSeconds(minutes * 60L - 30)));
            ps.setInt(2, rideId);
            ps.executeUpdate();
        }
        return rideId;
    }

    private static double saldo(Client c) throws Exception {
        var res = call(c.http(), "GET", "/api/me/wallet", null);
        assertEquals(200, res.statusCode(), res.body());
        return json(res).get("saldo").getAsDouble();
    }

    private static String queryString(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    // ---- tests -----------------------------------------------------------------------------------------------

    @Test
    void anonymousAndMissingCsrfHeaderAreRejected() throws Exception {
        HttpClient anonymous = newHttp();
        assertEquals(401, call(anonymous, "GET", "/api/rides/active", null).statusCode());
        assertEquals(401, call(anonymous, "POST", "/api/rides/1/end", null).statusCode());

        Client c = client(0);
        var noHeader = c.http().send(HttpRequest.newBuilder(server.uri("/api/rides/1/end"))
                .POST(HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(403, noHeader.statusCode());
    }

    @Test
    void noActiveRideIs204() throws Exception {
        Client c = client(0);
        var res = call(c.http(), "GET", "/api/rides/active", null);
        assertEquals(204, res.statusCode());
        assertEquals("", res.body());
    }

    @Test
    void activeRideThenPauseResumeAndEndWithBilling() throws Exception {
        Client c = client(50);
        int scooter = scooter(80);
        int rideId = rentAndRide(c, scooter, 10);

        var active = call(c.http(), "GET", "/api/rides/active", null);
        assertEquals(200, active.statusCode(), active.body());
        JsonObject ride = json(active);
        assertEquals(rideId, ride.get("id").getAsInt());
        assertEquals("aktywny", ride.get("status").getAsString());
        assertTrue(ride.get("czasSek").getAsLong() >= 570);
        assertEquals(13.0, ride.get("kosztBiezacy").getAsDouble(), 1e-9); // 5 + 10 * 0.80
        assertEquals(2.5, ride.get("dystansKm").getAsDouble(), 1e-9);
        assertEquals(75, ride.getAsJsonObject("hulajnoga").get("bateria").getAsInt());

        var paused = call(c.http(), "POST", "/api/rides/" + rideId + "/pause", null);
        assertEquals(200, paused.statusCode(), paused.body());
        assertEquals("wstrzymany", json(paused).get("status").getAsString());
        assertEquals("wstrzymany", json(call(c.http(), "GET", "/api/rides/active", null)).get("status").getAsString());
        assertEquals("KONFLIKT", kod(call(c.http(), "POST", "/api/rides/" + rideId + "/pause", null)));

        var resumed = call(c.http(), "POST", "/api/rides/" + rideId + "/resume", null);
        assertEquals(200, resumed.statusCode(), resumed.body());
        assertEquals("aktywny", json(resumed).get("status").getAsString());
        assertEquals(409, call(c.http(), "POST", "/api/rides/" + rideId + "/resume", null).statusCode());

        var end = call(c.http(), "POST", "/api/rides/" + rideId + "/end", "{\"szerokosc\":52.25,\"dlugosc\":21.0}");
        assertEquals(200, end.statusCode(), end.body());
        JsonObject summary = json(end);
        JsonObject bill = summary.getAsJsonObject("rozliczenie");
        assertEquals(5.0, bill.get("odblokowanie").getAsDouble());
        assertEquals(10, bill.get("minuty").getAsInt());
        assertEquals(0.8, bill.get("stawka").getAsDouble());
        assertEquals(0, bill.get("zPakietu").getAsInt());
        assertEquals(0.0, bill.get("rabat").getAsDouble());
        assertEquals(0.0, bill.get("oplataDodatkowa").getAsDouble());
        assertEquals(13.0, bill.get("razem").getAsDouble());
        assertEquals(37.0, summary.get("saldoPo").getAsDouble());
        assertFalse(summary.get("pozaStrefa").getAsBoolean());
        JsonObject finished = summary.getAsJsonObject("przejazd");
        assertEquals("zakonczony", finished.get("status").getAsString());
        assertEquals(13.0, finished.get("koszt").getAsDouble());
        assertEquals(52.25, finished.getAsJsonObject("koniec").get("szerokosc").getAsDouble());
        assertEquals("dostepna", finished.getAsJsonObject("hulajnoga").get("status").getAsString());
        assertEquals(75, finished.getAsJsonObject("hulajnoga").get("bateria").getAsInt());

        assertEquals(37.0, saldo(c));
        var transactions = json(call(c.http(), "GET", "/api/me/transactions", null)).getAsJsonArray("elementy");
        assertEquals("przejazd", transactions.get(0).getAsJsonObject().get("typ").getAsString());
        assertEquals(-13.0, transactions.get(0).getAsJsonObject().get("kwota").getAsDouble());
        assertEquals(204, call(c.http(), "GET", "/api/rides/active", null).statusCode());

        var again = call(c.http(), "POST", "/api/rides/" + rideId + "/end", null);
        assertEquals(409, again.statusCode());
        assertEquals(37.0, saldo(c));
    }

    @Test
    void endingWithoutABodyUsesASimulatedEndPoint() throws Exception {
        Client c = client(50);
        int rideId = rentAndRide(c, scooter(90), 4);

        var end = call(c.http(), "POST", "/api/rides/" + rideId + "/end", null);

        assertEquals(200, end.statusCode(), end.body());
        JsonObject finished = json(end).getAsJsonObject("przejazd");
        assertFalse(finished.get("koniec").isJsonNull());
        assertEquals(1.0, finished.get("dystansKm").getAsDouble(), 1e-9);
        assertEquals(88, finished.getAsJsonObject("hulajnoga").get("bateria").getAsInt());
    }

    @Test
    void endingOutsideAParkingZoneChargesThePenaltyAsASeparateTransaction() throws Exception {
        Client c = client(100);
        int rideId = rentAndRide(c, scooter(80), 5);

        var end = call(c.http(), "POST", "/api/rides/" + rideId + "/end", "{\"szerokosc\":50.0,\"dlugosc\":19.0}");

        assertEquals(200, end.statusCode(), end.body());
        JsonObject summary = json(end);
        assertTrue(summary.get("pozaStrefa").getAsBoolean());
        assertEquals(20.0, summary.getAsJsonObject("rozliczenie").get("oplataDodatkowa").getAsDouble());
        assertEquals(29.0, summary.getAsJsonObject("rozliczenie").get("razem").getAsDouble()); // 5 + 4 + 20
        assertEquals(71.0, summary.get("saldoPo").getAsDouble());
        var items = json(call(c.http(), "GET", "/api/me/transactions", null)).getAsJsonArray("elementy");
        assertEquals("kara", items.get(0).getAsJsonObject().get("typ").getAsString());
        assertEquals(-20.0, items.get(0).getAsJsonObject().get("kwota").getAsDouble());
        assertEquals("przejazd", items.get(1).getAsJsonObject().get("typ").getAsString());
        assertEquals(-9.0, items.get(1).getAsJsonObject().get("kwota").getAsDouble());
    }

    @Test
    void lowBatteryAfterTheRideSendsTheScooterToChargingAndOpensATask() throws Exception {
        Client c = client(50);
        int scooter = scooter(22);
        int rideId = rentAndRide(c, scooter, 10);

        var end = call(c.http(), "POST", "/api/rides/" + rideId + "/end", "{\"szerokosc\":52.25,\"dlugosc\":21.0}");

        assertEquals(200, end.statusCode(), end.body());
        JsonObject s = json(end).getAsJsonObject("przejazd").getAsJsonObject("hulajnoga");
        assertEquals("do_naladowania", s.get("status").getAsString());
        assertEquals(17, s.get("bateria").getAsInt());
        assertEquals("otwarte", queryString("SELECT status FROM zadania_serwisowe WHERE typ = 'bateria' "
                + "AND hulajnoga_id = " + scooter));
    }

    @Test
    void someoneElsesRideCannotBeTouched() throws Exception {
        Client owner = client(50);
        Client other = client(50);
        int rideId = rentAndRide(owner, scooter(80), 3);

        for (String action : new String[] {"pause", "resume", "end"}) {
            var res = call(other.http(), "POST", "/api/rides/" + rideId + "/" + action, null);
            assertEquals(403, res.statusCode(), action);
            assertEquals("BRAK_UPRAWNIEN", kod(res));
        }
        assertEquals(204, call(other.http(), "GET", "/api/rides/active", null).statusCode());
        assertEquals("aktywny", queryString("SELECT status FROM przejazdy WHERE id = " + rideId));
        assertEquals(200, call(owner.http(), "POST", "/api/rides/" + rideId + "/end", null).statusCode());
    }

    @Test
    void unknownRidesActionsAndBadCoordinates() throws Exception {
        Client c = client(50);
        assertEquals(404, call(c.http(), "POST", "/api/rides/999999/end", null).statusCode());
        assertEquals(404, call(c.http(), "POST", "/api/rides/abc/end", null).statusCode());
        assertEquals(404, call(c.http(), "POST", "/api/rides/1/explode", null).statusCode());
        assertEquals(404, call(c.http(), "GET", "/api/rides/1", null).statusCode());
        assertEquals(404, call(c.http(), "POST", "/api/rides/active", null).statusCode());

        int rideId = rentAndRide(c, scooter(80), 2);
        var half = call(c.http(), "POST", "/api/rides/" + rideId + "/end", "{\"szerokosc\":52.2}");
        assertEquals(400, half.statusCode());
        assertEquals("WALIDACJA", kod(half));
        assertEquals(400, call(c.http(), "POST", "/api/rides/" + rideId + "/end", "{\"szerokosc\":95,\"dlugosc\":21}").statusCode());
        assertEquals(400, call(c.http(), "POST", "/api/rides/" + rideId + "/end", "not json").statusCode());
        assertEquals("aktywny", queryString("SELECT status FROM przejazdy WHERE id = " + rideId));
    }
}
