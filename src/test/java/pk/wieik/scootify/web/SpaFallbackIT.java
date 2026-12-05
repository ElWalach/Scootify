package pk.wieik.scootify.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The WAR serves the SPA: deep links fall back to index.html, while the API and static files are untouched. */
class SpaFallbackIT {
    private static final String MARKER = "fake-spa-index";
    @TempDir
    static Path webapp;
    private static TestDatabase db;
    private static TestServer server;

    @BeforeAll
    static void start() throws Exception {
        Files.writeString(webapp.resolve("index.html"), "<!doctype html><title>" + MARKER + "</title>");
        Files.createDirectories(webapp.resolve("assets"));
        Files.writeString(webapp.resolve("assets/app.js"), "console.log('static');");
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        server = TestServer.start(webapp);
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    private static HttpResponse<String> get(String path, String accept) throws Exception {
        var req = HttpRequest.newBuilder(server.uri(path)).GET();
        if (accept != null) req.header("Accept", accept);
        return server.client().send(req.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static boolean isSpaShell(HttpResponse<String> res) {
        return res.statusCode() == 200 && res.body().contains(MARKER);
    }

    @Test
    void deepLinkReturnsTheSpaShell() throws Exception {
        var res = get("/app/portfel", "text/html,application/xhtml+xml,*/*;q=0.8");
        assertEquals(200, res.statusCode());
        assertTrue(res.body().contains(MARKER));
    }

    @Test
    void rootAndLegacyRouteNamesAlsoReturnTheSpaShell() throws Exception {
        assertTrue(isSpaShell(get("/", "text/html")));
        assertTrue(isSpaShell(get("/logowanie", "text/html")));
        assertTrue(isSpaShell(get("/admin/flota/12", "text/html")));
    }

    @Test
    void healthStillReturnsJson() throws Exception {
        var res = get("/api/health", "application/json");
        assertEquals(200, res.statusCode());
        assertTrue(res.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertTrue(res.body().contains("\"status\":\"ok\""));
        assertFalse(res.body().contains(MARKER));
    }

    @Test
    void unknownApiPathsNeverFallBackToTheShell() throws Exception {
        assertFalse(isSpaShell(get("/api/nie-ma-takiej-sciezki", "text/html")));
        assertFalse(isSpaShell(get("/api", "text/html")));
    }

    @Test
    void requestsWithoutHtmlAcceptOrWithAFileExtensionAreNotRewritten() throws Exception {
        assertFalse(isSpaShell(get("/app/portfel", "application/json")));
        assertFalse(isSpaShell(get("/app/portfel", null)));
        assertFalse(isSpaShell(get("/assets/brak.js", "text/html")));
    }

    @Test
    void staticAssetsAreServedAsThemselves() throws Exception {
        var res = get("/assets/app.js", "*/*");
        assertEquals(200, res.statusCode());
        assertEquals("console.log('static');", res.body());
    }

    @Test
    void onlyGetIsRewritten() throws Exception {
        var req = HttpRequest.newBuilder(server.uri("/app/portfel"))
                .header("Accept", "text/html")
                .header("X-Requested-With", "XMLHttpRequest")
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        var res = server.client().send(req, HttpResponse.BodyHandlers.ofString());
        assertFalse(res.statusCode() == 200 && res.body().contains(MARKER));
    }
}
