package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PublicContentIT {
    private static TestDatabase db;
    private static TestServer server;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO cennik (id, nazwa, typ, cena, oplata_odblokowanie, minuty, waznosc_dni, opis, cechy,"
                    + " wyrozniony, aktywny, kolejnosc) VALUES"
                    + " (101, 'Minutowy', 'minutowy', 0.5, 3.0, NULL, NULL, 'Płacisz za minuty', '[\"Bez zobowiązań\",\"Zł za minutę\"]', 0, 1, 2),"
                    + " (102, 'Pakiet 60', 'pakiet', 25, 0, 60, 30, NULL, NULL, 1, 1, 1),"
                    + " (103, 'Ukryty', 'abonament', 99, 0, NULL, 30, 'x', '[\"a\"]', 0, 0, 0)");
            s.execute("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES"
                    + " (101, 'Rynek', 'parkowanie', '[[51.1,17.03],[51.2,17.04],[51.15,17.1]]'),"
                    + " (102, 'Popyt Południe', 'popyt', NULL),"
                    + " (103, 'Pusta', 'parkowanie', 'to nie json')");
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (101, 'Xiaomi', 'M365', 25, 30)");
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) VALUES"
                    + " (101, 'QR-101', 101, 101, 80, 'dostepna', 51.1, 17.0),"
                    + " (102, 'QR-102', 101, 101, 60, 'dostepna', 51.1, 17.0),"
                    + " (103, 'QR-103', 101, 101, 10, 'w_serwisie', 51.1, 17.0)");
        }
        server = TestServer.start();
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    private static HttpClient newClient() {
        return HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return server.client().send(HttpRequest.newBuilder(server.uri(path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postContact(HttpClient client, String json, boolean csrf) throws Exception {
        var b = HttpRequest.newBuilder(server.uri("/api/contact"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json));
        if (csrf) b.header("X-Requested-With", "XMLHttpRequest");
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String contactJson(String message) {
        return "{\"imie\":\"Anna\",\"email\":\"anna@example.com\",\"wiadomosc\":\"" + message + "\"}";
    }

    private static JsonObject byId(JsonArray array, int id) {
        for (JsonElement e : array) {
            if (e.getAsJsonObject().get("id").getAsInt() == id) return e.getAsJsonObject();
        }
        return null;
    }

    private static long count(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    // ---- pricing -----------------------------------------------------------------------------------------

    @Test
    void pricingListsOnlyActiveOrderedByKolejnoscWithParsedFeatures() throws Exception {
        var res = get("/api/pricing");
        assertEquals(200, res.statusCode());
        assertTrue(res.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        JsonArray items = Json.parse(res.body(), JsonArray.class);

        assertEquals(null, byId(items, 103), "inactive entry must be hidden");
        int pakiet = -1, minutowy = -1;
        for (int i = 0; i < items.size(); i++) {
            int id = items.get(i).getAsJsonObject().get("id").getAsInt();
            if (id == 102) pakiet = i;
            if (id == 101) minutowy = i;
        }
        assertTrue(pakiet >= 0 && minutowy > pakiet, "kolejnosc 1 comes before kolejnosc 2");

        JsonObject m = byId(items, 101);
        assertEquals("Minutowy", m.get("nazwa").getAsString());
        assertEquals("minutowy", m.get("typ").getAsString());
        assertEquals(0.5, m.get("cena").getAsDouble());
        assertEquals(3.0, m.get("oplataOdblokowanie").getAsDouble());
        assertTrue(m.get("minuty").isJsonNull());
        assertTrue(m.get("waznoscDni").isJsonNull());
        assertEquals("Płacisz za minuty", m.get("opis").getAsString());
        assertFalse(m.get("wyrozniony").getAsBoolean());
        JsonArray cechy = m.getAsJsonArray("cechy");
        assertEquals(2, cechy.size());
        assertEquals("Bez zobowiązań", cechy.get(0).getAsString());

        JsonObject p = byId(items, 102);
        assertEquals(60, p.get("minuty").getAsInt());
        assertEquals(30, p.get("waznoscDni").getAsInt());
        assertTrue(p.get("wyrozniony").getAsBoolean());
        assertTrue(p.get("opis").isJsonNull());
        assertEquals(0, p.getAsJsonArray("cechy").size(), "null cechy → empty array");
    }

    // ---- zones -------------------------------------------------------------------------------------------

    @Test
    void zonesReturnPolygonsAsArraysAndScooterCounts() throws Exception {
        var res = get("/api/zones");
        assertEquals(200, res.statusCode());
        JsonArray zones = Json.parse(res.body(), JsonArray.class);

        JsonObject rynek = byId(zones, 101);
        assertEquals("Rynek", rynek.get("nazwa").getAsString());
        assertEquals("parkowanie", rynek.get("typ").getAsString());
        assertEquals(3, rynek.get("liczbaHulajnog").getAsInt());
        JsonArray polygon = rynek.getAsJsonArray("wielokat");
        assertEquals(3, polygon.size());
        assertEquals(51.2, polygon.get(1).getAsJsonArray().get(0).getAsDouble());
        assertEquals(17.04, polygon.get(1).getAsJsonArray().get(1).getAsDouble());

        assertEquals(0, byId(zones, 102).getAsJsonArray("wielokat").size(), "null polygon → empty array");
        assertEquals(0, byId(zones, 103).getAsJsonArray("wielokat").size(), "malformed polygon → empty array");
        assertEquals(0, byId(zones, 102).get("liczbaHulajnog").getAsInt());
    }

    @Test
    void zonesFilterByTyp() throws Exception {
        JsonArray parking = Json.parse(get("/api/zones?typ=parkowanie").body(), JsonArray.class);
        assertTrue(byId(parking, 101) != null && byId(parking, 103) != null);
        assertEquals(null, byId(parking, 102));
        for (JsonElement e : parking) assertEquals("parkowanie", e.getAsJsonObject().get("typ").getAsString());

        JsonArray demand = Json.parse(get("/api/zones?typ=popyt").body(), JsonArray.class);
        assertEquals(1, demand.size());
        assertEquals(102, demand.get(0).getAsJsonObject().get("id").getAsInt());
    }

    @Test
    void zonesRejectUnknownTyp() throws Exception {
        var res = get("/api/zones?typ=banan");
        assertEquals(400, res.statusCode());
        JsonObject blad = Json.parse(res.body(), JsonObject.class).getAsJsonObject("blad");
        assertEquals("WALIDACJA", blad.get("kod").getAsString());
        assertTrue(blad.getAsJsonObject("pola").has("typ"));
    }

    // ---- stats -------------------------------------------------------------------------------------------

    @Test
    void statsCountFleetAndAvailable() throws Exception {
        var res = get("/api/stats");
        assertEquals(200, res.statusCode());
        JsonObject body = Json.parse(res.body(), JsonObject.class);
        assertEquals(count("SELECT COUNT(*) FROM hulajnogi"), body.get("pojazdy").getAsInt());
        assertEquals(count("SELECT COUNT(*) FROM hulajnogi WHERE status = 'dostepna'"), body.get("dostepne").getAsInt());
        assertTrue(body.get("dostepne").getAsInt() >= 2);
        assertEquals(4.8, body.get("ocena").getAsDouble());
    }

    // ---- contact -----------------------------------------------------------------------------------------

    @Test
    void contactPersistsMessageAndReturns201WithId() throws Exception {
        var res = postContact(newClient(), contactJson("  Czy mogę zwrócić hulajnogę poza strefą?  "), true);
        assertEquals(201, res.statusCode());
        int id = Json.parse(res.body(), JsonObject.class).get("id").getAsInt();

        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT imie, email, wiadomosc, utworzono, przeczytana "
                     + "FROM wiadomosci_kontaktowe WHERE id = " + id)) {
            assertTrue(rs.next());
            assertEquals("Anna", rs.getString("imie"));
            assertEquals("anna@example.com", rs.getString("email"));
            assertEquals("Czy mogę zwrócić hulajnogę poza strefą?", rs.getString("wiadomosc"));
            assertTrue(rs.getString("utworzono").matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d"));
            assertEquals(0, rs.getInt("przeczytana"));
        }
    }

    @Test
    void contactRequiresCsrfHeader() throws Exception {
        long before = count("SELECT COUNT(*) FROM wiadomosci_kontaktowe");
        var res = postContact(newClient(), contactJson("Wiadomość bez nagłówka"), false);
        assertEquals(403, res.statusCode());
        assertEquals("BRAK_UPRAWNIEN",
                Json.parse(res.body(), JsonObject.class).getAsJsonObject("blad").get("kod").getAsString());
        assertEquals(before, count("SELECT COUNT(*) FROM wiadomosci_kontaktowe"));
    }

    @Test
    void contactValidationListsFieldsAndStoresNothing() throws Exception {
        long before = count("SELECT COUNT(*) FROM wiadomosci_kontaktowe");
        var res = postContact(newClient(), "{\"imie\":\"\",\"email\":\"zly\",\"wiadomosc\":\"krótko\"}", true);
        assertEquals(400, res.statusCode());
        JsonObject blad = Json.parse(res.body(), JsonObject.class).getAsJsonObject("blad");
        assertEquals("WALIDACJA", blad.get("kod").getAsString());
        JsonObject pola = blad.getAsJsonObject("pola");
        assertTrue(pola.has("imie") && pola.has("email") && pola.has("wiadomosc"));
        assertEquals(before, count("SELECT COUNT(*) FROM wiadomosci_kontaktowe"));
    }

    @Test
    void contactRejectsMalformedJsonAndWrongContentType() throws Exception {
        assertEquals(400, postContact(newClient(), "{nie json", true).statusCode());
        var res = newClient().send(HttpRequest.newBuilder(server.uri("/api/contact"))
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString(contactJson("Wiadomość testowa"))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(415, res.statusCode());
    }

    @Test
    void contactIsRateLimitedPerSessionAndInvalidAttemptsDoNotCount() throws Exception {
        HttpClient client = newClient();
        // invalid submissions must not burn the quota
        for (int i = 0; i < 6; i++) assertEquals(400, postContact(client, "{}", true).statusCode());
        for (int i = 0; i < ContactServlet.MAX_PER_HOUR; i++) {
            assertEquals(201, postContact(client, contactJson("Wiadomość numer " + i), true).statusCode(), "#" + i);
        }
        var limited = postContact(client, contactJson("Wiadomość ponad limit"), true);
        assertEquals(429, limited.statusCode());
        JsonObject blad = Json.parse(limited.body(), JsonObject.class).getAsJsonObject("blad");
        assertEquals("ZA_DUZO_ZAPYTAN", blad.get("kod").getAsString());

        // a different session has its own quota
        assertEquals(201, postContact(newClient(), contactJson("Inna sesja, inna kolejka"), true).statusCode());
    }
}
