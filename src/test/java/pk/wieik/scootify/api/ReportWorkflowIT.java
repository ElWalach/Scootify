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
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Staff side of fault reports: {@code GET /api/reports} (list, detail), {@code PATCH /api/admin/reports/{id}}
 * (assign, priority, status transitions, resolve side effects).
 */
class ReportWorkflowIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static TestDatabase db;
    private static TestServer server;
    private static final HttpClient ANON = HttpClient.newHttpClient();
    private static HttpClient anna;
    private static HttpClient kasia; // serwisant
    private static HttpClient szef; // administrator
    private static int annaId;
    private static int kasiaId;
    private static int marekId;
    private static int szefId;
    private static int blockedId;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        UserRepository users = new UserRepository();
        users.createUser("anna", PASSWORD, 0);
        users.createUser("kasia", PASSWORD, 1);
        users.createUser("marek", PASSWORD, 1);
        users.createUser("blokowany", PASSWORD, 1);
        users.createUser("szef", PASSWORD, 2);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = 'blokowany'");
            s.execute("UPDATE uzytkownicy SET imie_nazwisko = 'Kasia Serwisowa' WHERE login = 'kasia'");
            s.execute("UPDATE uzytkownicy SET imie_nazwisko = 'Marek Serwisowy' WHERE login = 'marek'");
            s.execute("UPDATE uzytkownicy SET imie_nazwisko = 'Anna Klientka' WHERE login = 'anna'");
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            // id: status (battery)
            //  1 dostepna 80      2 w_serwisie 15     3 w_serwisie 90     4 w_uzyciu 80
            //  5 w_serwisie 60    6..12 dostepna 80
            String[][] scooters = {
                    {"1", "dostepna", "80"}, {"2", "w_serwisie", "15"}, {"3", "w_serwisie", "90"},
                    {"4", "w_uzyciu", "80"}, {"5", "w_serwisie", "60"}, {"6", "dostepna", "80"},
                    {"7", "dostepna", "80"}, {"8", "dostepna", "80"}, {"9", "dostepna", "80"},
                    {"10", "dostepna", "80"}, {"11", "dostepna", "80"}, {"12", "dostepna", "80"}};
            for (String[] sc : scooters) {
                s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                        + "VALUES (" + sc[0] + ", 'SC-0" + (sc[0].length() == 1 ? "0" : "") + sc[0] + "', 1, 1, "
                        + sc[2] + ", '" + sc[1] + "', 52.2, 21.0)");
            }
        }
        annaId = userId("anna");
        kasiaId = userId("kasia");
        marekId = userId("marek");
        szefId = userId("szef");
        blockedId = userId("blokowany");
        server = TestServer.start();
        anna = loggedIn("anna");
        kasia = loggedIn("kasia");
        szef = loggedIn("szef");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- GET /api/reports: role checks ------------------------------------------------------------------------

    @Test
    void listAndDetailAreForStaffOnly() throws Exception {
        int id = report(6, "nowe", null, "niski", "2026-01-05T10:00:00");
        assertEquals(401, get(ANON, "/api/reports").statusCode());
        assertEquals(403, get(anna, "/api/reports").statusCode(), "klient may not list");
        assertEquals(200, get(kasia, "/api/reports").statusCode());
        assertEquals(200, get(szef, "/api/reports").statusCode());

        assertEquals(401, get(ANON, "/api/reports/" + id).statusCode());
        assertEquals(403, get(anna, "/api/reports/" + id).statusCode(), "klient may not open a report, even their own");
        assertEquals(200, get(kasia, "/api/reports/" + id).statusCode());
        assertEquals(404, get(kasia, "/api/reports/999999").statusCode());
        assertEquals(404, get(kasia, "/api/reports/abc").statusCode());
    }

    @Test
    void clientStillCreatesReportsAfterTheStaffListingExists() throws Exception {
        var res = postJson(anna, "/api/reports", "{\"hulajnogaId\":12,\"kategoria\":\"hamulec\",\"niezdatna\":false}");
        assertEquals(201, res.statusCode(), res.body());
        assertEquals(200, get(anna, "/api/me/reports").statusCode());
    }

    // ---- GET /api/reports: filters, shape ---------------------------------------------------------------------

    @Test
    void listFiltersByStatusPriorityScooterAndAssignee() throws Exception {
        int a = report(7, "przypisane", marekId, "wysoki", "2026-06-01T10:00:00");
        int b = report(8, "nowe", null, "wysoki", "2026-06-02T10:00:00");
        int c = report(7, "nowe", null, "pilne", "2026-06-03T10:00:00");

        JsonArray nowe = items("?status=nowe&liczba=100");
        assertTrue(ids(nowe).contains(b) && ids(nowe).contains(c) && !ids(nowe).contains(a));
        for (var e : nowe) assertEquals("nowe", e.getAsJsonObject().get("status").getAsString());

        List<Integer> wysokie = ids(items("?priorytet=wysoki&liczba=100"));
        assertTrue(wysokie.contains(a) && wysokie.contains(b) && !wysokie.contains(c));

        List<Integer> scooter7 = ids(items("?hulajnoga=7&liczba=100"));
        assertEquals(List.of(c, a), scooter7, "only scooter 7, newest first");

        JsonArray marek = items("?przypisany=" + marekId + "&liczba=100");
        assertTrue(ids(marek).contains(a));
        for (var e : marek) {
            assertEquals(marekId, e.getAsJsonObject().getAsJsonObject("przypisany").get("id").getAsInt());
        }

        assertEquals(List.of(c), ids(items("?status=nowe&hulajnoga=7&liczba=100")));

        JsonObject shape = null;
        for (var e : items("?hulajnoga=7&liczba=100")) {
            if (e.getAsJsonObject().get("id").getAsInt() == a) shape = e.getAsJsonObject();
        }
        assertEquals(annaId, shape.getAsJsonObject("zglaszajacy").get("id").getAsInt());
        assertEquals("Anna Klientka", shape.getAsJsonObject("zglaszajacy").get("imieNazwisko").getAsString());
        assertEquals("Marek Serwisowy", shape.getAsJsonObject("przypisany").get("imieNazwisko").getAsString());
        assertTrue(shape.get("zdjecie").isJsonNull());
        assertEquals("SC-007", shape.getAsJsonObject("hulajnoga").get("kodQr").getAsString());
    }

    @Test
    void listPagesAndIgnoresBlankFilters() throws Exception {
        report(6, "nowe", null, "niski", "2026-01-07T10:00:00"); // the test must not depend on other tests' rows
        var page = json(get(kasia, "/api/reports?strona=1&liczba=1&status="));
        assertEquals(1, page.getAsJsonArray("elementy").size());
        assertEquals(1, page.get("liczba").getAsInt());
        assertEquals(400, get(kasia, "/api/reports?liczba=0").statusCode());
    }

    @Test
    void listRejectsInvalidFiltersWithFieldErrors() throws Exception {
        assertField(get(kasia, "/api/reports?status=Nowe"), "status");
        assertField(get(kasia, "/api/reports?status=zamkniete"), "status");
        assertField(get(kasia, "/api/reports?priorytet=krytyczny"), "priorytet");
        assertField(get(kasia, "/api/reports?hulajnoga=abc"), "hulajnoga");
        assertField(get(kasia, "/api/reports?hulajnoga=0"), "hulajnoga");
        assertField(get(kasia, "/api/reports?przypisany=-3"), "przypisany");
        var all = json(get(kasia, "/api/reports?status=x&priorytet=y&hulajnoga=z&przypisany=w")).getAsJsonObject("blad")
                .getAsJsonObject("pola");
        assertEquals(4, all.size(), all.toString());
    }

    // ---- PATCH: role and validation ---------------------------------------------------------------------------

    @Test
    void patchNeedsAdministratorAndCsrfHeader() throws Exception {
        int id = report(9, "nowe", null, "niski", "2026-02-01T10:00:00");
        assertEquals(401, patch(ANON, id, "{\"priorytet\":\"wysoki\"}").statusCode());
        assertEquals(403, patch(anna, id, "{\"priorytet\":\"wysoki\"}").statusCode());
        assertEquals(403, patch(kasia, id, "{\"priorytet\":\"wysoki\"}").statusCode(), "serwisant may not patch");
        HttpResponse<String> noCsrf = szef.send(HttpRequest.newBuilder(server.uri("/api/admin/reports/" + id))
                .header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString("{\"priorytet\":\"wysoki\"}")).build(),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(403, noCsrf.statusCode(), noCsrf.body());
        assertEquals("niski", priority(id), "nothing changed");
    }

    @Test
    void hugeOrFractionalNumbersAreTypeErrorsNotServerErrors() throws Exception {
        int id = report(10, "nowe", null, "niski", "2026-02-02T11:00:00");
        assertField(patch(szef, id, "{\"przypisanyId\":1e20000}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":1e99999999999}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":-1e99999999999}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":2.0000000001}"), "przypisanyId");
        assertEquals("nowe", status(id));
    }

    @Test
    void patchValidatesFieldsAndAssignee() throws Exception {
        int id = report(10, "nowe", null, "niski", "2026-02-02T10:00:00");
        assertEquals(400, patch(szef, id, "{}").statusCode());
        assertField(patch(szef, id, "{\"przypisanyId\":null}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":\"2\"}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":1.5}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":0}"), "przypisanyId");
        assertField(patch(szef, id, "{\"priorytet\":\"krytyczny\"}"), "priorytet");
        assertField(patch(szef, id, "{\"priorytet\":null}"), "priorytet");
        assertField(patch(szef, id, "{\"status\":\"zamkniete\"}"), "status");
        assertField(patch(szef, id, "{\"status\":null}"), "status");
        assertField(patch(szef, id, "{\"notatka\":\"Sama notatka\"}"), "notatka");
        assertField(patch(szef, id, "{\"notatka\":5}"), "notatka");
        assertField(patch(szef, id, "{\"przypisanyId\":" + annaId + "}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":" + szefId + "}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":" + blockedId + "}"), "przypisanyId");
        assertField(patch(szef, id, "{\"przypisanyId\":999999}"), "przypisanyId");
        assertEquals(404, patch(szef, 999999, "{\"priorytet\":\"wysoki\"}").statusCode());

        assertEquals("nowe", status(id), "failed requests change nothing");
        assertEquals("niski", priority(id));
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zgloszenie' AND encja_id = " + id));
    }

    // ---- PATCH: assignment ------------------------------------------------------------------------------------

    @Test
    void assignMovesNoweToPrzypisaneAndTheRepairTaskFollows() throws Exception {
        int id = report(11, "nowe", null, "sredni", "2026-02-03T10:00:00");
        int task = task(11, id, "otwarte", null);

        var res = patch(szef, id, "{\"przypisanyId\":" + kasiaId + "}");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject body = json(res);
        assertEquals("przypisane", body.get("status").getAsString());
        assertEquals(kasiaId, body.getAsJsonObject("przypisany").get("id").getAsInt());
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zgloszenie' AND encja_id = " + id
                + " AND z_statusu = 'nowe' AND na_status = 'przypisane' AND zmienil_id = " + szefId));
        assertEquals(kasiaId, taskAssignee(task));

        // reassigning keeps the status and writes no status history, but the task follows
        assertEquals(200, patch(szef, id, "{\"przypisanyId\":" + marekId + "}").statusCode());
        assertEquals("przypisane", status(id));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zgloszenie' AND encja_id = " + id));
        assertEquals(marekId, taskAssignee(task));
    }

    @Test
    void explicitPrzypisaneTogetherWithAnAssigneeIsAccepted() throws Exception {
        int id = report(11, "nowe", null, "niski", "2026-02-04T10:00:00");
        var res = patch(szef, id, "{\"status\":\"przypisane\",\"przypisanyId\":" + kasiaId + "}");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("przypisane", status(id));
    }

    // ---- PATCH: transition matrix -----------------------------------------------------------------------------

    @Test
    void transitionsFollowTheReportStatusMachine() throws Exception {
        int id = report(12, "nowe", null, "niski", "2026-02-05T10:00:00");
        assertEquals(409, patch(szef, id, "{\"status\":\"przypisane\"}").statusCode(), "przypisane needs an assignee");
        assertEquals(409, patch(szef, id, "{\"status\":\"nowe\"}").statusCode(), "same status");
        assertEquals(409, patch(szef, id, "{\"status\":\"w_naprawie\"}").statusCode());
        assertEquals(409, patch(szef, id, "{\"status\":\"rozwiazane\"}").statusCode());

        assertEquals(200, patch(szef, id, "{\"przypisanyId\":" + kasiaId + "}").statusCode());
        assertEquals(409, patch(szef, id, "{\"status\":\"przypisane\"}").statusCode(), "same status");
        assertEquals(409, patch(szef, id, "{\"status\":\"rozwiazane\"}").statusCode(), "przypisane → rozwiazane");
        assertEquals(409, patch(szef, id, "{\"status\":\"nowe\"}").statusCode(), "no way back to nowe");

        var toRepair = patch(szef, id, "{\"status\":\"w_naprawie\",\"notatka\":\"Wymiana dętki\"}");
        assertEquals(200, toRepair.statusCode(), toRepair.body());
        assertEquals("w_naprawie", status(id));
        assertEquals(409, patch(szef, id, "{\"status\":\"przypisane\"}").statusCode(), "no regression to przypisane");

        assertEquals(200, patch(szef, id, "{\"przypisanyId\":" + marekId + "}").statusCode(), "reassign while repaired");
        assertEquals(200, patch(szef, id, "{\"status\":\"rozwiazane\"}").statusCode());
        assertEquals(409, patch(szef, id, "{\"przypisanyId\":" + kasiaId + "}").statusCode(), "resolved: no assignment");
        assertEquals(409, patch(szef, id, "{\"status\":\"w_naprawie\"}").statusCode());
        assertEquals(200, patch(szef, id, "{\"priorytet\":\"pilne\"}").statusCode(), "priority on a resolved report");

        var reopen = patch(szef, id, "{\"status\":\"przypisane\",\"notatka\":\"Ponowne otwarcie\"}");
        assertEquals(200, reopen.statusCode(), reopen.body());
        assertEquals("przypisane", status(id));

        JsonArray history = json(get(kasia, "/api/reports/" + id)).getAsJsonArray("historia");
        assertEquals(4, history.size());
        String[][] expected = {{"nowe", "przypisane"}, {"przypisane", "w_naprawie"}, {"w_naprawie", "rozwiazane"},
                {"rozwiazane", "przypisane"}};
        for (int i = 0; i < expected.length; i++) {
            JsonObject entry = history.get(i).getAsJsonObject();
            assertEquals(expected[i][0], entry.get("zStatusu").getAsString());
            assertEquals(expected[i][1], entry.get("naStatus").getAsString());
            assertEquals("szef", entry.getAsJsonObject("zmienil").get("login").getAsString());
        }
        assertEquals("Wymiana dętki", history.get(1).getAsJsonObject().get("notatka").getAsString());
        assertEquals("Ponowne otwarcie", history.get(3).getAsJsonObject().get("notatka").getAsString());
        assertTrue(history.get(0).getAsJsonObject().get("notatka").isJsonNull());
    }

    @Test
    void repairWithoutAssigneeIsRefusedAndAssignmentInTheSameRequestHelps() throws Exception {
        int id = report(9, "przypisane", null, "wysoki", "2026-02-06T10:00:00");
        assertEquals(409, patch(szef, id, "{\"status\":\"w_naprawie\"}").statusCode());
        assertEquals(200, patch(szef, id, "{\"status\":\"w_naprawie\",\"przypisanyId\":" + kasiaId + "}").statusCode());
        assertEquals("w_naprawie", status(id));
    }

    // ---- PATCH: resolving releases the scooter ----------------------------------------------------------------

    @Test
    void resolvingReleasesTheScooterAndClosesItsRepairTask() throws Exception {
        // battery below 20 → do_naladowania
        int low = report(2, "w_naprawie", kasiaId, "wysoki", "2026-03-01T10:00:00");
        int lowTask = task(2, low, "w_toku", kasiaId);
        assertEquals(200, patch(szef, low, "{\"status\":\"rozwiazane\"}").statusCode());
        assertEquals("do_naladowania", scooterStatus(2));
        assertEquals("wykonane", taskStatus(lowTask));
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE id = " + lowTask + " AND wykonano IS NOT NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zadanie' AND encja_id = " + lowTask
                + " AND z_statusu = 'w_toku' AND na_status = 'wykonane' AND zmienil_id = " + szefId));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 2"
                + " AND z_statusu = 'w_serwisie' AND na_status = 'do_naladowania' AND notatka LIKE 'Zgłoszenie #"
                + low + " %'"));

        // otherwise → dostepna
        int ok = report(3, "w_naprawie", kasiaId, "sredni", "2026-03-02T10:00:00");
        assertEquals(200, patch(szef, ok, "{\"status\":\"rozwiazane\"}").statusCode());
        assertEquals("dostepna", scooterStatus(3));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 3"
                + " AND na_status = 'dostepna'"));
    }

    @Test
    void scooterWithAnotherUnresolvedReportStaysInService() throws Exception {
        int first = report(5, "w_naprawie", kasiaId, "wysoki", "2026-03-03T10:00:00");
        report(5, "nowe", null, "niski", "2026-03-04T10:00:00");
        assertEquals(200, patch(szef, first, "{\"status\":\"rozwiazane\"}").statusCode());
        assertEquals("w_serwisie", scooterStatus(5));
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 5"));
    }

    @Test
    void scooterInUseIsNotTouchedByResolving() throws Exception {
        int id = report(4, "w_naprawie", kasiaId, "pilne", "2026-03-05T10:00:00");
        assertEquals(200, patch(szef, id, "{\"status\":\"rozwiazane\"}").statusCode());
        assertEquals("w_uzyciu", scooterStatus(4));
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = 4"));
    }

    // ---- PATCH: priority --------------------------------------------------------------------------------------

    @Test
    void priorityChangeWritesNoStatusHistory() throws Exception {
        int id = report(6, "nowe", null, "niski", "2026-03-06T10:00:00");
        var res = patch(szef, id, "{\"priorytet\":\"wysoki\"}");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("wysoki", json(res).get("priorytet").getAsString());
        assertEquals("nowe", json(res).get("status").getAsString());
        assertEquals(0, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zgloszenie' AND encja_id = " + id));
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static int report(int scooterId, String status, Integer assignee, String priorytet, String utworzono)
            throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate("INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, opis, niezdatna, priorytet, "
                    + "status, przypisany_id, utworzono) VALUES (" + scooterId + ", " + annaId
                    + ", 'bateria', 'Test', 0, '" + priorytet + "', '" + status + "', "
                    + (assignee == null ? "NULL" : assignee) + ", '" + utworzono + "')", Statement.RETURN_GENERATED_KEYS);
            try (ResultSet rs = s.getGeneratedKeys()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static int task(int scooterId, int reportId, String status, Integer assignee) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.executeUpdate("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, przypisany_id, priorytet, "
                    + "status, utworzono) VALUES ('naprawa', " + scooterId + ", " + reportId + ", "
                    + (assignee == null ? "NULL" : assignee) + ", 'sredni', '" + status
                    + "', '2026-03-01T09:00:00')", Statement.RETURN_GENERATED_KEYS);
            try (ResultSet rs = s.getGeneratedKeys()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static JsonArray items(String query) throws Exception {
        return json(get(kasia, "/api/reports" + query)).getAsJsonArray("elementy");
    }

    private static List<Integer> ids(JsonArray array) {
        List<Integer> ids = new ArrayList<>();
        for (var e : array) ids.add(e.getAsJsonObject().get("id").getAsInt());
        return ids;
    }

    private static void assertField(HttpResponse<String> res, String field) {
        assertEquals(400, res.statusCode(), res.body());
        JsonObject error = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", error.get("kod").getAsString());
        assertTrue(error.getAsJsonObject("pola").has(field), "pola should contain " + field + ": " + res.body());
        assertFalse(error.getAsJsonObject("pola").get(field).isJsonNull());
    }

    private static HttpResponse<String> patch(HttpClient client, int id, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri("/api/admin/reports/" + id))
                .header("X-Requested-With", "XMLHttpRequest").header("Content-Type", "application/json")
                .method("PATCH", HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> postJson(HttpClient client, String path, String body) throws Exception {
        return client.send(HttpRequest.newBuilder(server.uri(path))
                .header("X-Requested-With", "XMLHttpRequest").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), HttpResponse.BodyHandlers.ofString());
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
                .header("Content-Type", "application/json")
                .header("X-Requested-With", "XMLHttpRequest")
                .POST(HttpRequest.BodyPublishers.ofString("{\"login\":\"" + login + "\",\"haslo\":\"" + PASSWORD + "\"}"))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), "login failed for " + login);
        return client;
    }

    private static int userId(String login) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT id FROM uzytkownicy WHERE login = '" + login + "'")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    private static String status(int reportId) throws Exception {
        return single("SELECT status FROM zgloszenia WHERE id = " + reportId);
    }

    private static String priority(int reportId) throws Exception {
        return single("SELECT priorytet FROM zgloszenia WHERE id = " + reportId);
    }

    private static int taskAssignee(int taskId) throws Exception {
        return Integer.parseInt(single("SELECT COALESCE(przypisany_id, 0) FROM zadania_serwisowe WHERE id = " + taskId));
    }

    private static String taskStatus(int taskId) throws Exception {
        return single("SELECT status FROM zadania_serwisowe WHERE id = " + taskId);
    }

    private static String scooterStatus(int scooterId) throws Exception {
        return single("SELECT status FROM hulajnogi WHERE id = " + scooterId);
    }

    private static String single(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static int count(String sql) throws Exception {
        return Integer.parseInt(single(sql));
    }
}
