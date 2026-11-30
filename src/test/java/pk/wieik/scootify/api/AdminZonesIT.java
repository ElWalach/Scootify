package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.auth.PasswordUtil;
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
import java.sql.ResultSet;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /api/admin/zones: lookup, CRUD, polygon and name rules, delete guards, access rules; public /api/zones visibility. */
class AdminZonesIT {
    private static final String PASSWORD = "correct-horse-battery";

    private static TestDatabase db;
    private static TestServer server;
    private static HttpClient admin;
    private static HttpClient anonymous;
    private static HttpClient klient;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        new UserRepository().createUser("klient", PASSWORD, 0);
        exec("INSERT INTO uzytkownicy (login, haslo, uprawnienia) VALUES (?, ?, 2)", "admin",
                PasswordUtil.hashPassword(PASSWORD));
        exec("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        exec("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', ?)", TRIANGLE_JSON);
        exec("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (2, 'Dworzec', 'popyt', NULL)");
        server = TestServer.start();
        admin = login("admin");
        klient = login("klient");
        anonymous = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    private static final String TRIANGLE_JSON = "[[51.1,17.03],[51.2,17.04],[51.15,17.1]]";

    // ---- helpers ---------------------------------------------------------------------------------------------

    private static HttpClient login(String login) throws Exception {
        HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        var res = call(http, "POST", "/api/auth/login", Json.toJson(Map.of("login", login, "haslo", PASSWORD)), true);
        assertEquals(200, res.statusCode(), res.body());
        return http;
    }

    private static HttpResponse<String> call(HttpClient client, String method, String path, String json, boolean csrf)
            throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path)).header("Content-Type", "application/json");
        if (csrf) b.header("X-Requested-With", "XMLHttpRequest");
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> send(String method, String path, Object body) throws Exception {
        return call(admin, method, path, body == null ? null : Json.toJson(body), true);
    }

    private static HttpResponse<String> sendRaw(String method, String path, String json) throws Exception {
        return call(admin, method, path, json, true);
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

    private static Map<String, Object> zone(String nazwa, String typ, List<double[]> wielokat) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nazwa", nazwa);
        m.put("typ", typ);
        m.put("wielokat", wielokat);
        return m;
    }

    private static List<double[]> triangle() {
        return new ArrayList<>(List.of(new double[] {51.1, 17.03}, new double[] {51.2, 17.04},
                new double[] {51.15, 17.1}));
    }

    private static JsonObject byId(JsonArray items, int id) {
        for (var e : items) if (e.getAsJsonObject().get("id").getAsInt() == id) return e.getAsJsonObject();
        return null;
    }

    private static int idOf(HttpResponse<String> created) {
        assertEquals(201, created.statusCode(), created.body());
        return json(created).get("id").getAsInt();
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
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static JsonArray publicZones() throws Exception {
        var res = anonymous.send(HttpRequest.newBuilder(server.uri("/api/zones")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode());
        return Json.parse(res.body(), JsonArray.class);
    }

    // ---- lookup (existing contract, extended) ----------------------------------------------------------------

    @Test
    void lookupKeepsIdNazwaTypAndAddsPolygonAndCount() throws Exception {
        var res = send("GET", "/api/admin/zones", null);
        assertEquals(200, res.statusCode());
        JsonArray zones = Json.parse(res.body(), JsonArray.class);
        String previous = "";
        for (var e : zones) { // ordered by name
            String name = e.getAsJsonObject().get("nazwa").getAsString();
            assertTrue(name.compareTo(previous) >= 0, "sorted by nazwa");
            previous = name;
        }
        JsonObject centrum = byId(zones, 1);
        assertEquals("Centrum", centrum.get("nazwa").getAsString());
        assertEquals("parkowanie", centrum.get("typ").getAsString());
        assertEquals(3, centrum.getAsJsonArray("wielokat").size());
        assertTrue(centrum.get("liczbaHulajnog").getAsInt() >= 0);
        assertTrue(byId(zones, 2).get("wielokat").getAsJsonArray().isEmpty(), "null polygon → empty array");
        assertEquals(404, send("GET", "/api/admin/zones/1", null).statusCode());
    }

    // ---- CRUD and public visibility --------------------------------------------------------------------------

    @Test
    void createUpdateAndNewZoneIsVisibleInPublicList() throws Exception {
        var created = send("POST", "/api/admin/zones", zone("Rynek Nowy", "obszar", triangle()));
        assertEquals(201, created.statusCode(), created.body());
        int id = json(created).get("id").getAsInt();
        assertEquals("Rynek Nowy", json(created).get("nazwa").getAsString());
        assertEquals("obszar", json(created).get("typ").getAsString());
        assertEquals(3, json(created).getAsJsonArray("wielokat").size());
        assertEquals(0, json(created).get("liczbaHulajnog").getAsInt());

        JsonObject visible = byId(publicZones(), id);
        assertNotNull(visible, "new zone appears in public GET /api/zones");
        assertEquals("Rynek Nowy", visible.get("nazwa").getAsString());
        assertEquals(3, visible.getAsJsonArray("wielokat").size());

        var put = send("PUT", "/api/admin/zones/" + id, zone("Rynek Nowy 2", "popyt", List.of(
                new double[] {50.0, 19.0}, new double[] {50.5, 19.5}, new double[] {50.0, 20.0},
                new double[] {49.8, 19.6})));
        assertEquals(200, put.statusCode(), put.body());
        assertEquals("popyt", json(put).get("typ").getAsString());
        assertEquals(4, json(put).getAsJsonArray("wielokat").size());

        JsonObject after = byId(publicZones(), id);
        assertEquals("Rynek Nowy 2", after.get("nazwa").getAsString());
        assertEquals("popyt", after.get("typ").getAsString());
        assertEquals(4, after.getAsJsonArray("wielokat").size());
    }

    @Test
    void nameAndTypeRules() throws Exception {
        assertTrue(pola(send("POST", "/api/admin/zones", zone("   ", "obszar", triangle()))).has("nazwa"));
        assertTrue(pola(send("POST", "/api/admin/zones", zone("x".repeat(101), "obszar", triangle()))).has("nazwa"));
        assertTrue(pola(send("POST", "/api/admin/zones", zone("Zły typ", "rynek", triangle()))).has("typ"));

        var duplicate = send("POST", "/api/admin/zones", zone("Centrum", "parkowanie", triangle()));
        assertEquals(409, duplicate.statusCode(), duplicate.body());
        assertEquals("KONFLIKT", kod(duplicate));
        assertTrue(pola(duplicate).has("nazwa"));

        int other = idOf(send("POST", "/api/admin/zones", zone("Park Miejski", "parkowanie", triangle())));
        assertEquals(409, send("PUT", "/api/admin/zones/" + other, zone("Centrum", "parkowanie", triangle()))
                .statusCode(), "rename to a taken name");
        assertEquals(200, send("PUT", "/api/admin/zones/" + other, zone("Park Miejski", "obszar", triangle()))
                .statusCode(), "keeping its own name is fine");
        assertEquals(404, send("PUT", "/api/admin/zones/999999", zone("Brak", "obszar", triangle())).statusCode());
    }

    @Test
    void polygonRules() throws Exception {
        List<double[]> two = List.of(new double[] {51.1, 17.03}, new double[] {51.2, 17.04});
        assertTrue(pola(send("POST", "/api/admin/zones", zone("Dwa punkty", "obszar", two))).has("wielokat"));

        List<double[]> many = new ArrayList<>();
        for (int i = 0; i < 201; i++) many.add(new double[] {50 + i * 0.001, 17 + i * 0.001});
        assertTrue(pola(send("POST", "/api/admin/zones", zone("Za dużo", "obszar", many))).has("wielokat"));

        List<double[]> badLat = List.of(new double[] {91, 17}, new double[] {51.2, 17.04}, new double[] {51.15, 17.1});
        assertTrue(pola(send("POST", "/api/admin/zones", zone("Szerokość", "obszar", badLat))).has("wielokat"));

        List<double[]> badLng = List.of(new double[] {51, 181}, new double[] {51.2, 17.04}, new double[] {51.15, 17.1});
        assertTrue(pola(send("POST", "/api/admin/zones", zone("Długość", "obszar", badLng))).has("wielokat"));

        List<double[]> samePoint = List.of(new double[] {51, 17}, new double[] {51, 17}, new double[] {51, 17});
        assertTrue(pola(send("POST", "/api/admin/zones", zone("Jeden punkt", "obszar", samePoint))).has("wielokat"));

        List<double[]> line = List.of(new double[] {51, 17}, new double[] {52, 18}, new double[] {53, 19});
        var degenerate = send("POST", "/api/admin/zones", zone("Linia", "obszar", line));
        assertEquals(400, degenerate.statusCode(), degenerate.body());
        assertTrue(pola(degenerate).has("wielokat"));

        assertEquals(400, sendRaw("POST", "/api/admin/zones",
                "{\"nazwa\":\"Tekst\",\"typ\":\"obszar\",\"wielokat\":\"[[1,2]]\"}").statusCode());
        assertTrue(pola(sendRaw("POST", "/api/admin/zones",
                "{\"nazwa\":\"Tekst\",\"typ\":\"obszar\",\"wielokat\":[[\"a\",2],[1,2],[3,4]]}")).has("wielokat"));
        assertTrue(pola(sendRaw("POST", "/api/admin/zones",
                "{\"nazwa\":\"Trzy\",\"typ\":\"obszar\",\"wielokat\":[[1,2,3],[1,2],[3,4]]}")).has("wielokat"));
        assertTrue(pola(send("POST", "/api/admin/zones", zone("Brak", "obszar", null))).has("wielokat"));
        assertTrue(pola(sendRaw("POST", "/api/admin/zones", "{\"nazwa\":5,\"typ\":\"obszar\"}")).has("nazwa"));
    }

    // ---- delete ----------------------------------------------------------------------------------------------

    @Test
    void deleteIsRefusedWhileScootersOrServiceTasksReferTheZone() throws Exception {
        int withScooter = idOf(send("POST", "/api/admin/zones", zone("Z hulajnogą", "parkowanie", triangle())));
        exec("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc, "
                + "numer_seryjny, data_zakupu) VALUES ('ZONE-1', 1, ?, 80, 'dostepna', 51.1, 17.0, 'SN-Z1', '2024-01-01')",
                withScooter);
        var refused = send("DELETE", "/api/admin/zones/" + withScooter, null);
        assertEquals(409, refused.statusCode(), refused.body());
        assertEquals("KONFLIKT", kod(refused));

        int withTask = idOf(send("POST", "/api/admin/zones", zone("Z zadaniem", "parkowanie", triangle())));
        exec("INSERT INTO zadania_serwisowe (typ, priorytet, status, utworzono, strefa_docelowa_id) "
                + "VALUES ('relokacja', 'niski', 'wykonane', '2026-01-01T10:00:00', ?)", withTask);
        assertEquals(409, send("DELETE", "/api/admin/zones/" + withTask, null).statusCode(),
                "service task target counts, whatever its status");

        int free = idOf(send("POST", "/api/admin/zones", zone("Wolna", "obszar", triangle())));
        var deleted = send("DELETE", "/api/admin/zones/" + free, null);
        assertEquals(204, deleted.statusCode(), deleted.body());
        assertTrue(byId(publicZones(), free) == null, "deleted zone is gone from the public list");
        assertEquals(404, send("DELETE", "/api/admin/zones/" + free, null).statusCode());
        assertEquals(404, send("DELETE", "/api/admin/zones/abc", null).statusCode());
        assertEquals("0", scalar("SELECT COUNT(*) FROM strefy WHERE id = ?", free));
    }

    // ---- access ----------------------------------------------------------------------------------------------

    @Test
    void administratorOnlyWithCsrfHeader() throws Exception {
        String body = Json.toJson(zone("Anonim", "obszar", triangle()));
        assertEquals(401, call(anonymous, "GET", "/api/admin/zones", null, true).statusCode());
        assertEquals(403, call(klient, "GET", "/api/admin/zones", null, true).statusCode());
        assertEquals(401, call(anonymous, "POST", "/api/admin/zones", body, true).statusCode());
        assertEquals(403, call(klient, "POST", "/api/admin/zones", body, true).statusCode());
        assertEquals(403, call(klient, "PUT", "/api/admin/zones/1", body, true).statusCode());
        assertEquals(403, call(klient, "DELETE", "/api/admin/zones/1", null, true).statusCode());
        assertEquals(401, call(anonymous, "DELETE", "/api/admin/zones/1", null, true).statusCode());

        var noCsrf = call(admin, "POST", "/api/admin/zones", body, false);
        assertEquals(403, noCsrf.statusCode());
        assertEquals("BRAK_UPRAWNIEN", kod(noCsrf));
        assertEquals(403, call(admin, "DELETE", "/api/admin/zones/1", null, false).statusCode());
        assertEquals(403, call(admin, "PUT", "/api/admin/zones/1", body, false).statusCode());
        assertEquals("0", scalar("SELECT COUNT(*) FROM strefy WHERE nazwa = 'Anonim'"), "refused writes change nothing");
    }
}
