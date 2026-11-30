package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Statement;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class AuthApiIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static TestDatabase db;
    private static TestServer server;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        UserRepository users = new UserRepository();
        users.createUser("klient", PASSWORD, 0);
        users.createUser("blocked", PASSWORD, 0);
        users.createUser("brute", PASSWORD, 0);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = 'blocked'");
        }
        server = TestServer.start();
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

    private static HttpResponse<String> call(HttpClient client, String method, String path, String json, boolean csrf)
            throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path)).header("Content-Type", "application/json");
        if (csrf) b.header("X-Requested-With", "XMLHttpRequest");
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, String path, Map<String, Object> body) throws Exception {
        return call(client, "POST", path, Json.toJson(body), true);
    }

    private static Map<String, Object> registration(String email) {
        return Map.of("imieNazwisko", "Jan Kowalski", "email", email, "telefon", "+48 123 456 789",
                "haslo", PASSWORD, "haslo2", PASSWORD, "akceptacjaRegulaminu", true, "zgodaMarketing", true);
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static JsonObject error(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad");
    }

    private static String sessionId(HttpClient client) {
        return ((CookieManager) client.cookieHandler().orElseThrow()).getCookieStore().getCookies().stream()
                .filter(c -> c.getName().equals("JSESSIONID")).map(HttpCookie::getValue).findFirst().orElse(null);
    }

    @Test
    void registerMeLogoutMeFlow() throws Exception {
        HttpClient client = newClient();
        var created = post(client, "/api/auth/register", registration("flow@example.com"));
        assertEquals(201, created.statusCode(), created.body());
        JsonObject user = json(created);
        assertEquals("flow@example.com", user.get("login").getAsString());
        assertEquals("flow@example.com", user.get("email").getAsString());
        assertEquals("Jan Kowalski", user.get("imieNazwisko").getAsString());
        assertEquals("+48 123 456 789", user.get("telefon").getAsString());
        assertEquals("klient", user.get("rola").getAsString());
        assertEquals(0.0, user.get("saldo").getAsDouble());
        assertFalse(user.get("zablokowany").getAsBoolean());
        assertTrue(user.get("utworzono").getAsString().matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}"));
        assertFalse(created.body().contains("haslo"), "password (hash) must never be returned");
        assertFalse(created.body().contains("pbkdf2"));

        var me = call(client, "GET", "/api/auth/me", null, false);
        assertEquals(200, me.statusCode());
        assertEquals(user.get("id").getAsInt(), json(me).get("id").getAsInt());
        assertFalse(me.body().contains("pbkdf2"));

        assertEquals(204, post(client, "/api/auth/logout", Map.of()).statusCode());
        var after = call(client, "GET", "/api/auth/me", null, false);
        assertEquals(401, after.statusCode());
        assertEquals("NIEZALOGOWANY", error(after).get("kod").getAsString());
        assertEquals(204, post(client, "/api/auth/logout", Map.of()).statusCode(), "logout is idempotent");
        assertEquals(204, post(newClient(), "/api/auth/logout", Map.of()).statusCode(), "also without a session");
    }

    @Test
    void meWithoutSessionIs401() throws Exception {
        assertEquals(401, call(newClient(), "GET", "/api/auth/me", null, false).statusCode());
    }

    @Test
    void registeredSessionIsUsableByLegacyServlets() throws Exception {
        HttpClient client = newClient();
        assertEquals(201, post(client, "/api/auth/register", registration("legacy-compat@example.com")).statusCode());
        var res = call(client, "GET", "/hulajnogi", null, false);
        assertEquals(200, res.statusCode());
    }

    @Test
    void duplicateEmailIs409EvenWithDifferentCase() throws Exception {
        assertEquals(201, post(newClient(), "/api/auth/register", registration("dup@example.com")).statusCode());
        var res = post(newClient(), "/api/auth/register", registration("DUP@Example.com"));
        assertEquals(409, res.statusCode());
        assertEquals("KONFLIKT", error(res).get("kod").getAsString());
        assertTrue(error(res).getAsJsonObject("pola").has("email"));
    }

    @Test
    void invalidRegistrationListsEveryBadField() throws Exception {
        var res = post(newClient(), "/api/auth/register", Map.of("imieNazwisko", "Jo", "email", "nope",
                "telefon", "12", "haslo", "short", "haslo2", "other", "akceptacjaRegulaminu", false));
        assertEquals(400, res.statusCode());
        JsonObject pola = error(res).getAsJsonObject("pola");
        for (String field : List.of("imieNazwisko", "email", "telefon", "haslo", "haslo2", "akceptacjaRegulaminu")) {
            assertTrue(pola.has(field), field);
        }
    }

    @Test
    void passwordMismatchAndMalformedBody() throws Exception {
        Map<String, Object> mismatch = new java.util.HashMap<>(registration("mismatch@example.com"));
        mismatch.put("haslo2", PASSWORD + "x");
        var res = post(newClient(), "/api/auth/register", mismatch);
        assertEquals(400, res.statusCode());
        assertEquals(java.util.Set.of("haslo2"), error(res).getAsJsonObject("pola").keySet());

        assertEquals(400, call(newClient(), "POST", "/api/auth/register", "{not json", true).statusCode());
        assertEquals(400, call(newClient(), "POST", "/api/auth/login", "", true).statusCode());
    }

    @Test
    void loginByEmailAndByLoginCaseInsensitive() throws Exception {
        assertEquals(201, post(newClient(), "/api/auth/register", registration("both@example.com")).statusCode());

        HttpClient byEmail = newClient();
        var res = post(byEmail, "/api/auth/login", Map.of("login", "BOTH@example.com", "haslo", PASSWORD));
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("both@example.com", json(res).get("email").getAsString());
        assertEquals(200, call(byEmail, "GET", "/api/auth/me", null, false).statusCode());

        // stage-1 account (no e-mail) logs in by its login
        HttpClient byLogin = newClient();
        var legacy = post(byLogin, "/api/auth/login", Map.of("login", "KLIENT", "haslo", PASSWORD));
        assertEquals(200, legacy.statusCode(), legacy.body());
        assertEquals("klient", json(legacy).get("login").getAsString());
        assertTrue(json(legacy).get("email").isJsonNull());
    }

    @Test
    void wrongCredentialsAre401WithSameMessage() throws Exception {
        var badPassword = post(newClient(), "/api/auth/login", Map.of("login", "klient", "haslo", "wrong-password-1"));
        var unknown = post(newClient(), "/api/auth/login", Map.of("login", "nobody@example.com", "haslo", PASSWORD));
        for (var res : List.of(badPassword, unknown)) {
            assertEquals(401, res.statusCode());
            assertEquals("NIEPRAWIDLOWE_DANE", error(res).get("kod").getAsString());
            assertEquals("Nieprawidłowy login lub hasło.", error(res).get("komunikat").getAsString());
        }
        var missing = post(newClient(), "/api/auth/login", Map.of("login", " "));
        assertEquals(400, missing.statusCode());
        assertTrue(error(missing).getAsJsonObject("pola").has("login"));
        assertTrue(error(missing).getAsJsonObject("pola").has("haslo"));
    }

    @Test
    void blockedUserGets403ButOnlyWithTheRightPassword() throws Exception {
        var res = post(newClient(), "/api/auth/login", Map.of("login", "blocked", "haslo", PASSWORD));
        assertEquals(403, res.statusCode());
        assertEquals("KONTO_ZABLOKOWANE", error(res).get("kod").getAsString());
        assertEquals("Twoje konto jest zablokowane. Skontaktuj się z nami.", error(res).get("komunikat").getAsString());
        var wrong = post(newClient(), "/api/auth/login", Map.of("login", "blocked", "haslo", "wrong-password-1"));
        assertEquals(401, wrong.statusCode());
    }

    @Test
    void csrfHeaderIsRequiredForPosts() throws Exception {
        String body = Json.toJson(Map.of("login", "klient", "haslo", PASSWORD));
        var res = call(newClient(), "POST", "/api/auth/login", body, false);
        assertEquals(403, res.statusCode());
        assertEquals("BRAK_UPRAWNIEN", error(res).get("kod").getAsString());
        assertEquals(403, call(newClient(), "POST", "/api/auth/logout", "{}", false).statusCode());
    }

    @Test
    void loginRotatesSessionIdAndRememberMeIsPersistent() throws Exception {
        HttpClient client = newClient();
        var first = post(client, "/api/auth/login", Map.of("login", "klient", "haslo", PASSWORD));
        assertEquals(200, first.statusCode());
        String before = sessionId(client);
        assertNotNull(before);
        List<String> cookies = first.headers().allValues("Set-Cookie");
        assertTrue(cookies.stream().anyMatch(c -> c.startsWith("JSESSIONID=") && c.contains("HttpOnly")), cookies.toString());
        assertTrue(cookies.stream().noneMatch(c -> c.contains("Expires")), "no persistent cookie without zapamietaj");

        var second = post(client, "/api/auth/login", Map.of("login", "klient", "haslo", PASSWORD, "zapamietaj", true));
        assertEquals(200, second.statusCode());
        String after = sessionId(client);
        assertNotNull(after);
        assertNotEquals(before, after, "session id must change on login");
        assertTrue(second.headers().allValues("Set-Cookie").stream()
                .anyMatch(c -> c.startsWith("JSESSIONID=" + after) && c.contains("Expires=")),
                second.headers().allValues("Set-Cookie") + " vs " + after);
        var meAgain = call(client, "GET", "/api/auth/me", null, false);
        assertEquals(200, meAgain.statusCode(), meAgain.body() + ((CookieManager) client.cookieHandler().get()).getCookieStore().getCookies());
    }

    @Test
    void tooManyFailuresLockTheAccountOut() throws Exception {
        for (int i = 0; i < 5; i++) {
            var res = post(newClient(), "/api/auth/login", Map.of("login", "brute", "haslo", "wrong-password-" + i));
            assertEquals(401, res.statusCode());
        }
        // even the right password is refused now – also when addressed by another spelling of the same login
        var locked = post(newClient(), "/api/auth/login", Map.of("login", "BRUTE", "haslo", PASSWORD));
        assertEquals(429, locked.statusCode());
        assertEquals("ZA_DUZO_ZAPYTAN", error(locked).get("kod").getAsString());
        // other accounts are not affected
        assertEquals(200, post(newClient(), "/api/auth/login", Map.of("login", "klient", "haslo", PASSWORD)).statusCode());
    }

    @Test
    void unknownPathsAndWrongMethods() throws Exception {
        assertEquals(404, call(newClient(), "POST", "/api/auth/nothing", "{}", true).statusCode());
        assertEquals(405, call(newClient(), "GET", "/api/auth/login", null, false).statusCode());
        assertEquals(405, call(newClient(), "POST", "/api/auth/me", "{}", true).statusCode());
    }
}
