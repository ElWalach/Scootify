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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code /api/service/scooters/*}: QR lookup, battery swap, pick-up to the workshop and simulated diagnostics, with
 * their side effects on tasks, reports and history. Each test builds its own scooters, tasks and reports.
 */
class ServiceScootersIT {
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
    private static HttpClient blokowany;
    private static int kasiaId;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        UserRepository users = new UserRepository();
        users.createUser("kasia", PASSWORD, 1);
        users.createUser("marek", PASSWORD, 1);
        users.createUser("blokowany", PASSWORD, 1);
        users.createUser("anna", PASSWORD, 0);
        kasiaId = Integer.parseInt(text("SELECT id FROM uzytkownicy WHERE login = 'kasia'"));
        exec("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        exec("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', ?)", PARKING_POLYGON);
        server = TestServer.start();
        kasia = loggedIn("kasia");
        marek = loggedIn("marek");
        anna = loggedIn("anna");
        blokowany = loggedIn("blokowany");
        exec("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = 'blokowany'");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- roles and paths --------------------------------------------------------------------------------------

    @Test
    void scooterActionsAreForServiceStaffOnly() throws Exception {
        int s = scooter("QR-ROLES", 50, "dostepna");
        assertEquals(401, get(ANON, "/api/service/scooters/by-code/QR-ROLES").statusCode());
        assertEquals(403, get(anna, "/api/service/scooters/by-code/QR-ROLES").statusCode());
        assertEquals(403, get(blokowany, "/api/service/scooters/by-code/QR-ROLES").statusCode());
        assertEquals(200, get(kasia, "/api/service/scooters/by-code/QR-ROLES").statusCode());
        assertEquals(401, post(ANON, "/api/service/scooters/" + s + "/pickup", "{}").statusCode());
        assertEquals(403, post(anna, "/api/service/scooters/" + s + "/battery-swap", "{}").statusCode());
        assertEquals(403, postWithoutCsrf(kasia, "/api/service/scooters/" + s + "/pickup").statusCode(),
                "missing CSRF header");
        assertEquals(403, post(anna, "/api/service/scooters/" + s + "/tests", "{\"test\":\"sygnal\"}").statusCode());
    }

    @Test
    void unknownScootersAndPathsAreNotFound() throws Exception {
        assertEquals(404, get(kasia, "/api/service/scooters/by-code/NIE-MA-TAKIEGO").statusCode());
        assertEquals(404, post(kasia, "/api/service/scooters/999999/battery-swap", "{}").statusCode());
        assertEquals(404, post(kasia, "/api/service/scooters/999999/tests", "{\"test\":\"sygnal\"}").statusCode());
        assertEquals(404, get(kasia, "/api/service/scooters/999999/tests").statusCode());
        assertEquals(404, post(kasia, "/api/service/scooters/abc/pickup", "{}").statusCode());
        assertEquals(404, post(kasia, "/api/service/scooters/1/zakoncz", "{}").statusCode());
        assertEquals(404, get(kasia, "/api/service/scooters/1").statusCode());
        assertEquals(405, post(kasia, "/api/service/scooters", "{}").statusCode());
    }

    // ---- QR lookup --------------------------------------------------------------------------------------------

    @Test
    void byCodeShowsTheScooterWithItsOpenTasksAndUnresolvedReports() throws Exception {
        int s = scooter("QR-DETAIL", 12, "dostepna");
        int battery = task("bateria", s, "sredni", "otwarte", null);
        int open = report(s, "hamulec", "przypisane", kasiaId);
        report(s, "opona", "rozwiazane", kasiaId);

        HttpResponse<String> res = get(kasia, "/api/service/scooters/by-code/QR-DETAIL");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject detail = json(res);
        assertEquals(s, detail.get("id").getAsInt());
        assertEquals("QR-DETAIL", detail.get("kodQr").getAsString());
        assertEquals("dostepna", detail.get("status").getAsString());
        assertEquals(12, detail.get("bateria").getAsInt());
        assertEquals("Mi 4", detail.getAsJsonObject("model").get("nazwa").getAsString());
        assertEquals("Centrum", detail.getAsJsonObject("strefa").get("nazwa").getAsString());

        // the detail read runs the automatic rules: the open report gets its naprawa task on the way
        JsonArray tasks = detail.getAsJsonArray("zadania");
        assertEquals(battery, tasks.get(0).getAsJsonObject().get("id").getAsInt());
        assertEquals("naprawa", tasks.get(1).getAsJsonObject().get("typ").getAsString());
        JsonArray reports = detail.getAsJsonArray("zgloszenia");
        assertEquals(1, reports.size(), "the resolved report is not listed");
        JsonObject report = reports.get(0).getAsJsonObject();
        assertEquals(open, report.get("id").getAsInt());
        assertEquals("przypisane", report.get("status").getAsString());
        assertEquals(kasiaId, report.getAsJsonObject("przypisany").get("id").getAsInt());
    }

    // ---- battery swap -----------------------------------------------------------------------------------------

    @Test
    void batterySwapRechargesTheScooterAndClosesItsBatteryTasks() throws Exception {
        int s = scooter("QR-SWAP", 5, "do_naladowania");
        int task = task("bateria", s, "wysoki", "otwarte", null);

        HttpResponse<String> res = post(kasia, "/api/service/scooters/" + s + "/battery-swap", "{}");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject detail = json(res);
        assertEquals("dostepna", detail.get("status").getAsString(), "a charging scooter is available again");
        assertEquals(100, detail.get("bateria").getAsInt());
        assertEquals(0, detail.getAsJsonArray("zadania").size());

        assertEquals("wykonane", text("SELECT status FROM zadania_serwisowe WHERE id = " + task));
        assertEquals(kasiaId, Integer.parseInt(text("SELECT przypisany_id FROM zadania_serwisowe WHERE id = " + task)));
        assertFalse(text("SELECT wykonano FROM zadania_serwisowe WHERE id = " + task).isEmpty());
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zadanie' AND encja_id = " + task
                + " AND na_status = 'wykonane' AND notatka = 'Wymiana baterii' AND zmienil_id = " + kasiaId));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = " + s
                + " AND z_statusu = 'do_naladowania' AND na_status = 'dostepna' AND notatka = 'Wymiana baterii'"));
    }

    @Test
    void batterySwapKeepsTheStatusOfOtherScootersAndRefusesOneInARide() throws Exception {
        int workshop = scooter("QR-WORKSHOP", 40, "w_serwisie");
        HttpResponse<String> res = post(kasia, "/api/service/scooters/" + workshop + "/battery-swap", "{}");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("w_serwisie", json(res).get("status").getAsString());
        assertEquals(100, json(res).get("bateria").getAsInt());

        int ride = scooter("QR-RIDE", 30, "w_uzyciu");
        assertEquals(409, post(kasia, "/api/service/scooters/" + ride + "/battery-swap", "{}").statusCode());
        assertEquals("30", text("SELECT bateria FROM hulajnogi WHERE id = " + ride), "nothing changed");
    }

    // ---- pick-up ----------------------------------------------------------------------------------------------

    @Test
    void pickupMovesTheScooterAndItsAssignedReportsToTheWorkshop() throws Exception {
        int s = scooter("QR-PICK", 60, "dostepna");
        int assigned = report(s, "opona", "przypisane", kasiaId);
        int fresh = report(s, "inne", "nowe", null);

        HttpResponse<String> res = post(kasia, "/api/service/scooters/" + s + "/pickup", "{}");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("w_serwisie", json(res).get("status").getAsString());
        JsonArray reports = json(res).getAsJsonArray("zgloszenia");
        assertEquals(2, reports.size());
        assertEquals("w_naprawie", reports.get(0).getAsJsonObject().get("status").getAsString());

        assertEquals("w_naprawie", text("SELECT status FROM zgloszenia WHERE id = " + assigned));
        assertEquals("nowe", text("SELECT status FROM zgloszenia WHERE id = " + fresh),
                "a report not yet assigned waits for the assignment");
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = " + s
                + " AND z_statusu = 'dostepna' AND na_status = 'w_serwisie' AND notatka = 'Odbiór do serwisu'"));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zgloszenie' AND encja_id = "
                + assigned + " AND z_statusu = 'przypisane' AND na_status = 'w_naprawie'"));

        assertEquals(200, post(kasia, "/api/service/scooters/" + s + "/pickup", "{}").statusCode(), "picking up again");
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = " + s
                + " AND na_status = 'w_serwisie'"), "no second history row");
    }

    @Test
    void pickupRefusesScootersInARideOrReserved() throws Exception {
        int ride = scooter("QR-PICK-RIDE", 60, "w_uzyciu");
        int reserved = scooter("QR-PICK-RES", 60, "zarezerwowana");
        assertEquals(409, post(kasia, "/api/service/scooters/" + ride + "/pickup", "{}").statusCode());
        assertEquals(409, post(kasia, "/api/service/scooters/" + reserved + "/pickup", "{}").statusCode());
        assertEquals("w_uzyciu", text("SELECT status FROM hulajnogi WHERE id = " + ride));
    }

    // ---- simulated diagnostics --------------------------------------------------------------------------------

    @Test
    void testResultsAreStoredAndTheHistoryIsNewestFirst() throws Exception {
        int s = scooter("QR-TEST", 80, "dostepna");
        for (String test : new String[] {"sygnal", "swiatla", "blokada"}) {
            HttpResponse<String> res = post(kasia, "/api/service/scooters/" + s + "/tests", "{\"test\":\"" + test + "\"}");
            assertEquals(200, res.statusCode(), res.body());
            JsonObject body = json(res);
            assertEquals(test, body.get("test").getAsString());
            assertTrue(body.get("wynik").getAsString().equals("ok") || body.get("wynik").getAsString().equals("blad"));
            assertNotNull(body.get("komunikat").getAsString());
            assertNotNull(body.get("wykonano").getAsString());
        }

        HttpResponse<String> history = get(kasia, "/api/service/scooters/" + s + "/tests?liczba=2");
        assertEquals(200, history.statusCode(), history.body());
        JsonObject page = json(history);
        assertEquals(3, page.get("razem").getAsInt());
        JsonArray items = page.getAsJsonArray("elementy");
        assertEquals(2, items.size());
        assertEquals("blokada", items.get(0).getAsJsonObject().get("test").getAsString());
        assertEquals(kasiaId, items.get(0).getAsJsonObject().getAsJsonObject("serwisant").get("id").getAsInt());
        assertEquals(3, count("SELECT COUNT(*) FROM diagnostyka WHERE hulajnoga_id = " + s));
    }

    @Test
    void theBrakeTestFailsWhileAnOpenBrakeReportExists() throws Exception {
        int s = scooter("QR-BRAKE", 80, "dostepna");
        report(s, "hamulec", "nowe", null);
        for (int i = 0; i < 5; i++) {
            HttpResponse<String> res = post(kasia, "/api/service/scooters/" + s + "/tests", "{\"test\":\"hamulec\"}");
            assertEquals(200, res.statusCode(), res.body());
            assertEquals("blad", json(res).get("wynik").getAsString());
            assertTrue(json(res).get("komunikat").getAsString().contains("hamulca"));
        }
        assertEquals(5, count("SELECT COUNT(*) FROM diagnostyka WHERE hulajnoga_id = " + s + " AND wynik = 'blad'"));
    }

    @Test
    void rejectsUnknownOrMissingTestNames() throws Exception {
        int s = scooter("QR-BADTEST", 80, "dostepna");
        assertField(post(kasia, "/api/service/scooters/" + s + "/tests", "{\"test\":\"silnik\"}"), "test");
        assertField(post(kasia, "/api/service/scooters/" + s + "/tests", "{}"), "test");
        assertField(post(kasia, "/api/service/scooters/" + s + "/tests", "{\"test\":5}"), "test");
        assertEquals(0, count("SELECT COUNT(*) FROM diagnostyka WHERE hulajnoga_id = " + s));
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

    private static int task(String typ, int scooter, String priority, String status, Integer assignee) throws Exception {
        return insert("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, przypisany_id, priorytet, status, utworzono) "
                + "VALUES (?, ?, ?, ?, ?, ?)", typ, scooter, assignee, priority, status, CREATED);
    }

    private static int report(int scooter, String kategoria, String status, Integer assignee) throws Exception {
        return insert("INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, opis, priorytet, status, "
                + "przypisany_id, utworzono) VALUES (?, ?, ?, 'Usterka', 'wysoki', ?, ?, ?)",
                scooter, kasiaId, kategoria, status, assignee, CREATED);
    }

    private static HttpResponse<String> post(HttpClient client, String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path))
                .header("X-Requested-With", "XMLHttpRequest").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postWithoutCsrf(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path)).POST(HttpRequest.BodyPublishers.noBody()).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(HttpClient client, String path) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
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
