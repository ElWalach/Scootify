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
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@code /api/admin/tasks} (manual service tasks, relocation rows, list) and {@code /api/admin/service-staff}. */
class AdminTasksIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static TestDatabase db;
    private static TestServer server;
    private static final HttpClient ANON = HttpClient.newHttpClient();
    private static HttpClient anna;
    private static HttpClient kasia;
    private static HttpClient szef;
    private static int annaId;
    private static int kasiaId;
    private static int marekId;
    private static int blockedId;
    private static int szefId;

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
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (2, 'Obrzeża', 'parkowanie')");
            for (int i = 1; i <= 60; i++) {
                s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                        + "VALUES (" + i + ", 'T-" + i + "', 1, 1, 80, 'dostepna', 52.2, 21.0)");
            }
        }
        annaId = userId("anna");
        kasiaId = userId("kasia");
        marekId = userId("marek");
        blockedId = userId("blokowany");
        szefId = userId("szef");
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

    // ---- roles ------------------------------------------------------------------------------------------------

    @Test
    void tasksAndStaffAreForAdministratorOnly() throws Exception {
        assertEquals(401, get(ANON, "/api/admin/tasks").statusCode());
        assertEquals(401, post(ANON, "/api/admin/tasks", "{}").statusCode());
        assertEquals(403, get(anna, "/api/admin/tasks").statusCode());
        assertEquals(403, get(kasia, "/api/admin/tasks").statusCode(), "serwisant may not list tasks here");
        assertEquals(403, post(kasia, "/api/admin/tasks", "{\"typ\":\"przeglad\"}").statusCode());
        assertEquals(403, get(kasia, "/api/admin/service-staff").statusCode());
        assertEquals(200, get(szef, "/api/admin/service-staff").statusCode());
    }

    // ---- creating ---------------------------------------------------------------------------------------------

    @Test
    void createsASingleScooterTaskWithOptionalAssignee() throws Exception {
        var res = post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"niski\","
                + "\"notatka\":\"  Przegląd kwartalny  \"}");
        assertEquals(201, res.statusCode(), res.body());
        JsonObject task = json(res);
        assertEquals("przeglad", task.get("typ").getAsString());
        assertEquals("otwarte", task.get("status").getAsString());
        assertEquals("Przegląd kwartalny", task.get("notatka").getAsString());
        assertEquals("T-1", task.getAsJsonObject("hulajnoga").get("kodQr").getAsString());
        assertTrue(task.get("przypisany").isJsonNull());
        assertTrue(task.get("zgloszenieId").isJsonNull());
        assertEquals(0, task.getAsJsonArray("hulajnogi").size());

        var assigned = post(szef, "/api/admin/tasks", "{\"typ\":\"bateria\",\"hulajnogaId\":2,\"priorytet\":\"wysoki\","
                + "\"przypisanyId\":" + kasiaId + "}");
        assertEquals(201, assigned.statusCode(), assigned.body());
        assertEquals(kasiaId, json(assigned).getAsJsonObject("przypisany").get("id").getAsInt());

        assertEquals(201, post(szef, "/api/admin/tasks", "{\"typ\":\"poza_strefa\",\"hulajnogaId\":3,\"priorytet\":\"pilne\"}")
                .statusCode());
        assertEquals("otwarte", scalar("SELECT status FROM zadania_serwisowe WHERE hulajnoga_id = 1 AND typ = 'przeglad'"));
    }

    @Test
    void relocationCreatesOneRowPerScooterInTheSameTransaction() throws Exception {
        var res = post(szef, "/api/admin/tasks", "{\"typ\":\"relokacja\",\"strefaDocelowaId\":2,\"hulajnogaIds\":[3,4],"
                + "\"priorytet\":\"wysoki\"}");
        assertEquals(201, res.statusCode(), res.body());
        JsonObject task = json(res);
        assertTrue(task.get("hulajnoga").isJsonNull(), "relocation has no single scooter");
        assertEquals("Obrzeża", task.getAsJsonObject("strefaDocelowa").get("nazwa").getAsString());
        JsonArray items = task.getAsJsonArray("hulajnogi");
        assertEquals(2, items.size());
        assertEquals("do_pobrania", items.get(0).getAsJsonObject().get("status").getAsString());
        assertEquals("T-3", items.get(0).getAsJsonObject().getAsJsonObject("hulajnoga").get("kodQr").getAsString());

        int taskId = task.get("id").getAsInt();
        assertEquals(2, count("SELECT COUNT(*) FROM relokacje_pojazdy WHERE zadanie_id = " + taskId));
        assertEquals(2, count("SELECT COUNT(*) FROM relokacje_pojazdy WHERE zadanie_id = " + taskId
                + " AND status = 'do_pobrania'"));
        assertEquals("2", scalar("SELECT strefa_docelowa_id FROM zadania_serwisowe WHERE id = " + taskId));
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE id = " + taskId + " AND hulajnoga_id IS NULL"));
    }

    @Test
    void badScooterIdInARelocationRollsBackTheWholeTask() throws Exception {
        int tasksBefore = count("SELECT COUNT(*) FROM zadania_serwisowe WHERE typ = 'relokacja'");
        int rowsBefore = count("SELECT COUNT(*) FROM relokacje_pojazdy");
        var res = post(szef, "/api/admin/tasks", "{\"typ\":\"relokacja\",\"strefaDocelowaId\":1,\"hulajnogaIds\":[5,999],"
                + "\"priorytet\":\"niski\"}");
        assertField(res, "hulajnogaIds");
        assertEquals(tasksBefore, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE typ = 'relokacja'"),
                "the task row written before the bad id is rolled back");
        assertEquals(rowsBefore, count("SELECT COUNT(*) FROM relokacje_pojazdy"));
    }

    @Test
    void validatesTypeDependentFieldsAndReferences() throws Exception {
        assertField(post(szef, "/api/admin/tasks", "{}"), "typ");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"naprawa\",\"hulajnogaId\":1,\"priorytet\":\"niski\"}"), "typ");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"zepsute\",\"hulajnogaId\":1,\"priorytet\":\"niski\"}"), "typ");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"priorytet\":\"niski\"}"), "hulajnogaId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":\"1\",\"priorytet\":\"niski\"}"),
                "hulajnogaId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1.5,\"priorytet\":\"niski\"}"),
                "hulajnogaId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":99999,\"priorytet\":\"niski\"}"),
                "hulajnogaId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"krytyczny\"}"),
                "priorytet");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1}"), "priorytet");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"niski\","
                + "\"hulajnogaIds\":[2]}"), "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"niski\","
                + "\"strefaDocelowaId\":2}"), "strefaDocelowaId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"niski\","
                + "\"notatka\":5}"), "notatka");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"niski\","
                + "\"przypisanyId\":" + blockedId + "}"), "przypisanyId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"niski\","
                + "\"przypisanyId\":" + szefId + "}"), "przypisanyId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":1,\"priorytet\":\"niski\","
                + "\"przypisanyId\":" + annaId + "}"), "przypisanyId");
    }

    @Test
    void hugeOrFractionalNumbersInTheRawBodyAreTypeErrors() throws Exception {
        String base = "\"typ\":\"relokacja\",\"strefaDocelowaId\":2,\"priorytet\":\"niski\"";
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"hulajnogaIds\":[1,1e20000]}"), "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"hulajnogaIds\":[1e99999999999]}"), "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"hulajnogaIds\":[2.5]}"), "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"priorytet\":\"niski\",\"hulajnogaId\":1e20000}"),
                "hulajnogaId");
        assertField(post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"priorytet\":\"niski\",\"hulajnogaId\":1e99999999999}"),
                "hulajnogaId");
    }

    @Test
    void validatesRelocationRules() throws Exception {
        String base = "\"typ\":\"relokacja\",\"priorytet\":\"niski\"";
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":2}"), "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":2,\"hulajnogaIds\":[]}"), "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":2,\"hulajnogaIds\":[1,1]}"),
                "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":2,\"hulajnogaIds\":[1,2.5]}"),
                "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":2,\"hulajnogaIds\":\"1\"}"),
                "hulajnogaIds");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":2,\"hulajnogaId\":1,\"hulajnogaIds\":[2]}"),
                "hulajnogaId");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"hulajnogaIds\":[1]}"), "strefaDocelowaId");
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":77,\"hulajnogaIds\":[1]}"),
                "strefaDocelowaId");
        String tooMany = IntStream.rangeClosed(1, 51).mapToObj(String::valueOf)
                .reduce((a, b) -> a + "," + b).orElseThrow();
        assertField(post(szef, "/api/admin/tasks", "{" + base + ",\"strefaDocelowaId\":2,\"hulajnogaIds\":[" + tooMany + "]}"),
                "hulajnogaIds");
    }

    // ---- listing ----------------------------------------------------------------------------------------------

    @Test
    void listsTasksNewestFirstWithFiltersAndPaging() throws Exception {
        post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":10,\"priorytet\":\"niski\"}");
        post(szef, "/api/admin/tasks", "{\"typ\":\"relokacja\",\"strefaDocelowaId\":1,\"hulajnogaIds\":[11],"
                + "\"priorytet\":\"niski\"}");
        JsonArray relocations = json(get(szef, "/api/admin/tasks?typ=relokacja&liczba=100")).getAsJsonArray("elementy");
        assertTrue(relocations.size() >= 1);
        for (var e : relocations) assertEquals("relokacja", e.getAsJsonObject().get("typ").getAsString());

        JsonArray all = json(get(szef, "/api/admin/tasks?liczba=100")).getAsJsonArray("elementy");
        List<Integer> ids = new ArrayList<>();
        for (var e : all) ids.add(e.getAsJsonObject().get("id").getAsInt());
        for (int i = 1; i < ids.size(); i++) {
            assertTrue(ids.get(i - 1) > ids.get(i), "newest (highest id) first: " + ids);
        }

        var page = json(get(szef, "/api/admin/tasks?strona=1&liczba=1"));
        assertEquals(1, page.getAsJsonArray("elementy").size());
        assertEquals(1, page.get("liczba").getAsInt());
        assertEquals(count("SELECT COUNT(*) FROM zadania_serwisowe"), page.get("razem").getAsInt());

        assertEquals(count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status = 'wykonane' AND typ = 'przeglad'"),
                json(get(szef, "/api/admin/tasks?status=wykonane&typ=przeglad&liczba=100")).get("razem").getAsInt());
        assertField(get(szef, "/api/admin/tasks?status=zamkniete"), "status");
        assertEquals(200, get(szef, "/api/admin/tasks?typ=naprawa").statusCode(), "listing may show repair tasks");
        assertField(get(szef, "/api/admin/tasks?typ=zepsute"), "typ");
        assertField(get(szef, "/api/admin/tasks?status=zamkniete&typ=zepsute"), "typ");
        assertEquals(400, get(szef, "/api/admin/tasks?liczba=0").statusCode());
    }

    // ---- staff list -------------------------------------------------------------------------------------------

    @Test
    void serviceStaffExcludesBlockedUsersAndCountsOpenTasks() throws Exception {
        post(szef, "/api/admin/tasks", "{\"typ\":\"przeglad\",\"hulajnogaId\":20,\"priorytet\":\"niski\","
                + "\"przypisanyId\":" + kasiaId + "}");
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            // a finished task of kasia must not be counted; an open one must
            s.execute("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, przypisany_id, priorytet, status, utworzono) "
                    + "VALUES ('przeglad', 21, " + kasiaId + ", 'niski', 'wykonane', '2026-04-01T10:00:00')");
            s.execute("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, przypisany_id, priorytet, status, utworzono) "
                    + "VALUES ('przeglad', 22, " + kasiaId + ", 'niski', 'w_toku', '2026-04-01T10:00:00')");
        }
        var res = get(szef, "/api/admin/service-staff?liczba=100");
        assertEquals(200, res.statusCode(), res.body());
        JsonArray staff = json(res).getAsJsonArray("elementy");
        List<Integer> ids = new ArrayList<>();
        JsonObject kasiaRow = null;
        for (var e : staff) {
            JsonObject row = e.getAsJsonObject();
            ids.add(row.get("id").getAsInt());
            if (row.get("id").getAsInt() == kasiaId) kasiaRow = row;
        }
        assertTrue(ids.contains(kasiaId) && ids.contains(marekId), ids.toString());
        assertTrue(!ids.contains(blockedId) && !ids.contains(szefId) && !ids.contains(annaId), ids.toString());
        assertEquals("Kasia Serwisowa", kasiaRow.get("imieNazwisko").getAsString());
        assertEquals(count("SELECT COUNT(*) FROM zadania_serwisowe WHERE przypisany_id = " + kasiaId
                + " AND status IN ('otwarte', 'w_toku')"), kasiaRow.get("otwarteZadania").getAsInt());
        assertEquals(0, kasiaRow.get("otwarteZgloszenia").getAsInt());
        assertEquals(count("SELECT COUNT(*) FROM uzytkownicy WHERE uprawnienia = 1 AND zablokowany = 0"),
                json(res).get("razem").getAsInt());
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static void assertField(HttpResponse<String> res, String field) {
        assertEquals(400, res.statusCode(), res.body());
        JsonObject error = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", error.get("kod").getAsString());
        assertTrue(error.getAsJsonObject("pola").has(field), "pola should contain " + field + ": " + res.body());
    }

    private static HttpResponse<String> post(HttpClient client, String path, String body) throws Exception {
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
        return Integer.parseInt(scalar("SELECT id FROM uzytkownicy WHERE login = '" + login + "'"));
    }

    private static String scalar(String sql) throws Exception {
        try (Connection c = Database.getConnection(); Statement s = c.createStatement(); ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static int count(String sql) throws Exception {
        return Integer.parseInt(scalar(sql));
    }
}
