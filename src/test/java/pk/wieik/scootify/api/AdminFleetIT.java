package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.service.StatusTransitions;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /api/admin/scooters (+ /status, /history), /api/admin/models and /api/admin/zones. */
class AdminFleetIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String FUTURE = "2099-01-01T00:00:00";
    private static final String PAST = "2020-01-01T00:00:00";
    private static final String[] STATUSES = {"dostepna", "zarezerwowana", "w_uzyciu", "do_naladowania", "w_serwisie"};

    private static TestDatabase db;
    private static TestServer server;
    private static HttpClient admin;
    private static int adminId;
    private static final AtomicInteger SEQ = new AtomicInteger(1000);

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        UserRepository users = new UserRepository();
        users.createUser("klient", PASSWORD, 0);
        users.createUser("serwisant", PASSWORD, 1);
        exec("INSERT INTO uzytkownicy (login, haslo, uprawnienia) VALUES (?, ?, 2)", "admin",
                PasswordUtil.hashPassword(PASSWORD));
        exec("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        exec("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (2, 'Segway', 'Ninebot', 20, 40)");
        exec("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
        exec("INSERT INTO strefy (id, nazwa, typ) VALUES (2, 'Dworzec', 'popyt')");
        server = TestServer.start();
        admin = login("admin");
        adminId = Integer.parseInt(scalar("SELECT id FROM uzytkownicy WHERE login = 'admin'"));
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- helpers ---------------------------------------------------------------------------------------------

    private static HttpClient login(String login) throws Exception {
        HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var res = call(http, "POST", "/api/auth/login", Json.toJson(Map.of("login", login, "haslo", PASSWORD)));
        assertEquals(200, res.statusCode(), res.body());
        return http;
    }

    private static HttpResponse<String> call(HttpClient client, String method, String path, String json) throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path)).header("Content-Type", "application/json")
                .header("X-Requested-With", "XMLHttpRequest");
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return call(admin, "GET", path, null);
    }

    private static HttpResponse<String> send(String method, String path, Object body) throws Exception {
        return call(admin, method, path, body == null ? null : Json.toJson(body));
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static String kod(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").get("kod").getAsString();
    }

    private static JsonObject pola(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").getAsJsonObject("pola");
    }

    private static List<String> codes(HttpResponse<String> res) {
        List<String> out = new ArrayList<>();
        for (JsonElement e : json(res).getAsJsonArray("elementy")) out.add(e.getAsJsonObject().get("kodQr").getAsString());
        return out;
    }

    private static Map<String, Object> form(String serial) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("modelId", 1);
        m.put("numerSeryjny", serial);
        m.put("dataZakupu", "2024-05-01");
        m.put("strefaId", 1);
        m.put("bateria", 80);
        m.put("szerokosc", 52.2297);
        m.put("dlugosc", 21.0122);
        return m;
    }

    private static String uniqueSerial() {
        return "SN-" + SEQ.incrementAndGet();
    }

    /** Inserts a scooter (rowid chosen by SQLite, as the API does) and names it {@code T-<id>} / {@code SN-T<id>}. */
    private static int scooter(String status) throws Exception {
        String tmp = "TMP-" + SEQ.incrementAndGet();
        exec("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc, "
                + "numer_seryjny, data_zakupu, zarezerwowana_do) VALUES (?, 1, 1, 70, ?, 52.2, 21.0, ?, '2024-01-01', ?)",
                tmp, status, tmp, status.equals("zarezerwowana") ? FUTURE : null);
        int id = Integer.parseInt(scalar("SELECT id FROM hulajnogi WHERE kod_qr = ?", tmp));
        exec("UPDATE hulajnogi SET kod_qr = ?, numer_seryjny = ? WHERE id = ?", "T-" + id, "SN-T" + id, id);
        return id;
    }

    private static int newUser() throws Exception {
        int n = SEQ.incrementAndGet();
        exec("INSERT INTO uzytkownicy (login, haslo, uprawnienia) VALUES (?, 'x', 0)", "u" + n);
        return Integer.parseInt(scalar("SELECT id FROM uzytkownicy WHERE login = ?", "u" + n));
    }

    private static void ride(int scooter, String status) throws Exception {
        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) VALUES (?, ?, ?, ?)",
                newUser(), scooter, PAST, status);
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

    // ---- roles -----------------------------------------------------------------------------------------------

    @Test
    void onlyAdministratorsMayUseTheAdminEndpoints() throws Exception {
        HttpClient anonymous = HttpClient.newHttpClient();
        HttpClient klient = login("klient");
        HttpClient serwisant = login("serwisant");
        for (String path : List.of("/api/admin/scooters", "/api/admin/scooters/1", "/api/admin/scooters/1/history",
                "/api/admin/models", "/api/admin/zones")) {
            assertEquals(401, call(anonymous, "GET", path, null).statusCode(), path);
            assertEquals(403, call(klient, "GET", path, null).statusCode(), path);
            assertEquals(403, call(serwisant, "GET", path, null).statusCode(), path);
        }
        assertEquals(403, call(klient, "POST", "/api/admin/scooters", Json.toJson(form("X"))).statusCode());
        assertEquals(403, call(serwisant, "DELETE", "/api/admin/scooters/1", null).statusCode());
        assertEquals(403, call(serwisant, "PATCH", "/api/admin/scooters/1/status", "{\"status\":\"dostepna\"}").statusCode());
    }

    // ---- lookups ---------------------------------------------------------------------------------------------

    @Test
    void modelsAndZonesLookups() throws Exception {
        var models = get("/api/admin/models");
        assertEquals(200, models.statusCode());
        JsonArray m = Json.parse(models.body(), JsonArray.class);
        assertEquals(2, m.size());
        assertEquals("Segway", m.get(0).getAsJsonObject().get("producent").getAsString()); // ordered by producent
        assertEquals(40, m.get(0).getAsJsonObject().get("zasiegKm").getAsInt());

        var zones = get("/api/admin/zones");
        assertEquals(200, zones.statusCode());
        JsonArray z = Json.parse(zones.body(), JsonArray.class);
        assertEquals(2, z.size());
        assertEquals("Centrum", z.get(0).getAsJsonObject().get("nazwa").getAsString());
        assertEquals("parkowanie", z.get(0).getAsJsonObject().get("typ").getAsString());
        assertEquals(404, get("/api/admin/zones/1").statusCode());
        assertEquals(405, send("POST", "/api/admin/models", Map.of()).statusCode());
    }

    // ---- list ------------------------------------------------------------------------------------------------

    @Test
    void listShowsAllStatusesWithAdminFields() throws Exception {
        int reserved = scooter("zarezerwowana");
        int s = scooter("dostepna");
        ride(s, "anulowany");
        ride(s, "zakonczony");
        exec("UPDATE przejazdy SET rozpoczecie = '2025-03-04T10:00:00' WHERE hulajnoga_id = ? AND status = 'zakonczony'", s);
        exec("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, status, utworzono) VALUES (?, 'hamulec', 'wysoki', 'nowe', ?)", s, PAST);
        exec("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, status, utworzono) VALUES (?, 'opona', 'niski', 'rozwiazane', ?)", s, PAST);

        var res = get("/api/admin/scooters?q=T-" + s + "&liczba=100");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject item = json(res).getAsJsonArray("elementy").get(0).getAsJsonObject();
        assertEquals("SN-T" + s, item.get("numerSeryjny").getAsString());
        assertEquals("2024-01-01", item.get("dataZakupu").getAsString());
        assertEquals("2025-03-04T10:00:00", item.get("ostatniPrzejazd").getAsString());
        assertEquals(1, item.get("otwarteZgloszenia").getAsInt());
        assertEquals("Xiaomi", item.getAsJsonObject("model").get("producent").getAsString());

        assertTrue(codes(get("/api/admin/scooters?status=zarezerwowana&liczba=100")).contains("T-" + reserved));
        JsonObject none = json(get("/api/admin/scooters?q=T-" + reserved)).getAsJsonArray("elementy").get(0).getAsJsonObject();
        assertTrue(none.get("ostatniPrzejazd").isJsonNull());
        assertEquals(0, none.get("otwarteZgloszenia").getAsInt());
    }

    @Test
    void listFiltersAndSearchesByCodeOrSerial() throws Exception {
        int a = scooter("w_serwisie");
        exec("UPDATE hulajnogi SET numer_seryjny = 'ZZ-NEEDLE_%d', bateria = 5, strefa_id = 2, model_id = 2 WHERE id = ?".formatted(a), a);

        assertEquals(List.of("T-" + a), codes(get("/api/admin/scooters?q=needle_" + a))); // serial, any case, substring
        assertEquals(List.of("T-" + a), codes(get("/api/admin/scooters?q=-" + a))); // code substring
        assertEquals(List.of(), codes(get("/api/admin/scooters?q=NEEDLE%25")));          // % is literal
        assertTrue(codes(get("/api/admin/scooters?status=w_serwisie&strefa=2&model=2&bateriaDo=10&liczba=100")).contains("T-" + a));
        assertEquals(1, json(get("/api/admin/scooters?q=needle_" + a + "&strefa=2")).get("razem").getAsInt());
        assertEquals(0, json(get("/api/admin/scooters?q=needle_" + a + "&strefa=1")).get("razem").getAsInt());
        assertEquals(400, get("/api/admin/scooters?status=zepsuta").statusCode());
        assertEquals(400, get("/api/admin/scooters?q=" + "x".repeat(51)).statusCode());
    }

    // ---- create ----------------------------------------------------------------------------------------------

    @Test
    void createWithExplicitCodeReturns201AndLogsHistory() throws Exception {
        Map<String, Object> body = form(uniqueSerial());
        body.put("kodQr", "NEW-" + SEQ.incrementAndGet());
        var res = send("POST", "/api/admin/scooters", body);
        assertEquals(201, res.statusCode(), res.body());
        JsonObject created = json(res);
        assertEquals(body.get("kodQr"), created.get("kodQr").getAsString());
        String location = res.headers().firstValue("Location").orElseThrow();
        assertTrue(location.endsWith("/scootify/api/admin/scooters/" + created.get("id").getAsInt()), location);
        assertEquals("dostepna", created.get("status").getAsString());
        assertEquals(0, created.get("otwarteZgloszenia").getAsInt());
        assertTrue(created.get("ostatniPrzejazd").isJsonNull());
        assertEquals(created.get("id").getAsInt(), Json.parse(get("/api/admin/scooters/" + created.get("id").getAsInt()).body(), JsonObject.class).get("id").getAsInt());

        var history = json(get("/api/admin/scooters/" + created.get("id").getAsInt() + "/history"));
        assertEquals(1, history.get("razem").getAsInt());
        JsonObject entry = history.getAsJsonArray("elementy").get(0).getAsJsonObject();
        assertTrue(entry.get("zStatusu").isJsonNull());
        assertEquals("dostepna", entry.get("naStatus").getAsString());
        assertEquals("admin", entry.getAsJsonObject("zmienil").get("login").getAsString());
    }

    @Test
    void createGeneratesNextCodeFromHighestNumericSuffix() throws Exception {
        for (String code : List.of("SC-7000", "SC-ABC", "SC-12X99999", "sc-0003")) {
            exec("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc, numer_seryjny) "
                    + "VALUES (?, 1, 1, 50, 52, 21, ?)", code, "SN-" + code);
        }
        var first = send("POST", "/api/admin/scooters", form(uniqueSerial()));
        assertEquals(201, first.statusCode(), first.body());
        assertEquals("SC-7001", json(first).get("kodQr").getAsString());
        var second = send("POST", "/api/admin/scooters", form(uniqueSerial()));
        assertEquals("SC-7002", json(second).get("kodQr").getAsString());
    }

    @Test
    void createRejectsDuplicateCodeAndSerialWithField() throws Exception {
        int existing = scooter("dostepna");
        Map<String, Object> dupCode = form(uniqueSerial());
        dupCode.put("kodQr", "t-" + existing); // case-insensitive
        var res = send("POST", "/api/admin/scooters", dupCode);
        assertEquals(409, res.statusCode());
        assertEquals("KONFLIKT", kod(res));
        assertNotNull(pola(res).get("kodQr"));
        assertNull(pola(res).get("numerSeryjny"));

        var dupSerial = send("POST", "/api/admin/scooters", form("SN-T" + existing));
        assertEquals(409, dupSerial.statusCode());
        assertNotNull(pola(dupSerial).get("numerSeryjny"));
    }

    @Test
    void createValidatesFields() throws Exception {
        Map<String, Object> bad = new LinkedHashMap<>();
        bad.put("kodQr", "has space");
        bad.put("modelId", 1);
        bad.put("strefaId", null);
        bad.put("bateria", 101);
        bad.put("szerokosc", 91);
        bad.put("dataZakupu", "2999-01-01");
        bad.put("status", "w_uzyciu");
        var res = send("POST", "/api/admin/scooters", bad);
        assertEquals(400, res.statusCode());
        JsonObject pola = pola(res);
        for (String field : List.of("kodQr", "numerSeryjny", "dataZakupu", "strefaId", "bateria", "szerokosc", "dlugosc", "status")) {
            assertNotNull(pola.get(field), field);
        }

        Map<String, Object> unknownRefs = form(uniqueSerial());
        unknownRefs.put("modelId", 99);
        unknownRefs.put("strefaId", 99);
        var refs = send("POST", "/api/admin/scooters", unknownRefs);
        assertEquals(400, refs.statusCode());
        assertNotNull(pola(refs).get("modelId"));
        assertNotNull(pola(refs).get("strefaId"));

        Map<String, Object> badDate = form(uniqueSerial());
        badDate.put("dataZakupu", "01.05.2024");
        assertEquals(400, send("POST", "/api/admin/scooters", badDate).statusCode());
        assertEquals(400, call(admin, "POST", "/api/admin/scooters", "{nope").statusCode());
        assertEquals(405, send("POST", "/api/admin/scooters/5", form("x")).statusCode());
    }

    @Test
    void createMayStartInServiceOrCharging() throws Exception {
        Map<String, Object> body = form(uniqueSerial());
        body.put("status", "w_serwisie");
        var res = send("POST", "/api/admin/scooters", body);
        assertEquals(201, res.statusCode(), res.body());
        assertEquals("w_serwisie", json(res).get("status").getAsString());
    }

    // ---- update ----------------------------------------------------------------------------------------------

    @Test
    void updateChangesFieldsAndKeepsCodeWhenOmitted() throws Exception {
        int id = scooter("dostepna");
        Map<String, Object> body = form("SN-UPD-" + id);
        body.put("modelId", 2);
        body.put("strefaId", 2);
        body.put("bateria", 15);
        var res = send("PUT", "/api/admin/scooters/" + id, body);
        assertEquals(200, res.statusCode(), res.body());
        JsonObject updated = json(res);
        assertEquals("T-" + id, updated.get("kodQr").getAsString());
        assertEquals("SN-UPD-" + id, updated.get("numerSeryjny").getAsString());
        assertEquals(2, updated.getAsJsonObject("model").get("id").getAsInt());
        assertEquals(2, updated.getAsJsonObject("strefa").get("id").getAsInt());
        assertEquals(15, updated.get("bateria").getAsInt());

        // own code and serial are not "taken"; the status field may repeat the current one
        body.put("kodQr", "T-" + id);
        body.put("status", "dostepna");
        assertEquals(200, send("PUT", "/api/admin/scooters/" + id, body).statusCode());
    }

    @Test
    void updateRejectsClashesStatusChangesAndUnknownIds() throws Exception {
        int a = scooter("dostepna");
        int b = scooter("dostepna");
        Map<String, Object> body = form("SN-T" + a);
        assertEquals(409, send("PUT", "/api/admin/scooters/" + b, body).statusCode());

        Map<String, Object> withStatus = form("SN-T" + b);
        withStatus.put("status", "w_serwisie");
        var res = send("PUT", "/api/admin/scooters/" + b, withStatus);
        assertEquals(400, res.statusCode());
        assertNotNull(pola(res).get("status"));
        assertEquals("dostepna", scalar("SELECT status FROM hulajnogi WHERE id = ?", b));

        assertEquals(404, send("PUT", "/api/admin/scooters/999999", form("S")).statusCode());
        assertEquals(404, send("PUT", "/api/admin/scooters/abc", form("S")).statusCode());
        assertEquals(405, send("PUT", "/api/admin/scooters", form("S")).statusCode());
    }

    // ---- delete ----------------------------------------------------------------------------------------------

    @Test
    void deleteRemovesScooterAndItsHistory() throws Exception {
        var created = send("POST", "/api/admin/scooters", form(uniqueSerial()));
        int id = json(created).get("id").getAsInt();
        assertEquals("1", scalar("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ?", id));
        var res = send("DELETE", "/api/admin/scooters/" + id, null);
        assertEquals(204, res.statusCode());
        assertEquals(404, get("/api/admin/scooters/" + id).statusCode());
        assertEquals("0", scalar("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ?", id));
        assertEquals(404, send("DELETE", "/api/admin/scooters/" + id, null).statusCode());
    }

    @Test
    void deleteIsRefusedWhenInUseOrWithRideHistory() throws Exception {
        int inUse = scooter("w_uzyciu");
        var busy = send("DELETE", "/api/admin/scooters/" + inUse, null);
        assertEquals(409, busy.statusCode());
        assertEquals("KONFLIKT", kod(busy));

        int active = scooter("dostepna");
        ride(active, "aktywny");
        assertEquals(409, send("DELETE", "/api/admin/scooters/" + active, null).statusCode());

        int past = scooter("dostepna");
        ride(past, "zakonczony");
        var res = send("DELETE", "/api/admin/scooters/" + past, null);
        assertEquals(409, res.statusCode());
        assertEquals("Hulajnoga ma historię przejazdów – zmień status na W serwisie zamiast usuwać.",
                json(res).getAsJsonObject("blad").get("komunikat").getAsString());
        assertEquals(200, get("/api/admin/scooters/" + past).statusCode());
    }

    @Test
    void deleteIsRefusedWhenReportsReferenceTheScooter() throws Exception {
        int id = scooter("dostepna");
        exec("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, status, utworzono) VALUES (?, 'hamulec', 'niski', 'nowe', ?)", id, PAST);
        exec("INSERT INTO historia_statusow (encja, encja_id, na_status, zmieniono) VALUES ('hulajnoga', ?, 'dostepna', ?)", id, PAST);
        assertEquals(409, send("DELETE", "/api/admin/scooters/" + id, null).statusCode());
        // the failed delete rolled back, history included
        assertEquals("1", scalar("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ?", id));
    }

    // ---- status change ---------------------------------------------------------------------------------------

    static Stream<org.junit.jupiter.params.provider.Arguments> transitionMatrix() {
        List<org.junit.jupiter.params.provider.Arguments> all = new ArrayList<>();
        for (String from : STATUSES) {
            for (String to : STATUSES) {
                // The state machine allows more than an admin may do by hand: w_uzyciu / zarezerwowana need a user.
                boolean manual = StatusTransitions.isAllowed(from, to) && !to.equals("w_uzyciu") && !to.equals("zarezerwowana");
                all.add(org.junit.jupiter.params.provider.Arguments.of(from, to, manual ? 200 : 409));
            }
        }
        return all.stream();
    }

    @ParameterizedTest(name = "{0} -> {1} = {2}")
    @MethodSource("transitionMatrix")
    void statusTransitionMatrix(String from, String to, int expected) throws Exception {
        int id = scooter(from);
        var res = send("PATCH", "/api/admin/scooters/" + id + "/status", Map.of("status", to));
        assertEquals(expected, res.statusCode(), res.body());
        if (expected == 200) {
            assertEquals(to, json(res).get("status").getAsString());
            assertEquals(to, scalar("SELECT status FROM hulajnogi WHERE id = ?", id));
            assertEquals("1", scalar("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ?", id));
        } else {
            assertEquals("KONFLIKT", kod(res));
            assertEquals(from, scalar("SELECT status FROM hulajnogi WHERE id = ?", id));
            assertEquals("0", scalar("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ?", id));
        }
    }

    @Test
    void statusChangeWritesHistoryReadableNewestFirst() throws Exception {
        int id = scooter("dostepna");
        assertEquals(200, send("PATCH", "/api/admin/scooters/" + id + "/status",
                Map.of("status", "w_serwisie", "notatka", "  Wymiana hamulca  ")).statusCode());
        assertEquals(200, send("PATCH", "/api/admin/scooters/" + id + "/status", Map.of("status", "do_naladowania")).statusCode());
        exec("UPDATE historia_statusow SET zmieniono = '2030-01-01T10:00:00' WHERE encja_id = ? AND na_status = 'w_serwisie'", id);
        exec("UPDATE historia_statusow SET zmieniono = '2030-01-01T11:00:00' WHERE encja_id = ? AND na_status = 'do_naladowania'", id);

        var res = get("/api/admin/scooters/" + id + "/history");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject page = json(res);
        assertEquals(2, page.get("razem").getAsInt());
        JsonArray items = page.getAsJsonArray("elementy");
        JsonObject newest = items.get(0).getAsJsonObject();
        assertEquals("w_serwisie", newest.get("zStatusu").getAsString());
        assertEquals("do_naladowania", newest.get("naStatus").getAsString());
        assertTrue(newest.get("notatka").isJsonNull());
        assertEquals(adminId, newest.getAsJsonObject("zmienil").get("id").getAsInt());
        assertEquals("admin", newest.getAsJsonObject("zmienil").get("login").getAsString());
        JsonObject oldest = items.get(1).getAsJsonObject();
        assertEquals("dostepna", oldest.get("zStatusu").getAsString());
        assertEquals("Wymiana hamulca", oldest.get("notatka").getAsString());
        assertEquals("2030-01-01T10:00:00", oldest.get("zmieniono").getAsString());

        assertEquals(1, json(get("/api/admin/scooters/" + id + "/history?liczba=1&strona=2")).getAsJsonArray("elementy").size());
        assertEquals(404, get("/api/admin/scooters/999999/history").statusCode());
        assertEquals(404, get("/api/admin/scooters/" + id + "/nope").statusCode());
    }

    @Test
    void statusChangeValidatesInput() throws Exception {
        int id = scooter("dostepna");
        String path = "/api/admin/scooters/" + id + "/status";
        assertEquals(400, send("PATCH", path, Map.of("status", "zepsuta")).statusCode());
        assertEquals(400, send("PATCH", path, Map.of("notatka", "brak statusu")).statusCode());
        assertEquals(400, send("PATCH", path, Map.of("status", "w_serwisie", "notatka", "x".repeat(501))).statusCode());
        assertEquals(404, send("PATCH", "/api/admin/scooters/999999/status", Map.of("status", "w_serwisie")).statusCode());
        assertEquals(404, send("PATCH", "/api/admin/scooters/" + id + "/other", Map.of("status", "w_serwisie")).statusCode());
        assertEquals(405, send("PATCH", "/api/admin/scooters", Map.of("status", "w_serwisie")).statusCode());
        assertEquals("dostepna", scalar("SELECT status FROM hulajnogi WHERE id = ?", id));
    }

    @Test
    void scooterWithActiveRideCannotBeMovedByHand() throws Exception {
        int id = scooter("w_uzyciu");
        ride(id, "aktywny");
        var res = send("PATCH", "/api/admin/scooters/" + id + "/status", Map.of("status", "dostepna"));
        assertEquals(409, res.statusCode());
        assertEquals("w_uzyciu", scalar("SELECT status FROM hulajnogi WHERE id = ?", id));
    }

    @Test
    void expiredReservationCountsAsAvailableAndReleasesTheReservation() throws Exception {
        int id = scooter("zarezerwowana");
        exec("UPDATE hulajnogi SET zarezerwowana_do = ? WHERE id = ?", PAST, id);
        var res = send("PATCH", "/api/admin/scooters/" + id + "/status", Map.of("status", "w_serwisie"));
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("dostepna>w_serwisie", scalar("SELECT z_statusu || '>' || na_status FROM historia_statusow WHERE encja_id = ?", id));
        assertNull(scalar("SELECT zarezerwowana_do FROM hulajnogi WHERE id = ?", id));
    }

    @Test
    void leavingAReservationClearsIt() throws Exception {
        int id = scooter("zarezerwowana");
        var res = send("PATCH", "/api/admin/scooters/" + id + "/status", Map.of("status", "dostepna", "notatka", "Anulowane przez admina"));
        assertEquals(200, res.statusCode(), res.body());
        assertNull(scalar("SELECT zarezerwowana_do FROM hulajnogi WHERE id = ?", id));
        assertEquals("zarezerwowana>dostepna", scalar("SELECT z_statusu || '>' || na_status FROM historia_statusow WHERE encja_id = ?", id));
    }
}
