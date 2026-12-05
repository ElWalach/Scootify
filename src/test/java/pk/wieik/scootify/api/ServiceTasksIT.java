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
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code /api/service/*}: role guard, automatic tasks on read, prioritized list with distance and filters, start and
 * complete rules, relocation rows, day summary and the map. Each test builds its own scooters and tasks.
 */
class ServiceTasksIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String CREATED = "2026-05-01T08:00:00";
    private static final double[] IN_PARKING = {52.23, 21.01};
    private static final double[] NEAR = {52.2301, 21.0101};
    private static final double[] FAR = {52.40, 21.20};
    private static final double[] FAR_TWO = {52.41, 21.21};
    private static final double[] FAR_THREE = {52.45, 21.25};
    private static final String PARKING_POLYGON = "[[52.225,21.005],[52.225,21.015],[52.235,21.015],[52.235,21.005]]";
    private static final String AREA_POLYGON = "[[52.20,20.95],[52.20,21.10],[52.26,21.10],[52.26,20.95]]";

    private static TestDatabase db;
    private static TestServer server;
    private static final HttpClient ANON = HttpClient.newHttpClient();
    private static HttpClient kasia;
    private static HttpClient marek;
    private static HttpClient szef;
    private static HttpClient anna;
    private static HttpClient blokowany;
    private static int kasiaId;
    private static int marekId;
    private static int szefId;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        UserRepository users = new UserRepository();
        users.createUser("kasia", PASSWORD, 1);
        users.createUser("marek", PASSWORD, 1);
        users.createUser("blokowany", PASSWORD, 1);
        users.createUser("szef", PASSWORD, 2);
        users.createUser("anna", PASSWORD, 0);
        kasiaId = userId("kasia");
        marekId = userId("marek");
        szefId = userId("szef");
        exec("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        exec("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', ?)", PARKING_POLYGON);
        exec("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (2, 'Obszar', 'obszar', ?)", AREA_POLYGON);
        server = TestServer.start();
        kasia = loggedIn("kasia");
        marek = loggedIn("marek");
        szef = loggedIn("szef");
        anna = loggedIn("anna");
        blokowany = loggedIn("blokowany");
        exec("UPDATE uzytkownicy SET zablokowany = 1 WHERE login = 'blokowany'");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- roles ------------------------------------------------------------------------------------------------

    @Test
    void theServiceEndpointsAreForServiceStaffAndAdministratorsOnly() throws Exception {
        for (String path : new String[] {"/api/service/tasks", "/api/service/summary", "/api/service/map"}) {
            assertEquals(401, get(ANON, path).statusCode(), path);
            assertEquals(403, get(anna, path).statusCode(), path);
            assertEquals(403, get(blokowany, path).statusCode(), "a blocked account is refused: " + path);
            assertEquals(200, get(kasia, path).statusCode(), path);
            assertEquals(200, get(szef, path).statusCode(), path);
        }
        assertEquals(401, post(ANON, "/api/service/tasks/1/start", "{}").statusCode());
        assertEquals(403, postWithoutCsrf(kasia, "/api/service/tasks/1/start").statusCode(), "missing CSRF header");
        assertEquals(403, post(anna, "/api/service/tasks/1/start", "{}").statusCode());
        assertEquals(404, post(kasia, "/api/service/tasks/999999/start", "{}").statusCode());
        assertEquals(404, post(kasia, "/api/service/tasks/abc/start", "{}").statusCode());
        assertEquals(404, post(kasia, "/api/service/tasks/1/zakoncz", "{}").statusCode());
        assertEquals(405, post(kasia, "/api/service/tasks", "{}").statusCode());
    }

    // ---- automatic tasks --------------------------------------------------------------------------------------

    @Test
    void readingTheListRunsTheAutomaticRules() throws Exception {
        int low = scooter(12, "dostepna", IN_PARKING);
        int outside = scooter(60, "dostepna", FAR);
        int broken = scooter(70, "dostepna", NEAR);
        int report = report(broken, "nowe", "wysoki", kasiaId);

        JsonArray items = items(get(kasia, "/api/service/tasks?liczba=100"));

        JsonObject battery = find(items, low, "bateria");
        assertNotNull(battery, "a low-battery scooter gets a charging task");
        assertEquals("sredni", battery.get("priorytet").getAsString());
        assertEquals("otwarte", battery.get("status").getAsString());
        assertNotNull(find(items, outside, "poza_strefa"));
        JsonObject repair = find(items, broken, "naprawa");
        assertNotNull(repair, "an unresolved report gets a repair task");
        assertEquals("wysoki", repair.get("priorytet").getAsString());
        assertEquals(report, repair.getAsJsonObject("zgloszenie").get("id").getAsInt());
        assertEquals("opona", repair.getAsJsonObject("zgloszenie").get("kategoria").getAsString());
        assertEquals(kasiaId, repair.getAsJsonObject("przypisany").get("id").getAsInt());
        assertTrue(repair.get("hulajnogi").getAsJsonArray().isEmpty());
    }

    // ---- listing ----------------------------------------------------------------------------------------------

    @Test
    void sortsByPriorityThenDistanceWhenAPointIsGiven() throws Exception {
        int near = scooter(90, "dostepna", NEAR);
        int far = scooter(90, "dostepna", FAR);
        int urgent = scooter(90, "dostepna", FAR_TWO);
        int tNear = task("przeglad", near, "sredni", "otwarte", null);
        int tFar = task("przeglad", far, "sredni", "otwarte", null);
        int tUrgent = task("przeglad", urgent, "pilne", "otwarte", null);

        JsonArray items = items(get(kasia, "/api/service/tasks?lat=52.23&lng=21.01&liczba=100"));

        int iUrgent = indexOf(items, tUrgent);
        int iNear = indexOf(items, tNear);
        int iFar = indexOf(items, tFar);
        assertTrue(iUrgent < iNear && iNear < iFar, "pilne first, then the nearer of two sredni: " + iUrgent + " " + iNear + " " + iFar);
        assertTrue(items.get(iNear).getAsJsonObject().get("odleglosc").getAsInt() < 50);
        assertTrue(items.get(iFar).getAsJsonObject().get("odleglosc").getAsInt() > 10_000);
        assertTrue(items.get(iUrgent).getAsJsonObject().get("odleglosc").getAsInt() > 10_000);
        assertOrdered(items);

        JsonArray unsorted = items(get(kasia, "/api/service/tasks?liczba=100"));
        assertTrue(unsorted.get(indexOf(unsorted, tNear)).getAsJsonObject().get("odleglosc").isJsonNull(),
                "without a point there is no distance");
        assertOrdered(unsorted);
    }

    @Test
    void filtersByStatusTypeAndAssignee() throws Exception {
        int mine = scooter(90, "dostepna", NEAR);
        int taken = task("przeglad", mine, "niski", "w_toku", kasiaId);
        int done = task("przeglad", scooter(90, "dostepna", NEAR), "niski", "wykonane", kasiaId);
        exec("UPDATE zadania_serwisowe SET wykonano = ? WHERE id = ?", CREATED, done);
        int theirs = task("przeglad", scooter(90, "dostepna", NEAR), "niski", "otwarte", marekId);

        JsonArray open = items(get(kasia, "/api/service/tasks?liczba=100"));
        assertNotNull(find(open, taken));
        assertNull(find(open, done), "finished tasks are not in the default list");
        for (var e : open) {
            String status = e.getAsJsonObject().get("status").getAsString();
            assertTrue(status.equals("otwarte") || status.equals("w_toku"), status);
        }

        JsonArray finished = items(get(kasia, "/api/service/tasks?status=wykonane&liczba=100"));
        assertNotNull(find(finished, done));
        for (var e : finished) assertEquals("wykonane", e.getAsJsonObject().get("status").getAsString());

        JsonArray onlyMine = items(get(kasia, "/api/service/tasks?moje=true&liczba=100"));
        assertNotNull(find(onlyMine, taken));
        assertNull(find(onlyMine, theirs));
        for (var e : onlyMine) {
            assertEquals(kasiaId, e.getAsJsonObject().getAsJsonObject("przypisany").get("id").getAsInt());
        }

        JsonArray przeglady = items(get(kasia, "/api/service/tasks?typ=przeglad&liczba=100"));
        assertNotNull(find(przeglady, taken));
        for (var e : przeglady) assertEquals("przeglad", e.getAsJsonObject().get("typ").getAsString());
    }

    @Test
    void rejectsInvalidListParameters() throws Exception {
        assertField(get(kasia, "/api/service/tasks?status=zamkniete"), "status");
        assertField(get(kasia, "/api/service/tasks?status=anulowane"), "status");
        assertField(get(kasia, "/api/service/tasks?typ=zepsute"), "typ");
        assertField(get(kasia, "/api/service/tasks?moje=tak"), "moje");
        assertField(get(kasia, "/api/service/tasks?lat=abc&lng=21"), "lat");
        assertField(get(kasia, "/api/service/tasks?lat=52.2"), "lng");
        assertField(get(kasia, "/api/service/tasks?lng=21.0"), "lat");
        assertField(get(kasia, "/api/service/tasks?lat=95&lng=21"), "lat");
        assertField(get(kasia, "/api/service/tasks?lat=52&lng=181"), "lng");
        assertEquals(400, get(kasia, "/api/service/tasks?liczba=0").statusCode());
    }

    @Test
    void relocationShowsItsVehiclesAndTheNearestOneDecidesTheDistance() throws Exception {
        int far = scooter(80, "w_serwisie", FAR);
        int near = scooter(80, "w_serwisie", NEAR);
        int delivered = scooter(80, "w_serwisie", NEAR);
        int task = insertTask("relokacja", null, null, null, 1, "wysoki", "otwarte", null);
        exec("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (?, ?, 'do_pobrania')", task, far);
        exec("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (?, ?, 'w_vanie')", task, near);
        exec("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (?, ?, 'dostarczona')", task, delivered);

        JsonArray items = items(get(kasia, "/api/service/tasks?lat=52.23&lng=21.01&typ=relokacja&liczba=100"));
        JsonObject row = find(items, task);
        assertNotNull(row);
        assertTrue(row.get("hulajnoga").isJsonNull());
        assertEquals("Centrum", row.getAsJsonObject("strefaDocelowa").get("nazwa").getAsString());
        assertEquals(3, row.getAsJsonArray("hulajnogi").size());
        JsonObject first = row.getAsJsonArray("hulajnogi").get(0).getAsJsonObject();
        assertEquals("do_pobrania", first.get("status").getAsString());
        assertEquals(far, first.getAsJsonObject("hulajnoga").get("id").getAsInt());
        assertTrue(row.get("odleglosc").getAsInt() < 50, "the w_vanie vehicle near the point is the closest one");
    }

    // ---- start ------------------------------------------------------------------------------------------------

    @Test
    void startAssignsAnUnassignedTaskAndRefusesOtherServiceStaff() throws Exception {
        int id = task("przeglad", scooter(90, "dostepna", FAR_THREE), "niski", "otwarte", null);
        int theirs = task("przeglad", scooter(90, "dostepna", FAR_THREE), "niski", "otwarte", marekId);

        HttpResponse<String> started = post(kasia, "/api/service/tasks/" + id + "/start", "{}");
        assertEquals(200, started.statusCode(), started.body());
        JsonObject task = json(started);
        assertEquals("w_toku", task.get("status").getAsString());
        assertEquals(kasiaId, task.getAsJsonObject("przypisany").get("id").getAsInt());

        assertEquals(200, post(kasia, "/api/service/tasks/" + id + "/start", "{}").statusCode(), "starting again is harmless");
        assertEquals(409, post(marek, "/api/service/tasks/" + id + "/start", "{}").statusCode(), "someone else's work");
        assertEquals(409, post(kasia, "/api/service/tasks/" + theirs + "/start", "{}").statusCode(),
                "a task assigned to someone else is not taken over");
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zadanie' AND encja_id = " + id
                + " AND na_status = 'w_toku' AND zmienil_id = " + kasiaId));

        int done = task("przeglad", scooter(90, "dostepna", FAR_THREE), "niski", "wykonane", kasiaId);
        assertEquals(409, post(kasia, "/api/service/tasks/" + done + "/start", "{}").statusCode());
    }

    // ---- complete ---------------------------------------------------------------------------------------------

    @Test
    void completeNeedsAStartedTaskOfTheCallerAndAGenericType() throws Exception {
        int id = task("przeglad", scooter(90, "dostepna", FAR_THREE), "niski", "otwarte", null);
        assertEquals(409, post(kasia, "/api/service/tasks/" + id + "/complete", "{}").statusCode(), "not started yet");

        assertEquals(200, post(kasia, "/api/service/tasks/" + id + "/start", "{}").statusCode());
        assertEquals(403, post(marek, "/api/service/tasks/" + id + "/complete", "{}").statusCode(), "not my task");
        assertField(post(kasia, "/api/service/tasks/" + id + "/complete", "{\"notatka\":5}"), "notatka");
        assertField(post(kasia, "/api/service/tasks/" + id + "/complete", "{\"notatka\":\"" + "x".repeat(501) + "\"}"),
                "notatka");

        HttpResponse<String> done = post(kasia, "/api/service/tasks/" + id + "/complete", "{\"notatka\":\"  Zrobione  \"}");
        assertEquals(200, done.statusCode(), done.body());
        JsonObject task = json(done);
        assertEquals("wykonane", task.get("status").getAsString());
        assertFalse(task.get("wykonano").isJsonNull());
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zadanie' AND encja_id = " + id
                + " AND z_statusu = 'w_toku' AND na_status = 'wykonane' AND notatka = 'Zrobione'"));
        assertEquals(409, post(kasia, "/api/service/tasks/" + id + "/complete", "{}").statusCode(), "already finished");

        int battery = task("bateria", scooter(5, "do_naladowania", IN_PARKING), "wysoki", "otwarte", null);
        assertEquals(200, post(kasia, "/api/service/tasks/" + battery + "/start", "{}").statusCode());
        assertEquals(409, post(kasia, "/api/service/tasks/" + battery + "/complete", "{}").statusCode(),
                "charging tasks are finished by their own step");
    }

    @Test
    void completingAnOutOfZoneTaskMovesTheScooterIntoTheNearestParkingZone() throws Exception {
        int scooter = scooter(80, "dostepna", FAR_THREE);
        int id = pozaStrefaTask(scooter);
        assertEquals(200, post(kasia, "/api/service/tasks/" + id + "/start", "{}").statusCode());
        assertEquals(200, post(kasia, "/api/service/tasks/" + id + "/complete", "{}").statusCode());

        assertEquals(52.23, Double.parseDouble(text("SELECT szerokosc FROM hulajnogi WHERE id = " + scooter)), 1e-6);
        assertEquals(21.01, Double.parseDouble(text("SELECT dlugosc FROM hulajnogi WHERE id = " + scooter)), 1e-6);
        assertEquals("1", text("SELECT strefa_id FROM hulajnogi WHERE id = " + scooter));

        assertNull(find(items(get(kasia, "/api/service/tasks?liczba=100")), scooter, "poza_strefa"),
                "the scooter is in a zone now, so no new out-of-zone task appears");
    }

    // ---- summary ----------------------------------------------------------------------------------------------

    @Test
    void summaryCountsTodayAndTheOpenTasksPerKind() throws Exception {
        task("bateria", scooter(15, "dostepna", IN_PARKING), "sredni", "otwarte", null);
        int finished = task("przeglad", scooter(90, "dostepna", NEAR), "niski", "wykonane", kasiaId);
        String today = LocalDate.now(ZoneId.of("Europe/Warsaw")).toString();
        exec("UPDATE zadania_serwisowe SET wykonano = ? WHERE id = ?", today + "T10:00:00", finished);

        HttpResponse<String> res = get(kasia, "/api/service/summary");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject summary = json(res);

        int done = count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status = 'wykonane' AND wykonano >= '"
                + today + "T00:00:00' AND wykonano < '" + LocalDate.parse(today).plusDays(1) + "T00:00:00'");
        int open = count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status IN ('otwarte', 'w_toku')");
        assertTrue(done >= 1);
        assertEquals(done, summary.get("wykonaneDzis").getAsInt());
        assertEquals(open + done, summary.get("wszystkieDzis").getAsInt());

        JsonObject counts = summary.getAsJsonObject("liczniki");
        assertEquals(count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status IN ('otwarte', 'w_toku') AND typ = 'bateria'"),
                counts.get("bateria").getAsInt());
        assertEquals(count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status IN ('otwarte', 'w_toku') AND typ = 'naprawa'"),
                counts.get("usterki").getAsInt());
        assertEquals(count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status IN ('otwarte', 'w_toku') AND typ = 'poza_strefa'"),
                counts.get("pozaStrefa").getAsInt());
        assertEquals(count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status IN ('otwarte', 'w_toku') AND typ = 'relokacja'"),
                counts.get("relokacja").getAsInt());

        JsonObject shift = summary.getAsJsonObject("zmiana");
        assertEquals("08:00", shift.get("od").getAsString());
        assertEquals("16:00", shift.get("do").getAsString());
        assertEquals("KR 4521S", shift.get("van").getAsString());
    }

    // ---- map --------------------------------------------------------------------------------------------------

    @Test
    void mapListsEachScooterNeedingAttentionOnceWithTheStrongestReason() throws Exception {
        int battery = scooter(15, "dostepna", IN_PARKING);
        int outside = scooter(60, "dostepna", FAR);
        int batteryAndOutside = scooter(10, "dostepna", FAR_TWO);
        int broken = scooter(60, "dostepna", FAR_THREE);
        report(broken, "przypisane", "wysoki", kasiaId);
        int relocated = scooter(80, "w_serwisie", NEAR);
        int relocation = insertTask("relokacja", null, null, null, 1, "niski", "otwarte", null);
        exec("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (?, ?, 'do_pobrania')",
                relocation, relocated);
        int healthy = scooter(90, "dostepna", NEAR);

        HttpResponse<String> res = get(kasia, "/api/service/map");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject map = json(res);
        Map<Integer, String> reasons = new HashMap<>();
        Map<Integer, Integer> seen = new HashMap<>();
        for (var e : map.getAsJsonArray("hulajnogi")) {
            JsonObject pin = e.getAsJsonObject();
            int id = pin.get("id").getAsInt();
            reasons.put(id, pin.get("powod").getAsString());
            seen.merge(id, 1, Integer::sum);
        }
        assertEquals("bateria", reasons.get(battery));
        assertEquals("poza_strefa", reasons.get(outside));
        assertEquals("poza_strefa", reasons.get(batteryAndOutside), "out of zone outranks a low battery");
        assertEquals("usterka", reasons.get(broken), "a repair outranks an out-of-zone scooter");
        assertEquals("relokacja", reasons.get(relocated));
        assertFalse(reasons.containsKey(healthy));
        for (int count : seen.values()) assertEquals(1, count);

        JsonArray zones = map.getAsJsonArray("strefy");
        assertEquals(2, zones.size());
        assertEquals(4, zones.get(0).getAsJsonObject().getAsJsonArray("wielokat").size());
        assertNotNull(zones.get(0).getAsJsonObject().get("typ"));
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    /** A poza_strefa task created by the generator for the scooter (the list read runs the rules). */
    private static int pozaStrefaTask(int scooter) throws Exception {
        items(get(kasia, "/api/service/tasks?liczba=100"));
        return Integer.parseInt(text("SELECT id FROM zadania_serwisowe WHERE hulajnoga_id = " + scooter
                + " AND typ = 'poza_strefa' AND status = 'otwarte'"));
    }

    /** Neighbouring tasks: priority never gets more urgent going down; within a priority, distance never shrinks. */
    private static void assertOrdered(JsonArray items) {
        for (int i = 1; i < items.size(); i++) {
            JsonObject a = items.get(i - 1).getAsJsonObject();
            JsonObject b = items.get(i).getAsJsonObject();
            int rankA = rank(a.get("priorytet").getAsString());
            int rankB = rank(b.get("priorytet").getAsString());
            assertTrue(rankA <= rankB, "priority order broken at task " + b.get("id"));
            if (rankA == rankB) {
                assertTrue(distanceOf(a) <= distanceOf(b), "distance order broken at task " + b.get("id"));
            }
        }
    }

    /** Null distance (no point given) sorts last, as in the service. */
    private static int distanceOf(JsonObject task) {
        return task.get("odleglosc").isJsonNull() ? Integer.MAX_VALUE : task.get("odleglosc").getAsInt();
    }

    private static int rank(String priority) {
        return switch (priority) {
            case "pilne" -> 0;
            case "wysoki" -> 1;
            case "sredni" -> 2;
            default -> 3;
        };
    }

    private static int indexOf(JsonArray items, int taskId) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i).getAsJsonObject().get("id").getAsInt() == taskId) return i;
        }
        throw new AssertionError("task " + taskId + " not in list");
    }

    private static JsonObject find(JsonArray items, int taskId) {
        for (var e : items) {
            if (e.getAsJsonObject().get("id").getAsInt() == taskId) return e.getAsJsonObject();
        }
        return null;
    }

    private static JsonObject find(JsonArray items, int scooterId, String typ) {
        for (var e : items) {
            JsonObject t = e.getAsJsonObject();
            if (!t.get("typ").getAsString().equals(typ) || t.get("hulajnoga").isJsonNull()) continue;
            if (t.getAsJsonObject("hulajnoga").get("id").getAsInt() == scooterId) return t;
        }
        return null;
    }

    private static void assertField(HttpResponse<String> res, String field) {
        assertEquals(400, res.statusCode(), res.body());
        JsonObject error = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", error.get("kod").getAsString());
        assertTrue(error.getAsJsonObject("pola").has(field), "pola should contain " + field + ": " + res.body());
    }

    private static int scooter(int battery, String status, double[] at) throws Exception {
        return insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                + "VALUES (?, 1, 1, ?, ?, ?, ?)", "SV-" + System.nanoTime(), battery, status, at[0], at[1]);
    }

    private static int task(String typ, int scooter, String priority, String status, Integer assignee) throws Exception {
        return insertTask(typ, scooter, null, assignee, null, priority, status, null);
    }

    private static int insertTask(String typ, Integer scooter, Integer report, Integer assignee, Integer zone,
                                  String priority, String status, String note) throws Exception {
        return insert("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, przypisany_id, "
                + "strefa_docelowa_id, priorytet, status, notatka, utworzono) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)",
                typ, scooter, report, assignee, zone, priority, status, note, CREATED);
    }

    private static int report(int scooter, String status, String priority, Integer assignee) throws Exception {
        return insert("INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, opis, priorytet, status, "
                + "przypisany_id, utworzono) VALUES (?, ?, 'opona', 'Przebita', ?, ?, ?, ?)",
                scooter, kasiaId, priority, status, assignee, CREATED);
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

    private static JsonArray items(HttpResponse<String> res) {
        assertEquals(200, res.statusCode(), res.body());
        return json(res).getAsJsonArray("elementy");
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

    private static int userId(String login) throws Exception {
        return Integer.parseInt(text("SELECT id FROM uzytkownicy WHERE login = '" + login + "'"));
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

    private static String text(String sql) throws Exception {
        try (Connection c = Database.getConnection();
             Statement s = c.createStatement();
             ResultSet rs = s.executeQuery(sql)) {
            rs.next();
            return rs.getString(1);
        }
    }

    private static int count(String sql) throws Exception {
        return Integer.parseInt(text(sql));
    }

    private static void bind(PreparedStatement ps, Object... params) throws Exception {
        for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
    }
}
