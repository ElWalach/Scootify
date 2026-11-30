package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;

import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.Statement;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ApiFoundationIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static TestDatabase db;
    private static Tomcat tomcat;
    private static final HttpClient ANON = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

    /** Stands in for the real endpoints of later issues: answers 200 for whatever the filter lets through. */
    static class OkServlet extends ApiServlet {
        @Override
        protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
            Json.write(resp, 200, Map.of("ok", true));
        }
    }

    private static URI uri(String path) {
        return URI.create("http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + TestServer.CONTEXT_PATH + path);
    }

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        UserRepository users = new UserRepository();
        users.createUser("klient", PASSWORD, 0);
        users.createUser("serwisant", PASSWORD, 1);
        users.createUser("admin", PASSWORD, 2);
        users.createUser("zablokowany", PASSWORD, 0);
        tomcat = TestServer.startTomcat(0);
        // The embedded Tomcat has no default servlet, so unmapped URLs never reach the filter: map the prefixes.
        Context ctx = (Context) tomcat.getHost().findChild(TestServer.CONTEXT_PATH);
        Tomcat.addServlet(ctx, "ok", new OkServlet());
        for (String prefix : new String[] {"me", "rides", "service", "admin"}) {
            ctx.addServletMappingDecoded("/api/" + prefix + "/*", "ok");
        }
    }

    @AfterAll
    static void stop() throws Exception {
        tomcat.stop();
        tomcat.destroy();
        db.close();
    }

    private static HttpClient loggedIn(String login) throws Exception {
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var res = client.send(HttpRequest.newBuilder(uri("/logowanie"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("login=" + login + "&haslo=" + PASSWORD)).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(302, res.statusCode());
        assertTrue(res.headers().firstValue("Location").orElse("").endsWith("/hulajnogi"), "login failed for " + login);
        return client;
    }

    private static HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(HttpClient client, String path, boolean csrf) throws Exception {
        var b = HttpRequest.newBuilder(uri(path)).POST(HttpRequest.BodyPublishers.noBody());
        if (csrf) b.header("X-Requested-With", "XMLHttpRequest");
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String errorCode(HttpResponse<String> res) {
        JsonObject blad = Json.parse(res.body(), JsonObject.class).getAsJsonObject("blad");
        return blad.get("kod").getAsString();
    }

    @Test
    void healthIsPublicJsonWithNoStore() throws Exception {
        var res = get(ANON, "/api/health");
        assertEquals(200, res.statusCode());
        assertTrue(res.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertEquals("no-store", res.headers().firstValue("Cache-Control").orElse(""));
        JsonObject body = Json.parse(res.body(), JsonObject.class);
        assertEquals("ok", body.get("status").getAsString());
        assertEquals(HealthServlet.VERSION, body.get("wersja").getAsString());
        assertTrue(body.get("schemat").getAsInt() >= 1);
    }

    @Test
    void healthReportsSchemaVersionTableWhenPresent() throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("CREATE TABLE IF NOT EXISTS schema_version (version INTEGER PRIMARY KEY, opis TEXT, zastosowano TEXT)");
            s.execute("INSERT OR REPLACE INTO schema_version VALUES (7, 'x', 'x')");
        }
        try {
            var body = Json.parse(get(ANON, "/api/health").body(), JsonObject.class);
            assertEquals(7, body.get("schemat").getAsInt());
        } finally {
            try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
                s.execute("DROP TABLE schema_version");
            }
        }
    }

    @Test
    void mutatingRequestWithoutCsrfHeaderIs403() throws Exception {
        var res = post(ANON, "/api/health", false);
        assertEquals(403, res.statusCode());
        assertEquals("BRAK_UPRAWNIEN", errorCode(res));
        // with the header the filter lets it through (health only supports GET → 405)
        assertEquals(405, post(ANON, "/api/health", true).statusCode());
    }

    @Test
    void protectedPrefixesRequireLogin() throws Exception {
        for (String path : new String[] {"/api/me/x", "/api/rides/x", "/api/service/x", "/api/admin/x"}) {
            var res = get(ANON, path);
            assertEquals(401, res.statusCode(), path);
            assertEquals("NIEZALOGOWANY", errorCode(res));
        }
    }

    @Test
    void roleGuardByPrefix() throws Exception {
        HttpClient klient = loggedIn("klient");
        HttpClient serwisant = loggedIn("serwisant");
        HttpClient admin = loggedIn("admin");

        assertEquals(403, get(klient, "/api/admin/x").statusCode());
        assertEquals(403, get(klient, "/api/service/x").statusCode());
        assertEquals(403, get(serwisant, "/api/admin/x").statusCode());
        assertEquals("BRAK_UPRAWNIEN", errorCode(get(serwisant, "/api/admin/x")));
        // allowed → passes the filter and reaches the servlet
        assertEquals(200, get(klient, "/api/me/x").statusCode());
        assertEquals(200, get(serwisant, "/api/service/x").statusCode());
        assertEquals(200, get(admin, "/api/service/x").statusCode());
        assertEquals(200, get(admin, "/api/admin/x").statusCode());
    }

    @Test
    void blockedUserGets403EverywhereUnderApi() throws Exception {
        HttpClient client = loggedIn("zablokowany");
        assertEquals(200, get(client, "/api/health").statusCode());
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = 'zablokowany'");
        }
        for (String path : new String[] {"/api/health", "/api/me/x"}) {
            var res = get(client, path);
            assertEquals(403, res.statusCode(), path);
            assertEquals("BRAK_UPRAWNIEN", errorCode(res));
        }
    }

    @Test
    void legacyServletsAreUntouched() throws Exception {
        var res = get(ANON, "/logowanie");
        assertEquals(200, res.statusCode());
        assertTrue(res.headers().firstValue("Cache-Control").isEmpty());
        // legacy POST without the CSRF header still works as before (redirect with error)
        var bad = ANON.send(HttpRequest.newBuilder(uri("/logowanie"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("login=x&haslo=y")).build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(302, bad.statusCode());
    }
}
