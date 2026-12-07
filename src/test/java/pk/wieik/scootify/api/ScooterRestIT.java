package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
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
import java.sql.Statement;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code /api/hulajnogi}: the course's REST example (GET list/one, POST 201 + Location, PUT) for scooters. */
class ScooterRestIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static TestDatabase db;
    private static TestServer server;
    private static HttpClient klient;
    private static HttpClient serwisant;
    private static HttpClient anonymous;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        UserRepository users = new UserRepository();
        users.createUser("klient", PASSWORD, 0);
        users.createUser("serwisant", PASSWORD, 1);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES (1, 'HUL-001', 1, 1, 80, 'dostepna', 52.2297, 21.0122)");
        }
        server = TestServer.start();
        klient = login("klient");
        serwisant = login("serwisant");
        anonymous = newClient();
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    private static HttpClient newClient() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
    }

    private static HttpClient login(String login) throws Exception {
        HttpClient client = newClient();
        var res = call(client, "POST", "/api/auth/login", "application/json",
                Json.toJson(Map.of("login", login, "haslo", PASSWORD)), true);
        assertEquals(200, res.statusCode(), res.body());
        return client;
    }

    private static HttpResponse<String> call(HttpClient client, String method, String path, String contentType,
                                             String body, boolean csrf) throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path));
        if (contentType != null) b.header("Content-Type", contentType);
        if (csrf) b.header("X-Requested-With", "XMLHttpRequest");
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static Map<String, Object> valid() {
        return Map.of("kodQr", "NOWA-01", "modelId", 1, "strefaId", 1, "bateria", 90,
                "szerokosc", 52.1, "dlugosc", 21.0);
    }

    private static HttpResponse<String> post(HttpClient client, Map<String, Object> body) throws Exception {
        return call(client, "POST", "/api/hulajnogi", "application/json", Json.toJson(body), true);
    }

    private static JsonObject error(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class).getAsJsonObject("blad");
    }

    @Test
    void listIsPublicAndReturnsArray() throws Exception {
        var res = call(anonymous, "GET", "/api/hulajnogi", null, null, false);
        assertEquals(200, res.statusCode(), res.body());
        JsonArray list = Json.parse(res.body(), JsonArray.class);
        JsonObject first = list.get(0).getAsJsonObject();
        assertEquals(1, first.get("id").getAsInt(), "rows are ordered by id");
        assertEquals("Xiaomi Mi 4", first.get("model").getAsString());
        assertEquals("Centrum", first.get("strefa").getAsString());
        assertEquals("dostepna", first.get("status").getAsString());
    }

    @Test
    void getOneReturnsObjectAndUnknownIs404() throws Exception {
        var one = call(anonymous, "GET", "/api/hulajnogi/1", null, null, false);
        assertEquals(200, one.statusCode());
        assertEquals("Centrum", Json.parse(one.body(), JsonObject.class).get("strefa").getAsString());

        var missing = call(anonymous, "GET", "/api/hulajnogi/999999", null, null, false);
        assertEquals(404, missing.statusCode());
        assertEquals("Nie znaleziono hulajnogi.", error(missing).get("komunikat").getAsString());
    }

    @Test
    void badIdIs400() throws Exception {
        assertEquals(400, call(anonymous, "GET", "/api/hulajnogi/abc", null, null, false).statusCode());
        assertEquals(400, call(anonymous, "GET", "/api/hulajnogi/0", null, null, false).statusCode());
    }

    @Test
    void postWithoutSessionIs401() throws Exception {
        var res = post(anonymous, Map.<String, Object>of("kodQr", "X-1"));
        assertEquals(401, res.statusCode());
        assertEquals("NIEZALOGOWANY", error(res).get("kod").getAsString());
    }

    @Test
    void postAsKlientIs403() throws Exception {
        var res = post(klient, valid());
        assertEquals(403, res.statusCode());
        assertEquals("Operacja wymaga uprawnień serwisanta lub administratora.",
                error(res).get("komunikat").getAsString());
    }

    @Test
    void postAsSerwisantCreates201WithLocation() throws Exception {
        var res = post(serwisant, valid());
        assertEquals(201, res.statusCode(), res.body());
        JsonObject created = Json.parse(res.body(), JsonObject.class);
        int id = created.get("id").getAsInt();
        assertTrue(res.headers().firstValue("Location").orElseThrow().endsWith("/scootify/api/hulajnogi/" + id));
        assertEquals("dostepna", created.get("status").getAsString(), "status comes from the DB default");
        assertEquals("Xiaomi Mi 4", created.get("model").getAsString());

        var readBack = call(anonymous, "GET", "/api/hulajnogi/" + id, null, null, false);
        assertEquals(200, readBack.statusCode());
        assertEquals("NOWA-01", Json.parse(readBack.body(), JsonObject.class).get("kodQr").getAsString());
    }

    @Test
    void putUpdatesRowAndKeepsStatus() throws Exception {
        var res = call(serwisant, "PUT", "/api/hulajnogi/1", "application/json", Json.toJson(Map.of(
                "kodQr", "HUL-001-B", "modelId", 1, "strefaId", 1, "bateria", 55,
                "szerokosc", 52.0, "dlugosc", 21.0)), true);
        assertEquals(200, res.statusCode(), res.body());
        JsonObject updated = Json.parse(res.body(), JsonObject.class);
        assertEquals("HUL-001-B", updated.get("kodQr").getAsString());
        assertEquals(55, updated.get("bateria").getAsInt());
        assertEquals("dostepna", updated.get("status").getAsString());
    }

    @Test
    void putUnknownIs404() throws Exception {
        var res = call(serwisant, "PUT", "/api/hulajnogi/999999", "application/json", Json.toJson(valid()), true);
        assertEquals(404, res.statusCode());
    }

    @Test
    void putWithoutIdIs400() throws Exception {
        var res = call(serwisant, "PUT", "/api/hulajnogi", "application/json", Json.toJson(valid()), true);
        assertEquals(400, res.statusCode());
        assertEquals("PUT wymaga ID w adresie /api/hulajnogi/ID.", error(res).get("komunikat").getAsString());
    }

    @Test
    void invalidValuesAreListedPerField() throws Exception {
        Map<String, Object> body = new java.util.HashMap<>(valid());
        body.put("bateria", 150);
        body.put("kodQr", "zla kreska/");
        var res = post(serwisant, body);
        assertEquals(400, res.statusCode());
        JsonObject pola = error(res).getAsJsonObject("pola");
        assertTrue(pola.has("bateria") && pola.has("kodQr"), res.body());
    }

    @Test
    void wrongKeysAreRejected() throws Exception {
        Map<String, Object> extra = new java.util.HashMap<>(valid());
        extra.put("status", "w_uzyciu");
        var res = post(serwisant, extra);
        assertEquals(400, res.statusCode());
        assertTrue(error(res).getAsJsonObject("pola").has("status"));

        Map<String, Object> missing = new java.util.HashMap<>(valid());
        missing.remove("dlugosc");
        res = post(serwisant, missing);
        assertEquals(400, res.statusCode());
        assertTrue(error(res).getAsJsonObject("pola").has("dlugosc"));
    }

    @Test
    void textPlainIs415() throws Exception {
        var res = call(serwisant, "POST", "/api/hulajnogi", "text/plain", Json.toJson(valid()), true);
        assertEquals(415, res.statusCode());
        assertEquals("NIEOBSLUGIWANY_TYP", error(res).get("kod").getAsString());
    }

    @Test
    void unknownModelIs400() throws Exception {
        Map<String, Object> body = new java.util.HashMap<>(valid());
        body.put("modelId", 999);
        var res = post(serwisant, body);
        assertEquals(400, res.statusCode());
        assertEquals("Sprawdź modelId, strefaId i unikalność kodQr.", error(res).get("komunikat").getAsString());
    }
}
