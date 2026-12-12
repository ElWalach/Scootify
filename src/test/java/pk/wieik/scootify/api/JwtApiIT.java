package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.auth.JwtService;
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
import java.util.Arrays;
import java.util.Base64;
import java.util.Date;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** {@code /api/jwt/*} and Bearer tokens on the course paths ({@code /api/hulajnogi} writes, {@code /api/jwt/me}). */
class JwtApiIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final byte[] SECRET = bytes(32, (byte) 3);
    private static TestDatabase db;
    private static TestServer server;
    private static HttpClient anonymous; // no cookie manager: token requests must not depend on a session

    @BeforeAll
    static void start() throws Exception {
        System.setProperty(JwtService.SECRET_NAME, Base64.getEncoder().encodeToString(SECRET));
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        UserRepository users = new UserRepository();
        users.createUser("klient", PASSWORD, 0);
        users.createUser("serwisant", PASSWORD, 1);
        users.createUser("mutant", PASSWORD, 1);
        users.createUser("blokowany", PASSWORD, 1);
        users.createUser("usuniety", PASSWORD, 1);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES (1, 'HUL-001', 1, 1, 80, 'dostepna', 52.2297, 21.0122)");
        }
        server = TestServer.start();
        anonymous = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
        System.clearProperty(JwtService.SECRET_NAME);
    }

    @Test
    void loginIssuesBearerTokenWithoutPasswordData() throws Exception {
        var res = tokenLogin("klient", PASSWORD);
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("no-store", res.headers().firstValue("Cache-Control").orElseThrow());
        JsonObject body = Json.parse(res.body(), JsonObject.class);
        assertEquals("Bearer", body.get("tokenType").getAsString());
        assertEquals(900, body.get("expiresIn").getAsInt());
        assertEquals(3, body.get("accessToken").getAsString().split("\\.").length);
        JsonObject user = body.getAsJsonObject("user");
        assertEquals("klient", user.get("login").getAsString());
        assertFalse(user.has("haslo") || user.has("hash"), res.body());
    }

    @Test
    void wrongPasswordIs401AndMissingCsrfIs403() throws Exception {
        assertError(tokenLogin("klient", "zle-haslo-zle-haslo"), 401, "NIEPRAWIDLOWE_DANE");
        var noCsrf = send(anonymous, "POST", "/api/jwt/login", null,
                Json.toJson(Map.of("login", "klient", "haslo", PASSWORD)), false);
        assertError(noCsrf, 403, "BRAK_UPRAWNIEN");
    }

    @Test
    void meReturnsTokenUserAndRejectsMissingOrBadTokens() throws Exception {
        var ok = send(anonymous, "GET", "/api/jwt/me", bearer(tokenFor("klient")), null, false);
        assertEquals(200, ok.statusCode(), ok.body());
        assertEquals("klient", Json.parse(ok.body(), JsonObject.class).get("login").getAsString());

        assertError(send(anonymous, "GET", "/api/jwt/me", null, null, false), 401, "NIEZALOGOWANY");
        assertError(send(anonymous, "GET", "/api/jwt/me", "Bearer garbage.token.here", null, false),
                401, "NIEPRAWIDLOWY_TOKEN");
        assertError(send(anonymous, "GET", "/api/jwt/me", bearer(forged(bytes(32, (byte) 9))), null, false),
                401, "NIEPRAWIDLOWY_TOKEN");
    }

    @Test
    void scooterWritesAcceptBearerOnlyForStaff() throws Exception {
        String serwisant = bearer(tokenFor("serwisant"));
        assertEquals(201, post(serwisant, "JWT-POST-1").statusCode());

        assertError(post(bearer(tokenFor("klient")), "JWT-POST-2"), 403, "BRAK_UPRAWNIEN");
        assertError(post(null, "JWT-POST-3"), 401, "NIEZALOGOWANY");
        assertError(post("Bearer garbage.token.here", "JWT-POST-4"), 401, "NIEPRAWIDLOWY_TOKEN");

        var put = send(anonymous, "PUT", "/api/hulajnogi/1", serwisant, Json.toJson(scooter("HUL-001")), true);
        assertEquals(200, put.statusCode(), put.body());
    }

    @Test
    void publicGetIgnoresBearerTokens() throws Exception {
        var res = send(anonymous, "GET", "/api/hulajnogi", "Bearer garbage", null, false);
        assertEquals(200, res.statusCode(), res.body());
    }

    @Test
    void bearerIsNotAcceptedOutsideCourseRoutes() throws Exception {
        assertError(send(anonymous, "GET", "/api/me", bearer(tokenFor("serwisant")), null, false), 401, "NIEZALOGOWANY");
    }

    @Test
    void roleBlockAndDeletionTakeEffectAfterTokenIssued() throws Exception {
        String mutant = bearer(tokenFor("mutant"));
        sql("UPDATE uzytkownicy SET uprawnienia = 0 WHERE login = ?", "mutant");
        assertError(post(mutant, "JWT-ROLE-1"), 403, "BRAK_UPRAWNIEN");

        String blokowany = bearer(tokenFor("blokowany"));
        sql("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = ?", "blokowany");
        var blocked = post(blokowany, "JWT-BLOK-1");
        assertError(blocked, 403, "BRAK_UPRAWNIEN");
        assertEquals("Twoje konto zostało zablokowane.", error(blocked).get("komunikat").getAsString());

        String usuniety = bearer(tokenFor("usuniety"));
        sql("DELETE FROM uzytkownicy WHERE login = ?", "usuniety");
        assertError(post(usuniety, "JWT-DEL-1"), 401, "NIEZALOGOWANY");
    }

    @Test
    void sessionLoginStillWorksOnScooterWrites() throws Exception {
        HttpClient session = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var login = send(session, "POST", "/api/auth/login", null,
                Json.toJson(Map.of("login", "serwisant", "haslo", PASSWORD)), true);
        assertEquals(200, login.statusCode(), login.body());
        var res = send(session, "POST", "/api/hulajnogi", null, Json.toJson(scooter("SES-POST-1")), true);
        assertEquals(201, res.statusCode(), res.body());
    }

    // ---- helpers -------------------------------------------------------------------------------------------------

    private static HttpResponse<String> send(HttpClient client, String method, String path, String authorization,
                                             String json, boolean csrf) throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path));
        if (json != null) b.header("Content-Type", "application/json");
        if (csrf) b.header("X-Requested-With", "XMLHttpRequest");
        if (authorization != null) b.header("Authorization", authorization);
        b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> tokenLogin(String login, String haslo) throws Exception {
        return send(anonymous, "POST", "/api/jwt/login", null,
                Json.toJson(Map.of("login", login, "haslo", haslo)), true);
    }

    /** Access token from a real login; asserts the login succeeded. */
    private static String tokenFor(String login) throws Exception {
        var res = tokenLogin(login, PASSWORD);
        assertEquals(200, res.statusCode(), res.body());
        return Json.parse(res.body(), JsonObject.class).get("accessToken").getAsString();
    }

    private static HttpResponse<String> post(String authorization, String kodQr) throws Exception {
        return send(anonymous, "POST", "/api/hulajnogi", authorization, Json.toJson(scooter(kodQr)), true);
    }

    private static Map<String, Object> scooter(String kodQr) {
        return Map.of("kodQr", kodQr, "modelId", 1, "strefaId", 1, "bateria", 90, "szerokosc", 52.1, "dlugosc", 21.0);
    }

    /** Token signed with {@code key} by Nimbus, so it is well formed and only the key is wrong. */
    private static String forged(byte[] key) throws Exception {
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), new JWTClaimsSet.Builder()
                .issuer(JwtService.ISSUER).audience(JwtService.AUDIENCE).subject("2")
                .expirationTime(new Date(System.currentTimeMillis() + 900_000)).build());
        jwt.sign(new MACSigner(key));
        return jwt.serialize();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }

    private static JsonObject error(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class).getAsJsonObject("blad");
    }

    private static void assertError(HttpResponse<String> res, int status, String kod) {
        assertEquals(status, res.statusCode(), res.body());
        assertEquals(kod, error(res).get("kod").getAsString());
    }

    private static void sql(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            ps.executeUpdate();
        }
    }

    private static byte[] bytes(int length, byte value) {
        byte[] bytes = new byte[length];
        Arrays.fill(bytes, value);
        return bytes;
    }
}
