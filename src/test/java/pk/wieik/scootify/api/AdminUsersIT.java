package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** /api/admin/users: search, detail, create, block, role, delete, plus the safety rules and the session role sync. */
class AdminUsersIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String HASH = PasswordUtil.hashPassword(PASSWORD);
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static TestDatabase db;
    private static TestServer server;
    private static long scooter;
    private static long reservedScooter;
    private static long ridingScooter;
    private static long anna;
    private static long kasia;
    private static Client root;

    /** A logged-in account with its own cookie jar. */
    private record Client(HttpClient http, long id, String login) {}

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        long strefa = insert("INSERT INTO strefy (nazwa, typ, wielokat) VALUES ('Rynek', 'parkowanie', "
                + "'[[50.05,19.93],[50.05,19.95],[50.07,19.95],[50.07,19.93]]')");
        long model = insert("INSERT INTO modele (producent, nazwa, max_predkosc, zasieg_km) VALUES ('X', 'Y', 25, 30)");
        scooter = scooter(model, strefa, "AU-0001");
        reservedScooter = scooter(model, strefa, "AU-0002");
        ridingScooter = scooter(model, strefa, "AU-0003");

        // Fixtures used by the search tests. Names/e-mails are chosen so that "%" and "_" each occur in one row only;
        // tests that create accounts use plain ASCII without "%", "_" or Polish letters.
        user("root-admin", 2, "Root Admin", "root@example.com", "+48 111 222 333");
        anna = user("klient-anna", 0, "Anna 100% Zniżka", "anna@example.com", "+48 500 100 200");
        user("klient-lukasz", 0, "Łukasz Żółw", "lukasz.zolw@example.com", "+48 500 300 400");
        kasia = user("klient-kasia", 0, "Kasia Nowak", "kasia_nowak@example.com", "+48 500 500 600");
        server = TestServer.start();
        root = login("root-admin");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- authorization -----------------------------------------------------------------------------------------

    @Test
    void anonymousIs401AndClientIs403() throws Exception {
        HttpClient anonymous = HttpClient.newHttpClient();
        HttpResponse<String> res = call(anonymous, "GET", "/api/admin/users", null);
        assertEquals(401, res.statusCode(), res.body());
        assertEquals("NIEZALOGOWANY", code(res));

        Client client = login("klient-kasia");
        HttpResponse<String> forbidden = call(client.http(), "GET", "/api/admin/users", null);
        assertEquals(403, forbidden.statusCode(), forbidden.body());
        assertEquals("BRAK_UPRAWNIEN", code(forbidden));
        assertEquals(403, call(client.http(), "PATCH", "/api/admin/users/" + kasia, "{\"zablokowany\":true}")
                .statusCode());
    }

    @Test
    void writesNeedTheCsrfHeader() throws Exception {
        HttpRequest req = HttpRequest.newBuilder(server.uri("/api/admin/users"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{}"))
                .build();
        HttpResponse<String> res = root.http().send(req, HttpResponse.BodyHandlers.ofString());
        assertEquals(403, res.statusCode(), res.body());
        assertEquals("BRAK_UPRAWNIEN", code(res));
    }

    // ---- listing and search ------------------------------------------------------------------------------------

    @Test
    void searchIsCaseInsensitiveForPolishLetters() throws Exception {
        JsonArray upper = list("q", "ŁUKASZ ŻÓŁ");
        assertEquals(1, upper.size());
        assertEquals("klient-lukasz", upper.get(0).getAsJsonObject().get("login").getAsString());

        JsonArray lower = list("q", "żółw");
        assertEquals(1, lower.size());
        assertEquals("klient-lukasz", lower.get(0).getAsJsonObject().get("login").getAsString());
    }

    @Test
    void searchTreatsPercentAndUnderscoreAsLiteralCharacters() throws Exception {
        // "%" and "_" occur in exactly one fixture each; as LIKE wildcards they would match every row.
        JsonArray percent = list("q", "%");
        assertEquals(1, percent.size());
        assertEquals("klient-anna", percent.get(0).getAsJsonObject().get("login").getAsString());
        assertEquals(1, list("q", "100%").size());

        JsonArray underscore = list("q", "_");
        assertEquals(1, underscore.size());
        assertEquals("klient-kasia", underscore.get(0).getAsJsonObject().get("login").getAsString());
    }

    @Test
    void searchCoversLoginEmailAndPhone() throws Exception {
        JsonArray byEmail = list("q", "ANNA@EXAMPLE");
        assertEquals(1, byEmail.size());
        assertEquals("klient-anna", byEmail.get(0).getAsJsonObject().get("login").getAsString());

        JsonArray byPhone = list("q", "300 400");
        assertEquals(1, byPhone.size());
        assertEquals("klient-lukasz", byPhone.get(0).getAsJsonObject().get("login").getAsString());

        assertEquals(1, list("q", "klient-kasia").size()); // login
    }

    @Test
    void listFiltersByRoleAndBlockedFlag() throws Exception {
        for (var element : list("rola", "klient")) {
            assertEquals("klient", element.getAsJsonObject().get("rola").getAsString());
        }
        for (var element : list("zablokowany", "true")) {
            assertTrue(element.getAsJsonObject().get("zablokowany").getAsBoolean());
        }
        for (var element : list("zablokowany", "false")) {
            assertFalse(element.getAsJsonObject().get("zablokowany").getAsBoolean());
        }
    }

    @Test
    void listIsPagedAndReportsRideStatistics() throws Exception {
        long total = count("SELECT COUNT(*) FROM uzytkownicy");
        JsonObject page = json(call(root.http(), "GET", "/api/admin/users?strona=2&liczba=1", null));
        assertEquals(1, page.getAsJsonArray("elementy").size());
        assertEquals(2, page.get("strona").getAsInt());
        assertEquals(1, page.get("liczba").getAsInt());
        assertEquals(total, page.get("razem").getAsLong());

        ride(anna, scooter, "2026-01-02T10:00:00", "2026-01-02T10:20:00", "zakonczony");
        JsonObject annaRow = list("q", "anna@example.com").get(0).getAsJsonObject();
        assertEquals(count("SELECT COUNT(*) FROM przejazdy WHERE uzytkownik_id = ?", anna),
                annaRow.get("liczbaPrzejazdow").getAsLong());
        assertEquals(text("SELECT MAX(rozpoczecie) FROM przejazdy WHERE uzytkownik_id = ?", anna),
                annaRow.get("ostatniPrzejazd").getAsString());
        assertFalse(annaRow.has("haslo"));
    }

    @Test
    void invalidFiltersAre400WithFieldErrors() throws Exception {
        assertPola(json(call(root.http(), "GET", "/api/admin/users?rola=szef", null)), "rola");
        assertPola(json(call(root.http(), "GET", "/api/admin/users?zablokowany=tak", null)), "zablokowany");
        assertPola(json(call(root.http(), "GET", "/api/admin/users?q=" + "a".repeat(101), null)), "q");
        assertEquals(400, call(root.http(), "GET", "/api/admin/users?liczba=500", null).statusCode());
    }

    // ---- detail ------------------------------------------------------------------------------------------------

    @Test
    void detailShowsRecentRidesAndTransactionSummaryWithoutSecrets() throws Exception {
        insert("INSERT INTO transakcje (uzytkownik_id, typ, kwota, opis, utworzono) "
                + "VALUES (?, 'doladowanie', 50, 'test', '2026-01-02T09:00:00')", anna);
        ride(anna, scooter, "2026-01-03T09:00:00", "2026-01-03T09:10:00", "zakonczony");

        HttpResponse<String> res = call(root.http(), "GET", "/api/admin/users/" + anna, null);
        assertEquals(200, res.statusCode(), res.body());
        JsonObject detail = json(res);
        assertEquals("klient-anna", detail.get("login").getAsString());
        assertEquals("klient", detail.get("rola").getAsString());
        assertFalse(res.body().contains("haslo"));
        assertFalse(res.body().toLowerCase().contains("salt"));

        long rides = count("SELECT COUNT(*) FROM przejazdy WHERE uzytkownik_id = ?", anna);
        assertEquals(Math.min(10, rides), detail.getAsJsonArray("przejazdy").size());
        JsonObject transakcje = detail.getAsJsonObject("transakcje");
        assertEquals(count("SELECT COUNT(*) FROM transakcje WHERE uzytkownik_id = ?", anna),
                transakcje.get("liczba").getAsLong());
        assertEquals(50.0, transakcje.get("suma").getAsDouble(), 0.001);
    }

    @Test
    void unknownOrNonNumericIdIs404() throws Exception {
        assertEquals(404, call(root.http(), "GET", "/api/admin/users/999999", null).statusCode());
        assertEquals(404, call(root.http(), "GET", "/api/admin/users/abc", null).statusCode());
        assertEquals(404, call(root.http(), "PATCH", "/api/admin/users/999999", "{\"zablokowany\":true}").statusCode());
        assertEquals(404, call(root.http(), "DELETE", "/api/admin/users/999999", null).statusCode());
    }

    // ---- create ------------------------------------------------------------------------------------------------

    @Test
    void createdServiceAccountCanLogInWithItsEmail() throws Exception {
        String email = "Nowy.Serwis" + SEQ.incrementAndGet() + "@Example.com";
        HttpResponse<String> res = call(root.http(), "POST", "/api/admin/users", Json.toJson(Map.of(
                "imieNazwisko", "Nowy Serwisant", "email", email, "telefon", "+48 600 700 800",
                "haslo", PASSWORD, "rola", "serwisant")));
        assertEquals(201, res.statusCode(), res.body());
        JsonObject created = json(res);
        assertEquals("serwisant", created.get("rola").getAsString());
        assertEquals(email.toLowerCase(), created.get("login").getAsString());
        assertEquals(0, created.get("saldo").getAsDouble());
        assertFalse(res.body().contains("haslo"));

        // log in with the e-mail typed in another case
        HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        HttpResponse<String> login = call(http, "POST", "/api/auth/login",
                Json.toJson(Map.of("login", email, "haslo", PASSWORD)));
        assertEquals(200, login.statusCode(), login.body());
    }

    @Test
    void createValidatesFieldsAndRejectsDuplicateEmail() throws Exception {
        String email = "dup" + SEQ.incrementAndGet() + "@example.com";
        Map<String, Object> ok = new HashMap<String, Object>(Map.of("imieNazwisko", "Jan Dupont", "email", email,
                "telefon", "+48 123 456 789", "haslo", PASSWORD, "rola", "klient"));
        assertEquals(201, call(root.http(), "POST", "/api/admin/users", Json.toJson(ok)).statusCode());

        HttpResponse<String> duplicate = call(root.http(), "POST", "/api/admin/users", Json.toJson(ok));
        assertEquals(409, duplicate.statusCode(), duplicate.body());
        assertEquals("KONFLIKT", code(duplicate));
        assertTrue(json(duplicate).getAsJsonObject("blad").getAsJsonObject("pola").has("email"), duplicate.body());

        Map<String, Object> shortPassword = new HashMap<>(ok);
        shortPassword.put("email", "short" + SEQ.incrementAndGet() + "@example.com");
        shortPassword.put("haslo", "short");
        assertPola(json(call(root.http(), "POST", "/api/admin/users", Json.toJson(shortPassword))), "haslo");

        Map<String, Object> badRole = new HashMap<>(ok);
        badRole.put("email", "role" + SEQ.incrementAndGet() + "@example.com");
        badRole.put("rola", "szef");
        assertPola(json(call(root.http(), "POST", "/api/admin/users", Json.toJson(badRole))), "rola");

        Map<String, Object> numericPhone = new HashMap<>(ok);
        numericPhone.put("email", "phone" + SEQ.incrementAndGet() + "@example.com");
        numericPhone.put("telefon", 123456789);
        HttpResponse<String> typed = call(root.http(), "POST", "/api/admin/users", Json.toJson(numericPhone));
        assertEquals(400, typed.statusCode(), typed.body());
        assertPola(json(typed), "telefon");
    }

    // ---- block, role, self-protection --------------------------------------------------------------------------

    @Test
    void blockedUserGetsForbiddenOnTheNextCall() throws Exception {
        long id = user("klient-" + SEQ.incrementAndGet(), 0, "Blokowany Klient", null, "+48 700 000 111");
        Client client = login(loginOf(id));
        assertEquals(200, call(client.http(), "GET", "/api/me/wallet", null).statusCode());

        HttpResponse<String> blocked = call(root.http(), "PATCH", "/api/admin/users/" + id, "{\"zablokowany\":true}");
        assertEquals(200, blocked.statusCode(), blocked.body());
        assertTrue(json(blocked).get("zablokowany").getAsBoolean());

        HttpResponse<String> next = call(client.http(), "GET", "/api/me/wallet", null);
        assertEquals(403, next.statusCode(), next.body());
        assertEquals("BRAK_UPRAWNIEN", code(next));

        assertEquals(200, call(root.http(), "PATCH", "/api/admin/users/" + id, "{\"zablokowany\":false}").statusCode());
        assertEquals(200, call(client.http(), "GET", "/api/me/wallet", null).statusCode());
    }

    @Test
    void blockingReleasesAReservationWithHistory() throws Exception {
        long id = user("klient-" + SEQ.incrementAndGet(), 0, "Rezerwujący", null, null);
        update("UPDATE hulajnogi SET status = 'zarezerwowana', zarezerwowana_przez = ?, "
                + "zarezerwowana_do = '2099-01-01T10:00:00' WHERE id = ?", id, reservedScooter);

        assertEquals(200, call(root.http(), "PATCH", "/api/admin/users/" + id, "{\"zablokowany\":true}").statusCode());

        assertEquals("dostepna", text("SELECT status FROM hulajnogi WHERE id = ?", reservedScooter));
        assertNull(text("SELECT zarezerwowana_przez FROM hulajnogi WHERE id = ?", reservedScooter));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = ? "
                + "AND z_statusu = 'zarezerwowana' AND na_status = 'dostepna' AND zmienil_id = ?",
                reservedScooter, root.id()));
    }

    @Test
    void blockingIsRefusedWhileARideIsRunning() throws Exception {
        long id = user("klient-" + SEQ.incrementAndGet(), 0, "Jadący", null, null);
        ride(id, ridingScooter, "2026-01-03T10:00:00", null, "aktywny");

        HttpResponse<String> res = call(root.http(), "PATCH", "/api/admin/users/" + id, "{\"zablokowany\":true}");
        assertEquals(409, res.statusCode(), res.body());
        assertEquals("KONFLIKT", code(res));
        assertEquals(0, count("SELECT zablokowany FROM uzytkownicy WHERE id = ?", id));
    }

    @Test
    void demotionTakesEffectOnTheNextRequest() throws Exception {
        long id = user("admin-" + SEQ.incrementAndGet(), 2, "Demotowany", null, null);
        Client demoted = login(loginOf(id));
        assertEquals(200, call(demoted.http(), "GET", "/api/admin/users", null).statusCode());

        HttpResponse<String> res = call(root.http(), "PATCH", "/api/admin/users/" + id, "{\"rola\":\"klient\"}");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("klient", json(res).get("rola").getAsString());

        HttpResponse<String> next = call(demoted.http(), "GET", "/api/admin/users", null);
        assertEquals(403, next.statusCode(), next.body());
        assertEquals(200, call(demoted.http(), "GET", "/api/me/wallet", null).statusCode());
    }

    @Test
    void patchValidatesTypesAndValues() throws Exception {
        long id = user("klient-" + SEQ.incrementAndGet(), 0, "Walidacja", null, null);
        assertPola(json(call(root.http(), "PATCH", "/api/admin/users/" + id, "{\"rola\":\"szef\"}")), "rola");
        assertPola(json(call(root.http(), "PATCH", "/api/admin/users/" + id, "{\"zablokowany\":\"tak\"}")), "zablokowany");
        assertEquals(400, call(root.http(), "PATCH", "/api/admin/users/" + id, "{}").statusCode());
        assertEquals(400, call(root.http(), "PATCH", "/api/admin/users/" + id, "[]").statusCode());
    }

    @Test
    void nobodyBlocksOrDemotesThemselves() throws Exception {
        HttpResponse<String> block = call(root.http(), "PATCH", "/api/admin/users/" + root.id(), "{\"zablokowany\":true}");
        assertEquals(409, block.statusCode(), block.body());
        assertEquals("OPERACJA_NA_SOBIE", code(block));

        HttpResponse<String> demote = call(root.http(), "PATCH", "/api/admin/users/" + root.id(), "{\"rola\":\"klient\"}");
        assertEquals(409, demote.statusCode(), demote.body());
        assertEquals("OPERACJA_NA_SOBIE", code(demote));

        // keeping the own administrator role is not a demotion
        assertEquals(200, call(root.http(), "PATCH", "/api/admin/users/" + root.id(), "{\"rola\":\"administrator\"}")
                .statusCode());
        assertEquals(200, call(root.http(), "GET", "/api/admin/users", null).statusCode());
    }

    @Test
    void nobodyDeletesThemselves() throws Exception {
        HttpResponse<String> res = call(root.http(), "DELETE", "/api/admin/users/" + root.id(), null);
        assertEquals(409, res.statusCode(), res.body());
        assertEquals("OPERACJA_NA_SOBIE", code(res));
        assertEquals(1, count("SELECT COUNT(*) FROM uzytkownicy WHERE id = ?", root.id()));
    }

    // ---- delete --------------------------------------------------------------------------------------------------

    @Test
    void deleteWithoutHistoryRemovesTheAccount() throws Exception {
        long id = user("klient-" + SEQ.incrementAndGet(), 0, "Do usunięcia", null, null);
        assertEquals(204, call(root.http(), "DELETE", "/api/admin/users/" + id, null).statusCode());
        assertEquals(0, count("SELECT COUNT(*) FROM uzytkownicy WHERE id = ?", id));
        assertEquals(404, call(root.http(), "GET", "/api/admin/users/" + id, null).statusCode());
    }

    @Test
    void deleteWithHistoryIsRefused() throws Exception {
        long id = user("klient-" + SEQ.incrementAndGet(), 0, "Z historią", null, null);
        ride(id, scooter, "2026-01-04T10:00:00", "2026-01-04T10:05:00", "zakonczony");

        HttpResponse<String> res = call(root.http(), "DELETE", "/api/admin/users/" + id, null);
        assertEquals(409, res.statusCode(), res.body());
        assertEquals("KONFLIKT", code(res));
        assertEquals("Użytkownik ma historię – zablokuj konto zamiast usuwać.", message(res));
        assertEquals(1, count("SELECT COUNT(*) FROM uzytkownicy WHERE id = ?", id));
    }

    // ---- helpers ------------------------------------------------------------------------------------------------

    /** GET /api/admin/users with the given query pairs (name, value, name, value, ...), URL-encoded. */
    private static JsonArray list(String... pairs) throws Exception {
        StringBuilder query = new StringBuilder("/api/admin/users?");
        for (int i = 0; i < pairs.length; i += 2) {
            if (i > 0) query.append('&');
            query.append(pairs[i]).append('=').append(URLEncoder.encode(pairs[i + 1], StandardCharsets.UTF_8));
        }
        return json(call(root.http(), "GET", query.toString(), null)).getAsJsonArray("elementy");
    }

    private static void assertPola(JsonObject envelope, String field) {
        JsonObject blad = envelope.getAsJsonObject("blad");
        assertEquals("WALIDACJA", blad.get("kod").getAsString(), envelope.toString());
        assertTrue(blad.getAsJsonObject("pola").has(field), envelope.toString());
    }

    private static long user(String login, int level, String name, String email, String telefon) throws Exception {
        return insert("INSERT INTO uzytkownicy (login, haslo, uprawnienia, imie_nazwisko, email, telefon) "
                + "VALUES (?, ?, ?, ?, ?, ?)", login, HASH, level, name, email, telefon);
    }

    private static long scooter(long model, long strefa, String kod) throws Exception {
        return insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc) "
                + "VALUES (?, ?, ?, 80, 50.06, 19.94)", kod, model, strefa);
    }

    private static long ride(long userId, long scooterId, String start, String end, String status) throws Exception {
        return insert("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, zakonczenie, koszt, status) "
                + "VALUES (?, ?, ?, ?, 10, ?)", userId, scooterId, start, end, status);
    }

    private static String loginOf(long id) throws Exception {
        return text("SELECT login FROM uzytkownicy WHERE id = ?", id);
    }

    private static Client login(String login) throws Exception {
        HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        HttpResponse<String> res = call(http, "POST", "/api/auth/login",
                Json.toJson(Map.of("login", login, "haslo", PASSWORD)));
        assertEquals(200, res.statusCode(), res.body());
        return new Client(http, count("SELECT id FROM uzytkownicy WHERE login = ?", login), login);
    }

    private static HttpResponse<String> call(HttpClient http, String method, String path, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(server.uri(path)).header("X-Requested-With", "XMLHttpRequest");
        if (body != null) b.header("Content-Type", "application/json");
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static String code(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").get("kod").getAsString();
    }

    private static String message(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").get("komunikat").getAsString();
    }

    private static long insert(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            ps.executeUpdate();
            try (ResultSet rs = c.createStatement().executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static void update(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            ps.executeUpdate();
        }
    }

    private static long count(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static String text(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }
}
