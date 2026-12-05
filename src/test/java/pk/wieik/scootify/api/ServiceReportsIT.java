package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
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
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code PATCH /api/service/reports/{id}}: taking, repairing and finishing a fault report, ownership between serwisanci
 * and the scooter release that follows a finished repair. Each test builds its own scooter and reports.
 */
class ServiceReportsIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String CREATED = "2026-05-01T08:00:00";
    private static final double[] IN_PARKING = {52.23, 21.01};
    private static final String PARKING_POLYGON = "[[52.225,21.005],[52.225,21.015],[52.235,21.015],[52.235,21.005]]";

    private static TestDatabase db;
    private static TestServer server;
    private static final HttpClient ANON = HttpClient.newHttpClient();
    private static HttpClient kasia;
    private static HttpClient marek;
    private static HttpClient anna;
    private static int kasiaId;
    private static int marekId;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        UserRepository users = new UserRepository();
        users.createUser("kasia", PASSWORD, 1);
        users.createUser("marek", PASSWORD, 1);
        users.createUser("anna", PASSWORD, 0);
        kasiaId = Integer.parseInt(text("SELECT id FROM uzytkownicy WHERE login = 'kasia'"));
        marekId = Integer.parseInt(text("SELECT id FROM uzytkownicy WHERE login = 'marek'"));
        exec("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        exec("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', ?)", PARKING_POLYGON);
        server = TestServer.start();
        kasia = loggedIn("kasia");
        marek = loggedIn("marek");
        anna = loggedIn("anna");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- roles and validation ---------------------------------------------------------------------------------

    @Test
    void reportActionsAreForServiceStaffOnly() throws Exception {
        int s = scooter("QR-RPT-ROLES", 80, "w_serwisie");
        int r = report(s, "opona", "nowe", null);
        assertEquals(401, patch(ANON, "/api/service/reports/" + r, "{\"status\":\"przyjete\"}").statusCode());
        assertEquals(403, patch(anna, "/api/service/reports/" + r, "{\"status\":\"przyjete\"}").statusCode());
        assertEquals(403, patchWithoutCsrf(kasia, "/api/service/reports/" + r).statusCode());
        assertEquals("nowe", text("SELECT status FROM zgloszenia WHERE id = " + r), "nothing changed");
    }

    @Test
    void rejectsUnknownStatusesLongNotesAndMissingReports() throws Exception {
        int s = scooter("QR-RPT-VALID", 80, "w_serwisie");
        int r = report(s, "opona", "nowe", null);
        assertField(patch(kasia, "/api/service/reports/" + r, "{}"), "status");
        assertField(patch(kasia, "/api/service/reports/" + r, "{\"status\":\"zamkniete\"}"), "status");
        assertField(patch(kasia, "/api/service/reports/" + r, "{\"status\":5}"), "status");
        assertField(patch(kasia, "/api/service/reports/" + r,
                "{\"status\":\"przyjete\",\"notatka\":\"" + "x".repeat(501) + "\"}"), "notatka");
        assertEquals(404, patch(kasia, "/api/service/reports/999999", "{\"status\":\"przyjete\"}").statusCode());
        assertEquals(404, patch(kasia, "/api/service/reports/abc", "{\"status\":\"przyjete\"}").statusCode());
    }

    // ---- workflow ---------------------------------------------------------------------------------------------

    @Test
    void takingRepairingAndFinishingAReportFreesTheScooter() throws Exception {
        int s = scooter("QR-RPT-FLOW", 80, "w_serwisie");
        int r = report(s, "opona", "nowe", null);
        int naprawa = repairTask(s, r, "otwarte");

        assertEquals(409, patch(kasia, "/api/service/reports/" + r, "{\"status\":\"w_naprawie\"}").statusCode(),
                "a new report must be taken first");

        HttpResponse<String> taken = patch(kasia, "/api/service/reports/" + r, "{\"status\":\"przyjete\"}");
        assertEquals(200, taken.statusCode(), taken.body());
        assertEquals("przypisane", json(taken).get("status").getAsString());
        assertEquals(kasiaId, json(taken).getAsJsonObject("przypisany").get("id").getAsInt());
        assertEquals(kasiaId, Integer.parseInt(text("SELECT przypisany_id FROM zadania_serwisowe WHERE id = " + naprawa)),
                "the repair task follows the assignee");
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zgloszenie' AND encja_id = " + r
                + " AND z_statusu = 'nowe' AND na_status = 'przypisane' AND zmienil_id = " + kasiaId));

        assertEquals(409, patch(kasia, "/api/service/reports/" + r, "{\"status\":\"przyjete\"}").statusCode());
        assertEquals(403, patch(marek, "/api/service/reports/" + r, "{\"status\":\"w_naprawie\"}").statusCode(),
                "someone else's report");

        HttpResponse<String> repairing = patch(kasia, "/api/service/reports/" + r,
                "{\"status\":\"w_naprawie\",\"notatka\":\"Czeka na część\"}");
        assertEquals(200, repairing.statusCode(), repairing.body());
        assertEquals("w_naprawie", json(repairing).get("status").getAsString());

        HttpResponse<String> done = patch(kasia, "/api/service/reports/" + r,
                "{\"status\":\"naprawione\",\"notatka\":\"Wymieniono oponę\"}");
        assertEquals(200, done.statusCode(), done.body());
        JsonObject detail = json(done);
        assertEquals("rozwiazane", detail.get("status").getAsString());
        JsonArray history = detail.getAsJsonArray("historia");
        assertEquals("Wymieniono oponę", history.get(history.size() - 1).getAsJsonObject().get("notatka").getAsString());

        assertEquals("wykonane", text("SELECT status FROM zadania_serwisowe WHERE id = " + naprawa));
        assertEquals("dostepna", text("SELECT status FROM hulajnogi WHERE id = " + s), "the repaired scooter is free");
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = " + s
                + " AND z_statusu = 'w_serwisie' AND na_status = 'dostepna' AND notatka = 'Zgłoszenie #" + r
                + " rozwiązane'"));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zadanie' AND encja_id = " + naprawa
                + " AND na_status = 'wykonane'"));

        assertEquals(409, patch(kasia, "/api/service/reports/" + r, "{\"status\":\"naprawione\"}").statusCode(),
                "a resolved report is reopened by an administrator only");
    }

    @Test
    void theScooterStaysInServiceWhileAnotherReportIsOpen() throws Exception {
        int s = scooter("QR-RPT-TWO", 80, "w_serwisie");
        int first = report(s, "opona", "przypisane", kasiaId);
        int second = report(s, "oswietlenie", "przypisane", kasiaId);

        assertEquals(200, patch(kasia, "/api/service/reports/" + first, "{\"status\":\"w_naprawie\"}").statusCode());
        assertEquals(200, patch(kasia, "/api/service/reports/" + first, "{\"status\":\"naprawione\"}").statusCode());
        assertEquals("w_serwisie", text("SELECT status FROM hulajnogi WHERE id = " + s),
                "another report of the scooter is still open");

        assertEquals(200, patch(kasia, "/api/service/reports/" + second, "{\"status\":\"w_naprawie\"}").statusCode());
        assertEquals(200, patch(kasia, "/api/service/reports/" + second, "{\"status\":\"naprawione\"}").statusCode());
        assertEquals("dostepna", text("SELECT status FROM hulajnogi WHERE id = " + s));
    }

    @Test
    void aLowBatteryScooterGoesToChargingAfterRepair() throws Exception {
        int s = scooter("QR-RPT-LOW", 15, "w_serwisie");
        int r = report(s, "bateria", "przypisane", kasiaId);
        assertEquals(200, patch(kasia, "/api/service/reports/" + r, "{\"status\":\"w_naprawie\"}").statusCode());
        assertEquals(200, patch(kasia, "/api/service/reports/" + r, "{\"status\":\"naprawione\"}").statusCode());
        assertEquals("do_naladowania", text("SELECT status FROM hulajnogi WHERE id = " + s));
    }

    @Test
    void aReportInRepairThatIsNotYoursCannotBeFinished() throws Exception {
        int s = scooter("QR-RPT-OWN", 80, "w_serwisie");
        int r = report(s, "hamulec", "w_naprawie", marekId);
        assertEquals(403, patch(kasia, "/api/service/reports/" + r, "{\"status\":\"naprawione\"}").statusCode());
        assertEquals(403, patch(kasia, "/api/service/reports/" + r, "{\"status\":\"przyjete\"}").statusCode());
        assertEquals("w_naprawie", text("SELECT status FROM zgloszenia WHERE id = " + r));
        assertEquals("w_serwisie", text("SELECT status FROM hulajnogi WHERE id = " + s));
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static void assertField(HttpResponse<String> res, String field) {
        assertEquals(400, res.statusCode(), res.body());
        JsonObject error = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", error.get("kod").getAsString());
        assertTrue(error.getAsJsonObject("pola").has(field), "pola should contain " + field + ": " + res.body());
    }

    private static int scooter(String qr, int battery, String status) throws Exception {
        return insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                + "VALUES (?, 1, 1, ?, ?, ?, ?)", qr, battery, status, IN_PARKING[0], IN_PARKING[1]);
    }

    private static int report(int scooter, String kategoria, String status, Integer assignee) throws Exception {
        return insert("INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, opis, priorytet, status, "
                + "przypisany_id, utworzono) VALUES (?, ?, ?, 'Usterka', 'wysoki', ?, ?, ?)",
                scooter, kasiaId, kategoria, status, assignee, CREATED);
    }

    private static int repairTask(int scooter, int report, String status) throws Exception {
        return insert("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, priorytet, status, utworzono) "
                + "VALUES ('naprawa', ?, ?, 'wysoki', ?, ?)", scooter, report, status, CREATED);
    }

    private static HttpResponse<String> patch(HttpClient client, String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path))
                .header("X-Requested-With", "XMLHttpRequest").header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> patchWithoutCsrf(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path)).method("PATCH", HttpRequest.BodyPublishers.noBody())
                .build(), HttpResponse.BodyHandlers.ofString());
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static HttpClient loggedIn(String login) throws Exception {
        HttpClient client = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        var res = client.send(HttpRequest.newBuilder(server.uri("/api/auth/login"))
                .header("X-Requested-With", "XMLHttpRequest").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("{\"login\":\"" + login + "\",\"haslo\":\"" + PASSWORD + "\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), "login failed for " + login + ": " + res.body());
        return client;
    }

    private static void exec(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            ps.executeUpdate();
        }
    }

    private static int insert(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection();
             PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, params);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    private static void bind(PreparedStatement ps, Object... params) throws Exception {
        for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
    }

    private static String text(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static int count(String sql) throws Exception {
        return Integer.parseInt(text(sql));
    }
}
