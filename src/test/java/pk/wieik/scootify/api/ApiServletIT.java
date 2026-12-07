package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ApiServlet behaviour, exercised through a throwaway servlet registered on the embedded Tomcat. */
class ApiServletIT {
    private static TestDatabase db;
    private static Tomcat tomcat;
    private static final HttpClient CLIENT = HttpClient.newHttpClient();

    record Echo(String nazwa) {}

    static class ProbeServlet extends ApiServlet {
        @Override
        protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
            List<String> seg = pathSegments(req);
            switch (seg.isEmpty() ? "" : seg.get(0)) {
                case "boom" -> throw new IllegalStateException("secret-internal-detail");
                case "checked" -> throw new java.io.FileNotFoundException("/etc/secret-path");
                case "conflict" -> throw ApiException.konflikt("Hulajnoga jest już zajęta.");
                case "item" -> Json.write(resp, 200, Map.of("id", pathInt(seg, 1)));
                case "page" -> Json.write(resp, 200, Page.of(List.of(), PageRequest.from(req), 0));
                case "int" -> Json.write(resp, 200, Map.of("v", requiredIntParam(req, "v", 1, 10)));
                default -> throw ApiException.nieZnaleziono("Brak.");
            }
        }

        @Override
        protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
            Echo echo = Json.read(req, Echo.class);
            Json.write(resp, 201, echo);
        }
    }

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        tomcat = TestServer.startTomcat(0);
        Context ctx = (Context) tomcat.getHost().findChild(TestServer.CONTEXT_PATH);
        Tomcat.addServlet(ctx, "probe", new ProbeServlet());
        ctx.addServletMappingDecoded("/api/probe/*", "probe");
    }

    @AfterAll
    static void stop() throws Exception {
        tomcat.stop();
        tomcat.destroy();
        db.close();
    }

    private static URI uri(String path) {
        return URI.create("http://127.0.0.1:" + tomcat.getConnector().getLocalPort() + TestServer.CONTEXT_PATH + path);
    }

    private static HttpResponse<String> get(String path) throws Exception {
        return CLIENT.send(HttpRequest.newBuilder(uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> post(String body, String contentType) throws Exception {
        var b = HttpRequest.newBuilder(uri("/api/probe/echo")).header("X-Requested-With", "XMLHttpRequest")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (contentType != null) b.header("Content-Type", contentType);
        return CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonObject blad(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class).getAsJsonObject("blad");
    }

    @Test
    void unknownExceptionBecomes500EnvelopeWithoutLeaks() throws Exception {
        for (String path : new String[] {"/api/probe/boom", "/api/probe/checked"}) {
            var res = get(path);
            assertEquals(500, res.statusCode());
            assertEquals("BLAD_SERWERA", blad(res).get("kod").getAsString());
            assertFalse(res.body().contains("secret"), res.body());
            assertFalse(res.body().contains("at pk.wieik"), res.body());
            assertEquals("no-store", res.headers().firstValue("Cache-Control").orElse(""));
        }
    }

    @Test
    void apiExceptionBecomesEnvelope() throws Exception {
        var res = get("/api/probe/conflict");
        assertEquals(409, res.statusCode());
        assertEquals("KONFLIKT", blad(res).get("kod").getAsString());
        assertEquals("Hulajnoga jest już zajęta.", blad(res).get("komunikat").getAsString());
        assertTrue(blad(res).has("pola"));
        assertTrue(res.headers().firstValue("Content-Type").orElse("").contains("UTF-8"));
    }

    @Test
    void pathAndQueryParams() throws Exception {
        assertEquals(200, get("/api/probe/item/123").statusCode());
        assertEquals(404, get("/api/probe/item/abc").statusCode());
        assertEquals(404, get("/api/probe/item").statusCode());
        assertEquals(200, get("/api/probe/int?v=5").statusCode());
        var bad = get("/api/probe/int?v=99");
        assertEquals(400, bad.statusCode());
        assertTrue(blad(bad).getAsJsonObject("pola").has("v"));
        assertEquals(400, get("/api/probe/int").statusCode());
    }

    @Test
    void paginationValidation() throws Exception {
        var ok = get("/api/probe/page?strona=2&liczba=5");
        assertEquals(200, ok.statusCode());
        JsonObject page = Json.parse(ok.body(), JsonObject.class);
        assertEquals(2, page.get("strona").getAsInt());
        assertEquals(5, page.get("liczba").getAsInt());
        assertEquals(0, page.get("razem").getAsInt());
        assertEquals(400, get("/api/probe/page?liczba=101").statusCode());
        assertEquals(400, get("/api/probe/page?strona=0").statusCode());
    }

    @Test
    void jsonBodyHandling() throws Exception {
        var ok = post("{\"nazwa\":\"Zażółć\"}", "application/json; charset=UTF-8");
        assertEquals(201, ok.statusCode());
        assertEquals("Zażółć", Json.parse(ok.body(), Echo.class).nazwa());

        assertEquals(400, post("{broken", "application/json").statusCode());
        var wrongType = post("{\"nazwa\":\"x\"}", "text/plain");
        assertEquals(415, wrongType.statusCode());
        assertEquals("NIEOBSLUGIWANY_TYP", blad(wrongType).get("kod").getAsString());
        assertEquals(415, post("{}", null).statusCode());
    }

    @Test
    void bodyLargerThanOneMebibyteIs413() throws Exception {
        String huge = "{\"nazwa\":\"" + "a".repeat(1_048_577) + "\"}";
        var res = post(huge, "application/json");
        assertEquals(413, res.statusCode());
        assertEquals("ZA_DUZE_ZADANIE", blad(res).get("kod").getAsString());
    }

    @Test
    void unsupportedMethodIs405Envelope() throws Exception {
        var res = CLIENT.send(HttpRequest.newBuilder(uri("/api/probe/x")).header("X-Requested-With", "XMLHttpRequest")
                .DELETE().build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(405, res.statusCode());
        assertEquals("METODA_NIEDOZWOLONA", blad(res).get("kod").getAsString());
    }
}
