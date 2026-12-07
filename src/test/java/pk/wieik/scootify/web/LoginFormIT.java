package pk.wieik.scootify.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code POST /logowanie}: the classic form login next to the JSON API; {@code GET} is left to the SPA filter. */
class LoginFormIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String FORM = "application/x-www-form-urlencoded";
    private static final String MARKER = "SPA-LOGIN-PAGE";
    @TempDir
    static Path webapp;
    private static TestDatabase db;
    private static TestServer server;

    @BeforeAll
    static void start() throws Exception {
        Files.writeString(webapp.resolve("index.html"), "<!doctype html><title>" + MARKER + "</title>");
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        new UserRepository().createUser("klient", PASSWORD, 0);
        server = TestServer.start(webapp);
    }

    @Test
    void browserGetServesReactLoginPage() throws Exception {
        var res = newClient().send(HttpRequest.newBuilder(server.uri("/logowanie"))
                .header("Accept", "text/html").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), res.body());
        assertTrue(res.body().contains(MARKER), res.body());
    }

    @Test
    void nonHtmlGetIsNotA500() throws Exception {
        var res = newClient().send(HttpRequest.newBuilder(server.uri("/logowanie"))
                .header("Accept", "application/json").GET().build(), HttpResponse.BodyHandlers.ofString());
        assertNotEquals(500, res.statusCode(), res.body());
        assertEquals(405, res.statusCode());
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

    private static String ownOrigin() {
        return "http://127.0.0.1:" + server.port();
    }

    private static HttpResponse<String> post(HttpClient client, String body, String contentType, String origin)
            throws Exception {
        var b = HttpRequest.newBuilder(server.uri("/logowanie")).header("Content-Type", contentType);
        if (origin != null) b.header("Origin", origin);
        b.POST(HttpRequest.BodyPublishers.ofString(body));
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void correctLoginRedirectsToAppAndSetsSessionCookie() throws Exception {
        HttpClient client = newClient();
        var res = post(client, "login=klient&haslo=" + PASSWORD, FORM, ownOrigin());
        assertEquals(303, res.statusCode(), res.body());
        assertEquals("/scootify/app", res.headers().firstValue("Location").orElseThrow());
        boolean hasSession = ((CookieManager) client.cookieHandler().orElseThrow()).getCookieStore().getCookies()
                .stream().anyMatch(c -> c.getName().equals("JSESSIONID"));
        assertTrue(hasSession, "JSESSIONID cookie");

        var me = client.send(HttpRequest.newBuilder(server.uri("/api/auth/me")).GET().build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, me.statusCode(), me.body());
        assertTrue(me.body().contains("\"login\":\"klient\""), me.body());
    }

    @Test
    void wrongPasswordRedirectsBackWithError() throws Exception {
        var res = post(newClient(), "login=klient&haslo=zle-haslo-123", FORM, ownOrigin());
        assertEquals(303, res.statusCode());
        assertEquals("/scootify/logowanie?blad=1", res.headers().firstValue("Location").orElseThrow());
    }

    @Test
    void foreignOriginIs403() throws Exception {
        var res = post(newClient(), "login=klient&haslo=" + PASSWORD, FORM, "http://evil.example");
        assertEquals(403, res.statusCode());
    }

    @Test
    void jsonContentTypeIs415() throws Exception {
        var res = post(newClient(), "{\"login\":\"klient\",\"haslo\":\"" + PASSWORD + "\"}", "application/json",
                ownOrigin());
        assertEquals(415, res.statusCode());
    }
}
