package pk.wieik.scootify.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LegacyLoginIT {
    private static TestDatabase db;
    private static TestServer server;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        server = TestServer.start();
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    private HttpResponse<String> send(HttpRequest req) throws Exception {
        return server.client().send(req, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void loginPageIsServed() throws Exception {
        var res = send(HttpRequest.newBuilder(server.uri("/logowanie")).GET().build());
        assertEquals(200, res.statusCode());
    }

    @Test
    void badCredentialsRedirectWithError() throws Exception {
        var req = HttpRequest.newBuilder(server.uri("/logowanie"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("login=nobody&haslo=wrong-password-1&password=wrong-password-1"))
                .build();
        var res = send(req);
        assertEquals(302, res.statusCode());
        assertTrue(res.headers().firstValue("Location").orElse("").endsWith("/scootify/logowanie?blad=1"));
    }

    @Test
    void scootersWithoutSessionRedirectToLogin() throws Exception {
        var res = send(HttpRequest.newBuilder(server.uri("/hulajnogi")).GET().build());
        assertEquals(302, res.statusCode());
        assertTrue(res.headers().firstValue("Location").orElse("").endsWith("/scootify/logowanie"));
    }
}
