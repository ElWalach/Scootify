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
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** /api/admin/pricing: CRUD, field rules, featured exclusivity, last minute tariff, type change, access rules. */
class AdminPricingIT {
    private static final String PASSWORD = "correct-horse-battery";

    private static TestDatabase db;
    private static TestServer server;
    private static HttpClient admin;
    private static HttpClient anonymous;
    private static HttpClient klient;
    private static int klientId;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        new UserRepository().createUser("klient", PASSWORD, 0);
        exec("INSERT INTO uzytkownicy (login, haslo, uprawnienia) VALUES (?, ?, 2)", "admin",
                PasswordUtil.hashPassword(PASSWORD));
        server = TestServer.start();
        admin = login("admin");
        klient = login("klient");
        anonymous = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        klientId = Integer.parseInt(scalar("SELECT id FROM uzytkownicy WHERE login = 'klient'"));
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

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

    private static Map<String, Object> minutowy(String nazwa) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nazwa", nazwa);
        m.put("typ", "minutowy");
        m.put("cena", 0.59);
        m.put("oplataOdblokowanie", 2.99);
        return m;
    }

    private static Map<String, Object> pakiet(String nazwa, int minuty, int dni) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nazwa", nazwa);
        m.put("typ", "pakiet");
        m.put("cena", 25);
        m.put("minuty", minuty);
        m.put("waznoscDni", dni);
        return m;
    }

    private static Map<String, Object> abonament(String nazwa, int dni) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("nazwa", nazwa);
        m.put("typ", "abonament");
        m.put("cena", 99);
        m.put("waznoscDni", dni);
        return m;
    }

    private static JsonObject byId(JsonArray items, int id) {
        for (var e : items) if (e.getAsJsonObject().get("id").getAsInt() == id) return e.getAsJsonObject();
        return null;
    }

    private static JsonArray adminList() throws Exception {
        var res = admin.send(HttpRequest.newBuilder(server.uri("/api/admin/pricing")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), res.body());
        return Json.parse(res.body(), JsonArray.class);
    }

    private static int idOf(HttpResponse<String> created) {
        assertEquals(201, created.statusCode(), created.body());
        return json(created).get("id").getAsInt();
    }

    /** Deactivates every existing minute tariff so a test controls the set of active ones. */
    private static void deactivateMinuteTariffs() throws Exception {
        exec("UPDATE cennik SET aktywny = 0 WHERE typ = 'minutowy'");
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

    // ---- CRUD ------------------------------------------------------------------------------------------------

    @Test
    void createListUpdateAndPatchRoundTrip() throws Exception {
        var created = send("POST", "/api/admin/pricing", minutowy("Na minutę"));
        assertEquals(201, created.statusCode(), created.body());
        JsonObject body = json(created);
        int id = body.get("id").getAsInt();
        assertEquals("Na minutę", body.get("nazwa").getAsString());
        assertEquals("minutowy", body.get("typ").getAsString());
        assertEquals(0.59, body.get("cena").getAsDouble());
        assertEquals(2.99, body.get("oplataOdblokowanie").getAsDouble());
        assertTrue(body.get("minuty").isJsonNull());
        assertTrue(body.get("waznoscDni").isJsonNull());
        assertTrue(body.get("opis").isJsonNull());
        assertEquals(0, body.getAsJsonArray("cechy").size());
        assertFalse(body.get("wyrozniony").getAsBoolean());
        assertTrue(body.get("aktywny").getAsBoolean());
        assertEquals(0, body.get("kolejnosc").getAsInt());

        JsonObject listed = byId(adminList(), id);
        assertTrue(listed != null, "admin list contains the new entry");

        Map<String, Object> update = minutowy("Na minutę PLUS");
        update.put("cena", 0.79);
        update.put("opis", "  Płacisz za minuty  ");
        update.put("cechy", new String[] {"Bez zobowiązań", "  Rozliczenie co minutę "});
        update.put("kolejnosc", 3);
        var put = send("PUT", "/api/admin/pricing/" + id, update);
        assertEquals(200, put.statusCode(), put.body());
        assertEquals("Na minutę PLUS", json(put).get("nazwa").getAsString());
        assertEquals(0.79, json(put).get("cena").getAsDouble());
        assertEquals("Płacisz za minuty", json(put).get("opis").getAsString(), "text is trimmed");
        assertEquals(2, json(put).getAsJsonArray("cechy").size());
        assertEquals(3, json(put).get("kolejnosc").getAsInt());

        // PATCH on a non-minute entry: the minute tariff above is the only active one and must stay.
        int other = idOf(send("POST", "/api/admin/pricing", abonament("Abonament", 30)));
        var patched = send("PATCH", "/api/admin/pricing/" + other, Map.of("aktywny", false));
        assertEquals(200, patched.statusCode(), patched.body());
        assertFalse(json(patched).get("aktywny").getAsBoolean());
        assertEquals(99, json(patched).get("cena").getAsDouble(), "PATCH changes only aktywny");
    }

    @Test
    void adminListIncludesInactiveButPublicPricingDoesNot() throws Exception {
        Map<String, Object> m = abonament("Ukryty abonament", 30);
        m.put("aktywny", false);
        int ukryty = idOf(send("POST", "/api/admin/pricing", m));

        assertTrue(byId(adminList(), ukryty) != null, "admin sees inactive entries");
        assertEquals(404, send("GET", "/api/admin/pricing/" + ukryty, null).statusCode(), "no detail route");

        var publicList = Json.parse(anonymous.send(HttpRequest.newBuilder(server.uri("/api/pricing")).GET().build(),
                HttpResponse.BodyHandlers.ofString()).body(), JsonArray.class);
        assertTrue(byId(publicList, ukryty) == null, "public list hides inactive entries");
    }

    @Test
    void packageAndSubscriptionFieldRules() throws Exception {
        Map<String, Object> noMinutes = pakiet("Pakiet bez minut", 60, 30);
        noMinutes.remove("minuty");
        assertEquals(400, send("POST", "/api/admin/pricing", noMinutes).statusCode());
        assertTrue(pola(send("POST", "/api/admin/pricing", noMinutes)).has("minuty"));

        Map<String, Object> noValidity = pakiet("Pakiet bez ważności", 60, 30);
        noValidity.remove("waznoscDni");
        assertTrue(pola(send("POST", "/api/admin/pricing", noValidity)).has("waznoscDni"));

        assertTrue(pola(send("POST", "/api/admin/pricing", pakiet("Zero", 0, 30))).has("minuty"));
        assertTrue(pola(send("POST", "/api/admin/pricing", pakiet("Dużo", 100_001, 30))).has("minuty"));

        Map<String, Object> abonamentZMinutami = abonament("Abonament z minutami", 30);
        abonamentZMinutami.put("minuty", 60);
        assertTrue(pola(send("POST", "/api/admin/pricing", abonamentZMinutami)).has("minuty"),
                "minuty does not apply to abonament");

        Map<String, Object> minutowyZWaznoscia = minutowy("Minutowy z ważnością");
        minutowyZWaznoscia.put("waznoscDni", 30);
        assertTrue(pola(send("POST", "/api/admin/pricing", minutowyZWaznoscia)).has("waznoscDni"),
                "waznoscDni does not apply to minutowy");

        assertTrue(pola(send("POST", "/api/admin/pricing", abonament("Bez ważności", 0))).has("waznoscDni"));

        assertEquals(201, send("POST", "/api/admin/pricing", pakiet("Pakiet 60", 60, 30)).statusCode());
        assertEquals(201, send("POST", "/api/admin/pricing", abonament("Abonament", 30)).statusCode());
    }

    @Test
    void moneyTypeAndTextValidation() throws Exception {
        Map<String, Object> negative = minutowy("Ujemna");
        negative.put("cena", -0.5);
        assertTrue(pola(send("POST", "/api/admin/pricing", negative)).has("cena"));

        Map<String, Object> decimals = minutowy("Trzy miejsca");
        decimals.put("cena", 1.234);
        assertTrue(pola(send("POST", "/api/admin/pricing", decimals)).has("cena"));

        Map<String, Object> huge = minutowy("Ogromna");
        huge.put("oplataOdblokowanie", 1_000_000);
        assertTrue(pola(send("POST", "/api/admin/pricing", huge)).has("oplataOdblokowanie"));

        Map<String, Object> badType = minutowy("Zły typ");
        badType.put("typ", "roczny");
        assertTrue(pola(send("POST", "/api/admin/pricing", badType)).has("typ"));

        Map<String, Object> noName = minutowy("x");
        noName.remove("nazwa");
        assertTrue(pola(send("POST", "/api/admin/pricing", noName)).has("nazwa"));

        Map<String, Object> noPrice = minutowy("Bez ceny");
        noPrice.remove("cena");
        assertTrue(pola(send("POST", "/api/admin/pricing", noPrice)).has("cena"));

        String stringPrice = "{\"nazwa\":\"Tekst\",\"typ\":\"minutowy\",\"cena\":\"0,59\"}";
        var wrongType = sendRaw("POST", "/api/admin/pricing", stringPrice);
        assertEquals(400, wrongType.statusCode());
        assertEquals("WALIDACJA", kod(wrongType));
        assertTrue(pola(wrongType).has("cena"));

        String fractionalMinutes = "{\"nazwa\":\"Ułamek\",\"typ\":\"pakiet\",\"cena\":20,\"minuty\":1.5,\"waznoscDni\":30}";
        assertTrue(pola(sendRaw("POST", "/api/admin/pricing", fractionalMinutes)).has("minuty"));

        String badFeatures = "{\"nazwa\":\"Cechy\",\"typ\":\"minutowy\",\"cena\":0.5,\"cechy\":[\"ok\",3]}";
        assertTrue(pola(sendRaw("POST", "/api/admin/pricing", badFeatures)).has("cechy"));

        Map<String, Object> tooManyFeatures = minutowy("Dużo cech");
        tooManyFeatures.put("cechy", java.util.Collections.nCopies(11, "cecha"));
        assertTrue(pola(send("POST", "/api/admin/pricing", tooManyFeatures)).has("cechy"));

        assertEquals(400, sendRaw("POST", "/api/admin/pricing", "{nie json").statusCode());
        assertEquals(400, sendRaw("POST", "/api/admin/pricing", "[1,2]").statusCode());
    }

    // ---- featured entry --------------------------------------------------------------------------------------

    @Test
    void settingOneFeaturedClearsTheOthers() throws Exception {
        Map<String, Object> first = pakiet("Wyróżniony A", 60, 30);
        first.put("wyrozniony", true);
        int a = idOf(send("POST", "/api/admin/pricing", first));

        Map<String, Object> second = pakiet("Wyróżniony B", 120, 30);
        second.put("wyrozniony", true);
        int b = idOf(send("POST", "/api/admin/pricing", second));

        JsonArray list = adminList();
        assertFalse(byId(list, a).get("wyrozniony").getAsBoolean(), "A cleared by B");
        assertTrue(byId(list, b).get("wyrozniony").getAsBoolean());

        Map<String, Object> putA = pakiet("Wyróżniony A", 60, 30);
        putA.put("wyrozniony", true);
        assertEquals(200, send("PUT", "/api/admin/pricing/" + a, putA).statusCode());
        list = adminList();
        assertTrue(byId(list, a).get("wyrozniony").getAsBoolean());
        assertFalse(byId(list, b).get("wyrozniony").getAsBoolean(), "B cleared by A's update");

        long featured = 0;
        for (var e : list) if (e.getAsJsonObject().get("wyrozniony").getAsBoolean()) featured++;
        assertEquals(1, featured);
    }

    // ---- last active minute tariff ---------------------------------------------------------------------------

    @Test
    void lastActiveMinuteTariffCannotBeDeactivatedOrRetyped() throws Exception {
        deactivateMinuteTariffs();
        int m1 = idOf(send("POST", "/api/admin/pricing", minutowy("Jedyna minutowa")));

        var off = send("PATCH", "/api/admin/pricing/" + m1, Map.of("aktywny", false));
        assertEquals(409, off.statusCode(), off.body());
        assertEquals("KONFLIKT", kod(off));
        assertTrue(pola(off).has("aktywny"));

        var retyped = send("PUT", "/api/admin/pricing/" + m1, pakiet("Już nie minutowa", 60, 30));
        assertEquals(409, retyped.statusCode(), retyped.body());
        assertTrue(pola(retyped).has("typ"));

        int m2 = idOf(send("POST", "/api/admin/pricing", minutowy("Druga minutowa")));
        assertEquals(200, send("PATCH", "/api/admin/pricing/" + m1, Map.of("aktywny", false)).statusCode(),
                "allowed while another active minute tariff remains");
        assertEquals(409, send("PATCH", "/api/admin/pricing/" + m2, Map.of("aktywny", false)).statusCode(),
                "now m2 is the last one");

        assertEquals(200, send("PATCH", "/api/admin/pricing/" + m1, Map.of("aktywny", true)).statusCode(),
                "reactivating is always allowed");
    }

    // ---- type change after a purchase ------------------------------------------------------------------------

    @Test
    void typeChangeIsRefusedOnceTheEntryWasBought() throws Exception {
        int pakiet = idOf(send("POST", "/api/admin/pricing", pakiet("Kupiony pakiet", 60, 30)));
        exec("INSERT INTO pakiety_uzytkownika (uzytkownik_id, cennik_id, pozostale_minuty, kupiono) VALUES (?, ?, 60, ?)",
                klientId, pakiet, "2026-01-01T10:00:00");

        var retyped = send("PUT", "/api/admin/pricing/" + pakiet, abonament("Kupiony pakiet", 30));
        assertEquals(409, retyped.statusCode(), retyped.body());
        assertEquals("KONFLIKT", kod(retyped));
        assertTrue(pola(retyped).has("typ"));

        Map<String, Object> same = pakiet("Kupiony pakiet", 60, 30);
        same.put("cena", 30);
        assertEquals(200, send("PUT", "/api/admin/pricing/" + pakiet, same).statusCode(),
                "same type stays allowed after a purchase");
    }

    // ---- access, CSRF, routing -------------------------------------------------------------------------------

    @Test
    void administratorOnlyWithCsrfHeader() throws Exception {
        for (String path : new String[] {"/api/admin/pricing"}) {
            assertEquals(401, call(anonymous, "GET", path, null, true).statusCode(), path);
            assertEquals(403, call(klient, "GET", path, null, true).statusCode(), path);
        }
        String body = Json.toJson(minutowy("Anonim"));
        assertEquals(401, call(anonymous, "POST", "/api/admin/pricing", body, true).statusCode());
        assertEquals(403, call(klient, "POST", "/api/admin/pricing", body, true).statusCode());
        assertEquals(403, call(klient, "PATCH", "/api/admin/pricing/1", "{\"aktywny\":true}", true).statusCode());

        var noCsrf = call(admin, "POST", "/api/admin/pricing", body, false);
        assertEquals(403, noCsrf.statusCode());
        assertEquals("BRAK_UPRAWNIEN", kod(noCsrf));
        assertEquals(403, call(admin, "PUT", "/api/admin/pricing/1", body, false).statusCode());
        assertEquals(403, call(admin, "PATCH", "/api/admin/pricing/1", "{\"aktywny\":true}", false).statusCode());
    }

    @Test
    void patchAndRoutingRules() throws Exception {
        int id = idOf(send("POST", "/api/admin/pricing", minutowy("Do łatania")));

        var missing = send("PATCH", "/api/admin/pricing/" + id, Map.of());
        assertEquals(400, missing.statusCode());
        assertTrue(pola(missing).has("aktywny"));

        assertEquals(400, sendRaw("PATCH", "/api/admin/pricing/" + id, "{\"aktywny\":\"tak\"}").statusCode());
        assertEquals(404, send("PATCH", "/api/admin/pricing/999999", Map.of("aktywny", true)).statusCode());
        assertEquals(404, send("PATCH", "/api/admin/pricing/abc", Map.of("aktywny", true)).statusCode());
        assertEquals(404, send("PUT", "/api/admin/pricing/999999", minutowy("Nie ma")).statusCode());
        assertEquals(405, send("DELETE", "/api/admin/pricing/" + id, null).statusCode(), "no DELETE");
        assertEquals(404, send("GET", "/api/admin/pricing/" + id, null).statusCode());
    }
}
