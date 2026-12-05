package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** POST /api/reports, photo upload, GET /api/uploads/{name}, GET /api/me/reports, GET /api/me/last-scooter. */
class ReportsIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final byte[] JPEG = bytes(0xFF, 0xD8, 0xFF, 0xE0, 1, 2, 3, 4);
    private static final byte[] PNG = bytes(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 9, 9);

    private static TestDatabase db;
    private static TestServer server;
    private static final HttpClient ANON = HttpClient.newHttpClient();
    private static HttpClient anna;
    private static HttpClient bartek;
    private static HttpClient cezary; // never rode anything
    private static HttpClient serwisant;
    private static int bartekId;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        UserRepository users = new UserRepository();
        users.createUser("anna", PASSWORD, 0);
        users.createUser("bartek", PASSWORD, 0);
        users.createUser("cezary", PASSWORD, 0);
        users.createUser("serwisant", PASSWORD, 1);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            // 1 dostepna, 2 w_uzyciu, 3 w_serwisie, 4 zarezerwowana (bartek), 5 dostepna, 6 dostepna, 7 dostepna, 8 dostepna
            String[] statuses = {"dostepna", "w_uzyciu", "w_serwisie", "zarezerwowana", "dostepna", "dostepna",
                    "dostepna", "dostepna"};
            for (int i = 0; i < statuses.length; i++) {
                s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                        + "VALUES (" + (i + 1) + ", 'SC-00" + (i + 1) + "', 1, 1, 80, '" + statuses[i] + "', 52.2, 21.0)");
            }
            bartekId = id(s, "bartek");
            s.execute("UPDATE hulajnogi SET zarezerwowana_przez = " + bartekId + ", zarezerwowana_do = '2099-01-01T00:00:00' WHERE id = 4");
            int annaId = id(s, "anna");
            // anna: ride on scooter 5 (older) then 6 (newer), plus a cancelled ride on 7 (newest, must be ignored)
            s.execute("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, zakonczenie, status) VALUES "
                    + "(" + annaId + ", 5, '2026-01-01T10:00:00', '2026-01-01T10:10:00', 'zakonczony'), "
                    + "(" + annaId + ", 6, '2026-02-01T10:00:00', '2026-02-01T10:10:00', 'zakonczony'), "
                    + "(" + annaId + ", 7, '2026-03-01T10:00:00', NULL, 'anulowany')");
        }
        server = TestServer.start();
        anna = loggedIn("anna");
        bartek = loggedIn("bartek");
        cezary = loggedIn("cezary");
        serwisant = loggedIn("serwisant");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- POST /api/reports ------------------------------------------------------------------------------------

    @Test
    void createsReportByScooterId() throws Exception {
        var res = postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kategoria\":\"bateria\",\"opis\":\"  Szybko się rozładowuje \",\"niezdatna\":false}");
        assertEquals(201, res.statusCode(), res.body());
        JsonObject body = json(res);
        assertTrue(body.get("id").getAsInt() > 0);
        assertEquals(1, body.getAsJsonObject("hulajnoga").get("id").getAsInt());
        assertEquals("SC-001", body.getAsJsonObject("hulajnoga").get("kodQr").getAsString());
        assertEquals("bateria", body.get("kategoria").getAsString());
        assertEquals("Szybko się rozładowuje", body.get("opis").getAsString());
        assertFalse(body.get("niezdatna").getAsBoolean());
        assertEquals("sredni", body.get("priorytet").getAsString());
        assertEquals("nowe", body.get("status").getAsString());
        assertTrue(body.get("zdjecie").isJsonNull());
        assertTrue(body.get("utworzono").getAsString().matches("\\d{4}-\\d\\d-\\d\\dT\\d\\d:\\d\\d:\\d\\d"));
        assertEquals("dostepna", scooterStatus(1), "a plain report doesn't touch the scooter");
        // #41: the automatic rules run after a report is created, so even a plain report gets its naprawa task
        // (same priority, unassigned) – it does not change the scooter.
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE zgloszenie_id = " + body.get("id").getAsInt()
                + " AND typ = 'naprawa' AND status = 'otwarte' AND priorytet = 'sredni' AND przypisany_id IS NULL"));
    }

    @Test
    void createsReportByQrCode() throws Exception {
        var res = postJson(anna, "/api/reports", "{\"kodQr\":\"SC-008\",\"kategoria\":\"hamulec\",\"niezdatna\":false}");
        assertEquals(201, res.statusCode(), res.body());
        assertEquals(8, json(res).getAsJsonObject("hulajnoga").get("id").getAsInt());
        assertEquals("pilne", json(res).get("priorytet").getAsString());
        assertTrue(json(res).get("opis").isJsonNull());
    }

    @Test
    void unusableScooterGoesToServiceWithHistoryAndTask() throws Exception {
        var res = postJson(anna, "/api/reports", "{\"hulajnogaId\":4,\"kategoria\":\"opona\",\"opis\":\"Przebita\",\"niezdatna\":true}");
        assertEquals(201, res.statusCode(), res.body());
        int reportId = json(res).get("id").getAsInt();
        assertEquals("wysoki", json(res).get("priorytet").getAsString());
        assertEquals("w_serwisie", scooterStatus(4));
        assertEquals(1, count("SELECT COUNT(*) FROM hulajnogi WHERE id = 4 AND zarezerwowana_przez IS NULL AND zarezerwowana_do IS NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 4 "
                + "AND z_statusu = 'zarezerwowana' AND na_status = 'w_serwisie'"));
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE zgloszenie_id = " + reportId
                + " AND hulajnoga_id = 4 AND typ = 'naprawa' AND status = 'otwarte' AND priorytet = 'wysoki'"));
    }

    @Test
    void unusableReportKeepsScooterThatIsInUse() throws Exception {
        var res = postJson(anna, "/api/reports", "{\"hulajnogaId\":2,\"kategoria\":\"inne\",\"opis\":\"Kierownica luźna\",\"niezdatna\":true}");
        assertEquals(201, res.statusCode(), res.body());
        int reportId = json(res).get("id").getAsInt();
        assertEquals("w_uzyciu", scooterStatus(2));
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 2"));
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE zgloszenie_id = " + reportId), "task is still opened");
    }

    @Test
    void unusableReportOnScooterAlreadyInServiceWritesNoHistory() throws Exception {
        var res = postJson(anna, "/api/reports", "{\"hulajnogaId\":3,\"kategoria\":\"kod_qr\",\"niezdatna\":true}");
        assertEquals(201, res.statusCode(), res.body());
        assertEquals("wysoki", json(res).get("priorytet").getAsString());
        assertEquals("w_serwisie", scooterStatus(3));
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 3"));
    }

    @Test
    void rejectsInvalidReports() throws Exception {
        assertField(postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kategoria\":\"zepsute\"}"), "kategoria");
        assertField(postJson(anna, "/api/reports", "{\"hulajnogaId\":1}"), "kategoria");
        assertField(postJson(anna, "/api/reports", "{\"kategoria\":\"bateria\"}"), "hulajnogaId");
        assertField(postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kategoria\":\"inne\"}"), "opis");
        assertField(postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kategoria\":\"inne\",\"opis\":\"   \"}"), "opis");
        assertField(postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kategoria\":\"bateria\",\"opis\":\"" + "x".repeat(1001) + "\"}"), "opis");
        assertEquals(400, postJson(anna, "/api/reports", "{\"hulajnogaId\":\"abc\",\"kategoria\":\"bateria\"}").statusCode());
        assertEquals(400, postJson(anna, "/api/reports", "not json").statusCode());
        // exactly 1000 characters is fine
        assertEquals(201, postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kategoria\":\"inne\",\"opis\":\"" + "x".repeat(1000) + "\"}").statusCode());
    }

    @Test
    void unknownOrMismatchedScooter() throws Exception {
        assertEquals(404, postJson(anna, "/api/reports", "{\"hulajnogaId\":999,\"kategoria\":\"bateria\"}").statusCode());
        assertEquals(404, postJson(anna, "/api/reports", "{\"kodQr\":\"NOPE\",\"kategoria\":\"bateria\"}").statusCode());
        assertField(postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kodQr\":\"SC-005\",\"kategoria\":\"bateria\"}"), "kodQr");
        assertEquals(201, postJson(anna, "/api/reports", "{\"hulajnogaId\":1,\"kodQr\":\"SC-001\",\"kategoria\":\"bateria\"}").statusCode());
    }

    @Test
    void requiresLoginAndCsrfHeader() throws Exception {
        assertEquals(401, postJson(ANON, "/api/reports", "{\"hulajnogaId\":1,\"kategoria\":\"bateria\"}").statusCode());
        var noCsrf = anna.send(HttpRequest.newBuilder(server.uri("/api/reports")).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"hulajnogaId\":1,\"kategoria\":\"bateria\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, noCsrf.statusCode());
    }

    // ---- photo upload -----------------------------------------------------------------------------------------

    @Test
    void ownerUploadsPhotoAndFetchesIt() throws Exception {
        int id = createReport(anna, 5);
        var res = upload(anna, id, "image/jpeg", JPEG);
        assertEquals(200, res.statusCode(), res.body());
        String name = json(res).get("zdjecie").getAsString();
        assertTrue(name.matches("[a-f0-9-]+\\.jpg"), name);
        assertTrue(Files.isRegularFile(uploadsDir().resolve(name)));

        var file = getBytes(anna, "/api/uploads/" + name);
        assertEquals(200, file.statusCode());
        assertEquals("image/jpeg", file.headers().firstValue("Content-Type").orElse(""));
        assertArrayEquals(JPEG, file.body());
        assertEquals(200, getBytes(serwisant, "/api/uploads/" + name).statusCode(), "staff may read");
        assertEquals(403, getBytes(bartek, "/api/uploads/" + name).statusCode(), "other clients may not");
        assertEquals(401, getBytes(ANON, "/api/uploads/" + name).statusCode());

        // replacing the photo removes the old file and switches to the new type
        var second = upload(anna, id, "image/png", PNG);
        assertEquals(200, second.statusCode(), second.body());
        String png = json(second).get("zdjecie").getAsString();
        assertTrue(png.endsWith(".png"));
        assertFalse(Files.exists(uploadsDir().resolve(name)));
        assertEquals("image/png", getBytes(anna, "/api/uploads/" + png).headers().firstValue("Content-Type").orElse(""));
    }

    @Test
    void photoIsOwnerOrStaffOnly() throws Exception {
        int id = createReport(anna, 5);
        assertEquals(403, upload(bartek, id, "image/jpeg", JPEG).statusCode());
        assertEquals(401, upload(ANON, id, "image/jpeg", JPEG).statusCode());
        assertEquals(404, upload(anna, 99999, "image/jpeg", JPEG).statusCode());
        assertEquals(200, upload(serwisant, id, "image/jpeg", JPEG).statusCode());
    }

    @Test
    void photoValidation() throws Exception {
        int id = createReport(anna, 6);
        // wrong declared type
        assertField(upload(anna, id, "image/gif", JPEG), "zdjecie");
        assertField(upload(anna, id, "text/html", JPEG), "zdjecie");
        // right declared type, wrong bytes
        assertField(upload(anna, id, "image/jpeg", "<html>not an image</html>".getBytes(StandardCharsets.UTF_8)), "zdjecie");
        assertField(upload(anna, id, "image/png", JPEG), "zdjecie");
        assertField(upload(anna, id, "image/jpeg", new byte[0]), "zdjecie");
        // too large (> 5 MB)
        byte[] big = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(JPEG, 0, big, 0, JPEG.length);
        assertField(upload(anna, id, "image/jpeg", big), "zdjecie");
        // exactly 5 MB passes
        byte[] max = Arrays.copyOf(big, 5 * 1024 * 1024);
        assertEquals(200, upload(anna, id, "image/jpeg", max).statusCode());
        // missing part / wrong content type
        var json = postJson(anna, "/api/reports/" + id + "/photo", "{}");
        assertEquals(400, json.statusCode());
    }

    @Test
    void uploadNamesAreValidatedAndFilenameIsNeverTrusted() throws Exception {
        int id = createReport(anna, 6);
        var res = uploadNamed(anna, id, "../../evil.jpg", "image/jpeg", JPEG);
        assertEquals(200, res.statusCode(), res.body());
        String name = json(res).get("zdjecie").getAsString();
        assertFalse(name.contains("evil"));
        assertTrue(Files.isRegularFile(uploadsDir().resolve(name)));

        for (String evil : new String[] {"..%2F..%2Ftest.db", "..%5C..%5Ctest.db", "%2e%2e/test.db"}) {
            int status = getBytes(anna, "/api/uploads/" + evil).statusCode(); // Tomcat may answer 400 itself
            assertTrue(status == 400 || status == 404, evil + " → " + status);
        }
        assertEquals(404, getBytes(anna, "/api/uploads/evil.gif").statusCode());
        assertEquals(404, getBytes(anna, "/api/uploads/UPPER.jpg").statusCode());
        assertEquals(404, getBytes(anna, "/api/uploads/" + "a".repeat(100) + ".jpg").statusCode());
        assertEquals(404, getBytes(anna, "/api/uploads/" + name + "/x").statusCode());
        assertEquals(404, getBytes(anna, "/api/uploads/").statusCode());
        // well-formed but unknown name: staff get 404 (file missing), clients 403 (not theirs)
        assertEquals(404, getBytes(serwisant, "/api/uploads/aaaaaaaa-0000.jpg").statusCode());
        assertEquals(403, getBytes(anna, "/api/uploads/aaaaaaaa-0000.jpg").statusCode());
    }

    // ---- my reports / last scooter ----------------------------------------------------------------------------

    @Test
    void myReportsAreNewestFirstAndPrivate() throws Exception {
        int first = createReport(cezary, 1);
        int second = createReport(cezary, 5);
        int third = createReport(cezary, 6);
        createReport(bartek, 1);

        var res = get(cezary, "/api/me/reports");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject body = json(res);
        assertEquals(3, body.get("razem").getAsInt());
        var items = body.getAsJsonArray("elementy");
        assertEquals(third, items.get(0).getAsJsonObject().get("id").getAsInt());
        assertEquals(second, items.get(1).getAsJsonObject().get("id").getAsInt());
        assertEquals(first, items.get(2).getAsJsonObject().get("id").getAsInt());
        assertEquals("nowe", items.get(0).getAsJsonObject().get("status").getAsString());
        assertEquals("SC-006", items.get(0).getAsJsonObject().getAsJsonObject("hulajnoga").get("kodQr").getAsString());

        // status reflects later changes
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE zgloszenia SET status = 'rozwiazane' WHERE id = " + first);
        }
        assertEquals("rozwiazane", json(get(cezary, "/api/me/reports")).getAsJsonArray("elementy").get(2)
                .getAsJsonObject().get("status").getAsString());

        var paged = json(get(cezary, "/api/me/reports?strona=2&liczba=2"));
        assertEquals(1, paged.getAsJsonArray("elementy").size());
        assertEquals(first, paged.getAsJsonArray("elementy").get(0).getAsJsonObject().get("id").getAsInt());
        assertEquals(400, get(cezary, "/api/me/reports?liczba=0").statusCode());
        assertEquals(401, get(ANON, "/api/me/reports").statusCode());
    }

    @Test
    void lastScooterIsTheLatestNonCancelledRide() throws Exception {
        var res = get(anna, "/api/me/last-scooter");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals(6, json(res).get("id").getAsInt());
        assertEquals("SC-006", json(res).get("kodQr").getAsString());

        assertEquals(204, get(bartek, "/api/me/last-scooter").statusCode());
        assertEquals(401, get(ANON, "/api/me/last-scooter").statusCode());
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static int createReport(HttpClient client, int scooterId) throws Exception {
        var res = postJson(client, "/api/reports", "{\"hulajnogaId\":" + scooterId + ",\"kategoria\":\"bateria\"}");
        assertEquals(201, res.statusCode(), res.body());
        return json(res).get("id").getAsInt();
    }

    private static void assertField(HttpResponse<String> res, String field) {
        assertEquals(400, res.statusCode(), res.body());
        JsonObject error = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", error.get("kod").getAsString());
        assertTrue(error.getAsJsonObject("pola").has(field), "pola should contain " + field + ": " + res.body());
    }

    private static HttpResponse<String> upload(HttpClient client, int reportId, String type, byte[] data) throws Exception {
        return uploadNamed(client, reportId, "foto.bin", type, data);
    }

    private static HttpResponse<String> uploadNamed(HttpClient client, int reportId, String filename, String type,
                                                    byte[] data) throws Exception {
        String boundary = "----scootify" + System.nanoTime();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        out.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"zdjecie\"; filename=\"" + filename
                + "\"\r\nContent-Type: " + type + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(data);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return client.send(HttpRequest.newBuilder(server.uri("/api/reports/" + reportId + "/photo"))
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postJson(HttpClient client, String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path))
                .header("X-Requested-With", "XMLHttpRequest").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<byte[]> getBytes(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static HttpClient loggedIn(String login) throws Exception {
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var res = client.send(HttpRequest.newBuilder(server.uri("/api/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Requested-With", "XMLHttpRequest")
                .POST(HttpRequest.BodyPublishers.ofString("{\"login\":\"" + login + "\",\"haslo\":\"" + PASSWORD + "\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), "login failed for " + login);
        return client;
    }

    private static Path uploadsDir() {
        return db.file().getParent().resolve("uploads");
    }

    private static int id(Statement s, String login) throws Exception {
        try (ResultSet rs = s.executeQuery("SELECT id FROM uzytkownicy WHERE login = '" + login + "'")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static String scooterStatus(int id) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT status FROM hulajnogi WHERE id = " + id)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static int count(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (byte) values[i];
        return out;
    }
}
