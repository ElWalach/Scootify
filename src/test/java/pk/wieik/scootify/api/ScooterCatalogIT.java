package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** GET /api/scooters and /api/scooters/{id} against fixture rows (zones 1–2, models 1–2, scooters 1–8). */
class ScooterCatalogIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final double LAT = 52.2297;
    private static final double LNG = 21.0122;

    private static TestDatabase db;
    private static TestServer server;
    private static final HttpClient ANON = HttpClient.newHttpClient();
    private static HttpClient klientA;
    private static HttpClient klientB;
    private static HttpClient serwisant;
    private static HttpClient admin;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        UserRepository users = new UserRepository();
        users.createUser("klientA", PASSWORD, 0);
        users.createUser("klientB", PASSWORD, 0);
        users.createUser("serwisant", PASSWORD, 1);
        users.createUser("admin", PASSWORD, 2);
        insertFixtures();
        server = TestServer.start();
        klientA = loggedIn("klientA");
        klientB = loggedIn("klientB");
        serwisant = loggedIn("serwisant");
        admin = loggedIn("admin");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    private static int userId(Statement s, String login) throws Exception {
        try (var rs = s.executeQuery("SELECT id FROM uzytkownicy WHERE login = '" + login + "'")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static void insertFixtures() throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES "
                    + "(1, 'Xiaomi', 'Mi 4', 25, 30), (2, 'Segway', 'Ninebot Max', 20, 65)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie'), (2, 'Mokotów', 'popyt')");
            int a = userId(s, "klientA");
            int b = userId(s, "klientB");
            // id, kod, model, strefa, bateria, status, lat, lng, reservedBy
            Object[][] rows = {
                {1, "SC-001", 1, 1, 90, "dostepna", LAT, LNG, null},
                {2, "SC-002", 1, 1, 50, "dostepna", 52.2307, LNG, null},          // ~111 m north
                {3, "SC-003", 2, 2, 20, "do_naladowania", 52.2397, LNG, null},    // ~1112 m north
                {4, "SC-004", 2, 2, 75, "w_serwisie", 52.3297, LNG, null},        // ~11 km north
                {5, "SC-005", 1, 1, 60, "w_uzyciu", 52.2300, 21.0200, null},      // ~530 m east
                {6, "SC-006", 1, 1, 100, "zarezerwowana", 52.2299, 21.0125, a},
                {7, "SC-007", 2, 2, 40, "zarezerwowana", 52.2301, 21.0127, b},
                {8, "ZX-900", 1, 1, 10, "dostepna", 52.5, 21.5, null},
            };
            try (PreparedStatement ps = c.prepareStatement("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, "
                    + "bateria, status, szerokosc, dlugosc, zarezerwowana_przez, zarezerwowana_do, numer_seryjny, "
                    + "data_zakupu, online) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)")) {
                for (Object[] r : rows) {
                    for (int i = 0; i < 9; i++) ps.setObject(i + 1, r[i]);
                    ps.setObject(10, r[8] == null ? null : "2099-01-01T00:00:00");
                    ps.setString(11, "SN-" + r[0]);
                    ps.setString(12, "2025-03-01");
                    ps.setInt(13, (int) r[0] == 3 ? 0 : 1);
                    ps.executeUpdate();
                }
            }
        }
    }

    private static HttpClient loggedIn(String login) throws Exception {
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var res = client.send(HttpRequest.newBuilder(server.uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Requested-With", "XMLHttpRequest")
                .POST(HttpRequest.BodyPublishers.ofString("{\"login\":\"" + login + "\",\"haslo\":\"" + PASSWORD + "\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), "login failed for " + login);
        return client;
    }

    private static HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static List<Integer> ids(HttpClient client, String query) throws Exception {
        var res = get(client, "/api/scooters" + query);
        assertEquals(200, res.statusCode(), query + " → " + res.body());
        List<Integer> ids = new ArrayList<>();
        for (JsonElement e : json(res).getAsJsonArray("elementy")) ids.add(e.getAsJsonObject().get("id").getAsInt());
        return ids;
    }

    private static List<Integer> ids(String query) throws Exception {
        return ids(ANON, query);
    }

    private static void assertInvalid(String query, String field) throws Exception {
        var res = get(ANON, "/api/scooters" + query);
        assertEquals(400, res.statusCode(), query);
        JsonObject blad = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", blad.get("kod").getAsString());
        assertTrue(blad.getAsJsonObject("pola").has(field), query + " → " + res.body());
    }

    // ---- shape -----------------------------------------------------------------------------------------------

    @Test
    void anonymousListHasContractShape() throws Exception {
        var res = get(ANON, "/api/scooters");
        assertEquals(200, res.statusCode());
        assertEquals("no-store", res.headers().firstValue("Cache-Control").orElse(""));
        JsonObject body = json(res);
        assertEquals(1, body.get("strona").getAsInt());
        assertEquals(20, body.get("liczba").getAsInt());
        assertEquals(6, body.get("razem").getAsInt()); // 8 minus 2 reserved by other people
        JsonArray items = body.getAsJsonArray("elementy");
        assertEquals(6, items.size());

        JsonObject first = items.get(0).getAsJsonObject();
        assertEquals(1, first.get("id").getAsInt());
        assertEquals("SC-001", first.get("kodQr").getAsString());
        assertEquals("dostepna", first.get("status").getAsString());
        assertEquals(90, first.get("bateria").getAsInt());
        assertEquals(LAT, first.get("szerokosc").getAsDouble(), 1e-9);
        assertEquals(27.0, first.get("zasiegKm").getAsDouble(), 1e-9); // 30 km × 90 %
        JsonObject model = first.getAsJsonObject("model");
        assertEquals("Xiaomi", model.get("producent").getAsString());
        assertEquals("Mi 4", model.get("nazwa").getAsString());
        assertEquals(25, model.get("maxPredkosc").getAsInt());
        JsonObject strefa = first.getAsJsonObject("strefa");
        assertEquals(1, strefa.get("id").getAsInt());
        assertEquals("Centrum", strefa.get("nazwa").getAsString());
        assertEquals("parkowanie", strefa.get("typ").getAsString());
        assertTrue(first.get("odleglosc").isJsonNull());
        assertFalse(first.has("numerSeryjny"));
    }

    @Test
    void rangeIsRoundedToOneDecimal() throws Exception {
        var res = get(ANON, "/api/scooters/3"); // 65 km × 20 % = 13.0
        assertEquals(13.0, json(res).get("zasiegKm").getAsDouble(), 1e-9);
        res = get(ANON, "/api/scooters/5"); // 30 km × 60 % = 18.0
        assertEquals(18.0, json(res).get("zasiegKm").getAsDouble(), 1e-9);
        res = get(ANON, "/api/scooters/4"); // 65 km × 75 % = 48.75 → 48.8
        assertEquals(48.8, json(res).get("zasiegKm").getAsDouble(), 1e-9);
    }

    // ---- filters ---------------------------------------------------------------------------------------------

    @Test
    void statusFilter() throws Exception {
        assertEquals(List.of(1, 2, 8), ids("?status=dostepna"));
        assertEquals(List.of(1, 2, 3, 8), ids("?status=dostepna&status=do_naladowania"));
        assertEquals(List.of(1, 2, 3, 8), ids("?status=dostepna,do_naladowania"));
        assertEquals(List.of(4), ids("?status=w_serwisie"));
        assertInvalid("?status=zepsuta", "status");
    }

    @Test
    void batteryRange() throws Exception {
        assertEquals(List.of(2, 4, 5), ids("?bateriaOd=50&bateriaDo=75"));
        assertEquals(List.of(1), ids("?bateriaOd=90"));
        assertEquals(List.of(3, 8), ids("?bateriaDo=20"));
        assertInvalid("?bateriaOd=101", "bateriaOd");
        assertInvalid("?bateriaDo=-5", "bateriaDo");
        assertInvalid("?bateriaOd=abc", "bateriaOd");
        assertInvalid("?bateriaOd=80&bateriaDo=20", "bateriaOd");
    }

    @Test
    void zoneAndModel() throws Exception {
        assertEquals(List.of(3, 4), ids("?strefa=2")); // #7 is reserved by someone else
        assertEquals(List.of(1, 2, 5, 8), ids("?strefa=1"));
        assertEquals(List.of(3, 4), ids("?model=2"));
        assertEquals(List.of(1, 2, 5, 8), ids("?model=1"));
        assertEquals(List.of(), ids("?strefa=99"));
        assertEquals(List.of(3, 4), ids("?strefa=2&model=2"));
        assertInvalid("?strefa=abc", "strefa");
    }

    @Test
    void codePrefixIsCaseInsensitiveAndLiteral() throws Exception {
        assertEquals(List.of(1, 2, 3, 4, 5), ids("?q=sc-00"));
        assertEquals(List.of(8), ids("?q=zx"));
        assertEquals(List.of(), ids("?q=C-00"));   // prefix only
        assertEquals(List.of(), ids("?q=%25"));    // '%' is not a wildcard
        assertEquals(List.of(), ids("?q=SC_001")); // '_' is not a wildcard
        assertEquals(List.of(1, 2, 3, 4, 5, 8), ids("?q="));
    }

    @Test
    void boundingBox() throws Exception {
        assertEquals(List.of(1, 2), ids("?minLat=52.229&maxLat=52.231&minLng=21.01&maxLng=21.014"));
        assertInvalid("?minLat=52.2&maxLat=52.3", "minLat");
        assertInvalid("?minLat=53&maxLat=52&minLng=20&maxLng=21", "minLat");
    }

    @Test
    void radiusFilterSortsAndPagesByDistance() throws Exception {
        String around = "?lat=" + LAT + "&lng=" + LNG;
        var res = get(ANON, "/api/scooters" + around + "&promien=1200&sort=odleglosc");
        assertEquals(200, res.statusCode());
        JsonObject body = json(res);
        assertEquals(4, body.get("razem").getAsInt());
        JsonArray items = body.getAsJsonArray("elementy");
        List<Integer> order = new ArrayList<>();
        List<Integer> distances = new ArrayList<>();
        for (JsonElement e : items) {
            order.add(e.getAsJsonObject().get("id").getAsInt());
            distances.add(e.getAsJsonObject().get("odleglosc").getAsInt());
        }
        assertEquals(List.of(1, 2, 5, 3), order);
        assertEquals(0, distances.get(0));
        assertEquals(111, distances.get(1), 2);
        assertEquals(531, distances.get(2), 10);
        assertEquals(1112, distances.get(3), 3);

        assertEquals(List.of(5, 3), ids(around + "&promien=1200&sort=odleglosc&strona=2&liczba=2"));
        assertEquals(List.of(1, 2, 3, 4, 5, 8), ids(around + "&sort=odleglosc").stream().sorted().toList());
        assertEquals(List.of(8), ids(around + "&sort=-bateria&promien=100000&status=dostepna&bateriaDo=10"));
        assertEquals(List.of(1), ids(around + "&promien=50")); // #6 is within 50 m but hidden
        assertInvalid("?sort=odleglosc", "sort");
        assertInvalid("?lat=52", "lng");
        assertInvalid("?lat=91&lng=21", "lat");
        assertInvalid("?promien=100", "promien");
    }

    @Test
    void sorting() throws Exception {
        assertEquals(List.of(8, 3, 2, 5, 4, 1), ids("?sort=bateria"));
        assertEquals(List.of(1, 4, 5, 2, 3, 8), ids("?sort=-bateria"));
        assertEquals(List.of(1, 2, 3, 4, 5, 8), ids("?sort=kodQr"));
        assertEquals(List.of(1, 2, 3, 4, 5, 8), ids("?sort=id"));
        assertInvalid("?sort=cena", "sort");
        assertInvalid("?sort=haslo;DROP", "sort");
    }

    @Test
    void combinedFiltersAndPaging() throws Exception {
        assertEquals(List.of(4), ids("?status=w_serwisie&strona=1&liczba=10"));
        assertEquals(List.of(1, 2), ids("?status=dostepna&bateriaOd=40&sort=id"));
        assertEquals(List.of(2), ids("?status=dostepna&bateriaOd=40&bateriaDo=60&strefa=1&model=1&q=sc"));
    }

    @Test
    void pagination() throws Exception {
        var res = get(ANON, "/api/scooters?strona=2&liczba=4");
        JsonObject body = json(res);
        assertEquals(2, body.get("strona").getAsInt());
        assertEquals(4, body.get("liczba").getAsInt());
        assertEquals(6, body.get("razem").getAsInt());
        assertEquals(2, body.getAsJsonArray("elementy").size());
        assertEquals(List.of(), ids("?strona=9&liczba=4"));
        assertEquals(6, json(get(ANON, "/api/scooters?strona=9&liczba=4")).get("razem").getAsInt());
        assertInvalid("?strona=0", "strona");
        assertInvalid("?strona=abc", "strona");
        assertInvalid("?liczba=101", "liczba");
        assertInvalid("?liczba=0", "liczba");
    }

    // ---- detail ----------------------------------------------------------------------------------------------

    @Test
    void detailAddsInternalFields() throws Exception {
        var res = get(ANON, "/api/scooters/1");
        assertEquals(200, res.statusCode());
        JsonObject s = json(res);
        assertEquals("SC-001", s.get("kodQr").getAsString());
        assertEquals("SN-1", s.get("numerSeryjny").getAsString());
        assertEquals("2025-03-01", s.get("dataZakupu").getAsString());
        assertTrue(s.get("online").getAsBoolean());
        assertEquals("Mi 4", s.getAsJsonObject("model").get("nazwa").getAsString());
        assertFalse(json(get(ANON, "/api/scooters/3")).get("online").getAsBoolean());
    }

    @Test
    void unknownAndMalformedIdsAre404() throws Exception {
        for (String path : new String[] {"/api/scooters/999", "/api/scooters/abc", "/api/scooters/0",
                "/api/scooters/1/unknown"}) {
            var res = get(ANON, path);
            assertEquals(404, res.statusCode(), path);
            assertEquals("NIE_ZNALEZIONO", json(res).getAsJsonObject("blad").get("kod").getAsString());
        }
    }

    @Test
    void onlyReadingIsSupported() throws Exception {
        var res = ANON.send(HttpRequest.newBuilder(server.uri("/api/scooters")).header("X-Requested-With", "XMLHttpRequest")
                .header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(405, res.statusCode());
    }

    // ---- reserved-scooter privacy -------------------------------------------------------------------------------

    @Test
    void reservedByOthersIsHiddenFromAnonymousAndClients() throws Exception {
        assertEquals(404, get(ANON, "/api/scooters/6").statusCode());
        assertEquals(404, get(ANON, "/api/scooters/7").statusCode());
        assertEquals(List.of(), ids("?status=zarezerwowana"));

        assertEquals(List.of(1, 2, 3, 4, 5, 6, 8), ids(klientA, ""));
        assertEquals(200, get(klientA, "/api/scooters/6").statusCode());
        assertEquals(404, get(klientA, "/api/scooters/7").statusCode());
        assertEquals(List.of(6), ids(klientA, "?status=zarezerwowana"));
        assertEquals(7, json(get(klientA, "/api/scooters")).get("razem").getAsInt());

        assertEquals(List.of(1, 2, 3, 4, 5, 7, 8), ids(klientB, ""));
        assertEquals(404, get(klientB, "/api/scooters/6").statusCode());
        assertEquals(200, get(klientB, "/api/scooters/7").statusCode());
    }

    @Test
    void serviceAndAdminSeeEverything() throws Exception {
        for (HttpClient staff : new HttpClient[] {serwisant, admin}) {
            assertEquals(8, json(get(staff, "/api/scooters")).get("razem").getAsInt());
            assertEquals(200, get(staff, "/api/scooters/6").statusCode());
            assertEquals(200, get(staff, "/api/scooters/7").statusCode());
            assertEquals(List.of(6, 7), ids(staff, "?status=zarezerwowana"));
        }
    }
}
