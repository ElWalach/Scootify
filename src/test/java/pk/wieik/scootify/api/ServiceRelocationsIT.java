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

import java.io.ByteArrayOutputStream;
import java.net.CookieManager;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@code /api/service/relocations/*}: pickup into the van, delivery with control photo, GPS-in-zone check, form
 * validation, scooter and history side effects, and task completion after the last vehicle. Each test builds its own
 * scooters and tasks.
 */
class ServiceRelocationsIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String CREATED = "2026-05-01T08:00:00";
    private static final String PARKING_POLYGON = "[[52.225,21.005],[52.225,21.015],[52.235,21.015],[52.235,21.005]]";
    private static final double[] IN_ZONE = {52.23, 21.01};
    private static final double[] NEAR_OUTSIDE = {52.2400, 21.0100}; // about 1.1 km north of the zone centre
    private static final double[] FAR = {52.40, 21.20};
    private static final byte[] JPEG = bytes(0xFF, 0xD8, 0xFF, 0xE0, 1, 2, 3, 4);
    private static final byte[] PNG = bytes(0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 9, 9);
    private static final AtomicInteger SEQ = new AtomicInteger();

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
        exec("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        exec("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', ?)", PARKING_POLYGON);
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

    // ---- roles and reads --------------------------------------------------------------------------------------

    @Test
    void theRelocationDetailIsForServiceStaffAndOnlyForRelocations() throws Exception {
        int task = relocation("otwarte", null);
        assertEquals(401, get(ANON, "/api/service/relocations/" + task).statusCode());
        assertEquals(403, get(anna, "/api/service/relocations/" + task).statusCode());
        assertEquals(403, get(blokowany, "/api/service/relocations/" + task).statusCode());
        assertEquals(200, get(kasia, "/api/service/relocations/" + task).statusCode());
        assertEquals(200, get(szef, "/api/service/relocations/" + task).statusCode(), "administrators too");

        assertEquals(404, get(kasia, "/api/service/relocations/999999").statusCode());
        assertEquals(404, get(kasia, "/api/service/relocations/abc").statusCode());
        assertEquals(404, get(kasia, "/api/service/relocations").statusCode());
        int przeglad = task("przeglad", scooter(90, "dostepna", IN_ZONE), "niski", "otwarte", null);
        assertEquals(404, get(kasia, "/api/service/relocations/" + przeglad).statusCode(), "not a relocation");
    }

    @Test
    void detailShowsTheVehiclesTheTargetZoneAndTheChecklistCopy() throws Exception {
        int task = relocation("w_toku", kasiaId);
        int vehicle = scooter(80, "dostepna", FAR);
        vehicle(task, vehicle, "do_pobrania");

        HttpResponse<String> res = get(kasia, "/api/service/relocations/" + task);
        assertEquals(200, res.statusCode(), res.body());
        JsonObject body = json(res);

        JsonObject zadanie = body.getAsJsonObject("zadanie");
        assertEquals(task, zadanie.get("id").getAsInt());
        assertEquals("relokacja", zadanie.get("typ").getAsString());
        assertEquals("w_toku", zadanie.get("status").getAsString());

        JsonObject strefa = body.getAsJsonObject("strefaDocelowa");
        assertEquals("Centrum", strefa.get("nazwa").getAsString());
        assertEquals(4, strefa.getAsJsonArray("wielokat").size());
        assertEquals(52.23, strefa.getAsJsonArray("srodek").get(0).getAsDouble(), 1e-6);
        assertEquals(21.01, strefa.getAsJsonArray("srodek").get(1).getAsDouble(), 1e-6);

        JsonArray pojazdy = body.getAsJsonArray("pojazdy");
        assertEquals(1, pojazdy.size());
        JsonObject first = pojazdy.get(0).getAsJsonObject();
        assertEquals("do_pobrania", first.get("status").getAsString());
        assertEquals(vehicle, first.getAsJsonObject("hulajnoga").get("id").getAsInt());
        assertTrue(first.get("zdjecie").isJsonNull());

        JsonArray checklista = body.getAsJsonArray("checklista");
        assertEquals(3, checklista.size());
        assertEquals("nie_blokuje_chodnika", checklista.get(0).getAsJsonObject().get("klucz").getAsString());
        assertEquals("Nie blokuje chodnika ani przejścia", checklista.get(0).getAsJsonObject().get("opis").getAsString());
        assertEquals("w_strefie", checklista.get(2).getAsJsonObject().get("klucz").getAsString());
    }

    // ---- pickup -----------------------------------------------------------------------------------------------

    @Test
    void pickupPutsTheVehicleInTheVanAndTheScooterIntoService() throws Exception {
        int scooter = scooter(80, "dostepna", FAR);
        int task = relocation("otwarte", null);
        vehicle(task, scooter, "do_pobrania");

        assertEquals(409, post(kasia, pickup(task, scooter), "{}").statusCode(), "the task is not started yet");
        assertEquals(200, post(kasia, "/api/service/tasks/" + task + "/start", "{}").statusCode());
        assertEquals(403, post(marek, pickup(task, scooter), "{}").statusCode(), "the task is someone else's");
        assertEquals(404, post(kasia, pickup(task, 999_999), "{}").statusCode(), "a scooter outside the task");

        HttpResponse<String> res = post(kasia, pickup(task, scooter), "{}");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("w_vanie", vehicleStatus(task, scooter));
        assertEquals("w_serwisie", text("SELECT status FROM hulajnogi WHERE id = " + scooter));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = " + scooter
                + " AND z_statusu = 'dostepna' AND na_status = 'w_serwisie' AND zmienil_id = " + kasiaId));
        JsonObject view = json(res);
        assertEquals("w_vanie", view.getAsJsonArray("pojazdy").get(0).getAsJsonObject().get("status").getAsString());
        assertEquals("w_serwisie", view.getAsJsonArray("pojazdy").get(0).getAsJsonObject().getAsJsonObject("hulajnoga")
                .get("status").getAsString());

        assertEquals(409, post(kasia, pickup(task, scooter), "{}").statusCode(), "already in the van");
    }

    @Test
    void pickupRefusesAScooterThatIsInUseOrReserved() throws Exception {
        int task = relocation("w_toku", kasiaId);
        int rented = scooter(80, "w_uzyciu", FAR);
        int reserved = scooter(80, "zarezerwowana", FAR);
        vehicle(task, rented, "do_pobrania");
        vehicle(task, reserved, "do_pobrania");

        assertEquals(409, post(kasia, pickup(task, rented), "{}").statusCode());
        assertEquals(409, post(kasia, pickup(task, reserved), "{}").statusCode());
        assertEquals("do_pobrania", vehicleStatus(task, rented));
        assertEquals("w_uzyciu", text("SELECT status FROM hulajnogi WHERE id = " + rented));
    }

    // ---- delivery: validation and zone ------------------------------------------------------------------------

    @Test
    void deliveryNeedsAPhotoACompleteChecklistAndCoordinates() throws Exception {
        int task = relocation("w_toku", kasiaId);
        int scooter = scooter(80, "w_serwisie", FAR);
        vehicle(task, scooter, "w_vanie");
        String url = deliverUrl(task, scooter);

        assertEquals(400, post(kasia, url, "{}").statusCode(), "a JSON body is not a delivery");
        assertFieldError(deliver(kasia, task, scooter, delivery(null, null, IN_ZONE, ALL_JSON)), "zdjecie");
        assertFieldError(deliver(kasia, task, scooter, delivery(new byte[0], "image/jpeg", IN_ZONE, ALL_JSON)), "zdjecie");
        assertFieldError(deliver(kasia, task, scooter, delivery(bytesOf("nie zdjecie"), "image/jpeg", IN_ZONE, ALL_JSON)),
                "zdjecie", "text with a JPEG type");
        assertFieldError(deliver(kasia, task, scooter, delivery(JPEG, "image/png", IN_ZONE, ALL_JSON)), "zdjecie",
                "JPEG declared as PNG");
        assertFieldError(deliver(kasia, task, scooter, delivery(JPEG, "image/jpeg", IN_ZONE,
                "[\"stoi_pionowo\",\"w_strefie\"]")), "checklista", "one checklist item is missing");
        assertFieldError(deliver(kasia, task, scooter, delivery(JPEG, "image/jpeg", IN_ZONE,
                "[\"nie_blokuje_chodnika\",\"stoi_pionowo\",\"w_strefie\",\"x\"]")), "checklista", "an unknown key");
        assertFieldError(deliver(kasia, task, scooter, delivery(JPEG, "image/jpeg", IN_ZONE, "{}")), "checklista");
        assertFieldError(deliver(kasia, task, scooter, delivery(JPEG, "image/jpeg", IN_ZONE, null)), "checklista");
        assertFieldError(deliver(kasia, task, scooter, delivery(JPEG, "image/jpeg", new double[] {95, 21.01}, ALL_JSON)),
                "szerokosc");
        List<Part> noLatitude = new ArrayList<>(delivery(JPEG, "image/jpeg", IN_ZONE, ALL_JSON));
        noLatitude.removeIf(part -> part.name().equals("szerokosc"));
        assertFieldError(deliver(kasia, task, scooter, noLatitude), "szerokosc", "the latitude is required");

        assertEquals("w_vanie", vehicleStatus(task, scooter), "nothing was changed by the refused requests");
        assertEquals(0, count("SELECT COUNT(*) FROM relokacje_pojazdy WHERE zadanie_id = " + task
                + " AND zdjecie IS NOT NULL"));
    }

    @Test
    void deliveryOutsideTheTargetZoneIsRefusedWithTheDistance() throws Exception {
        int task = relocation("w_toku", kasiaId);
        int scooter = scooter(80, "w_serwisie", IN_ZONE);
        vehicle(task, scooter, "w_vanie");

        HttpResponse<String> far = deliver(kasia, task, scooter, delivery(JPEG, "image/jpeg", FAR, ALL_JSON));
        assertEquals(422, far.statusCode(), far.body());
        JsonObject error = json(far).getAsJsonObject("blad");
        assertEquals("POZA_STREFA", error.get("kod").getAsString());
        assertTrue(error.get("komunikat").getAsString().contains("„Centrum”"));
        int farMetres = metres(error.get("komunikat").getAsString());
        assertTrue(farMetres > 10_000, "about 20 km away: " + farMetres);

        HttpResponse<String> near = deliver(kasia, task, scooter, delivery(PNG, "image/png", NEAR_OUTSIDE, ALL_JSON));
        assertEquals(422, near.statusCode(), near.body());
        int nearMetres = metres(json(near).getAsJsonObject("blad").get("komunikat").getAsString());
        assertTrue(nearMetres > 1000 && nearMetres < 1200, "about 1.1 km: " + nearMetres);

        assertEquals("w_vanie", vehicleStatus(task, scooter));
        assertEquals("w_serwisie", text("SELECT status FROM hulajnogi WHERE id = " + scooter));
        assertEquals("1", text("SELECT COUNT(*) FROM zadania_serwisowe WHERE id = " + task + " AND status = 'w_toku'"));
    }

    // ---- delivery: success, completion ------------------------------------------------------------------------

    @Test
    void deliveryStoresThePhotoMovesTheScooterAndCompletesTheTaskWhenAllAreDelivered() throws Exception {
        int task = relocation("w_toku", kasiaId);
        int first = scooter(80, "dostepna", FAR);
        int second = scooter(60, "do_naladowania", FAR);
        vehicle(task, first, "do_pobrania");
        vehicle(task, second, "do_pobrania");
        assertEquals(409, deliver(kasia, task, second, delivery(JPEG, "image/jpeg", IN_ZONE, ALL_JSON)).statusCode(),
                "delivery needs the vehicle in the van");
        assertEquals(200, post(kasia, pickup(task, first), "{}").statusCode());

        HttpResponse<String> res = deliver(kasia, task, first, delivery(JPEG, "image/jpeg", IN_ZONE, ALL_JSON));
        assertEquals(200, res.statusCode(), res.body());
        JsonObject view = json(res);
        assertEquals("w_toku", view.getAsJsonObject("zadanie").get("status").getAsString(), "one vehicle is left");
        JsonObject delivered = pojazd(view, first);
        assertEquals("dostarczona", delivered.get("status").getAsString());
        String photoUrl = delivered.get("zdjecie").getAsString();
        assertTrue(photoUrl.startsWith("/api/uploads/") && photoUrl.endsWith(".jpg"), photoUrl);

        assertEquals("dostepna", text("SELECT status FROM hulajnogi WHERE id = " + first));
        assertEquals("1", text("SELECT strefa_id FROM hulajnogi WHERE id = " + first));
        assertEquals(52.23, Double.parseDouble(text("SELECT szerokosc FROM hulajnogi WHERE id = " + first)), 1e-6);
        assertEquals(21.01, Double.parseDouble(text("SELECT dlugosc FROM hulajnogi WHERE id = " + first)), 1e-6);
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'hulajnoga' AND encja_id = " + first
                + " AND z_statusu = 'w_serwisie' AND na_status = 'dostepna' AND zmienil_id = " + kasiaId));
        String checklist = text("SELECT checklista FROM relokacje_pojazdy WHERE zadanie_id = " + task
                + " AND hulajnoga_id = " + first);
        assertTrue(checklist.contains("nie_blokuje_chodnika") && checklist.contains("stoi_pionowo")
                && checklist.contains("w_strefie"), checklist);

        HttpResponse<byte[]> photo = getBytes(kasia, photoUrl);
        assertEquals(200, photo.statusCode());
        assertEquals("image/jpeg", photo.headers().firstValue("Content-Type").orElse(""));
        assertArrayEquals(JPEG, photo.body());

        assertEquals(409, deliver(kasia, task, first, delivery(JPEG, "image/jpeg", IN_ZONE, ALL_JSON)).statusCode(),
                "already delivered");
        assertEquals(409, post(kasia, pickup(task, first), "{}").statusCode());

        assertEquals(200, post(kasia, pickup(task, second), "{}").statusCode());
        HttpResponse<String> last = deliver(kasia, task, second, delivery(PNG, "image/png", IN_ZONE, ALL_JSON));
        assertEquals(200, last.statusCode(), last.body());
        JsonObject done = json(last).getAsJsonObject("zadanie");
        assertEquals("wykonane", done.get("status").getAsString());
        assertFalse(done.get("wykonano").isJsonNull());
        assertEquals("wykonane", text("SELECT status FROM zadania_serwisowe WHERE id = " + task));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zadanie' AND encja_id = " + task
                + " AND z_statusu = 'w_toku' AND na_status = 'wykonane' AND zmienil_id = " + kasiaId));
        assertEquals(409, post(kasia, pickup(task, second), "{}").statusCode(), "the task is finished");
        assertEquals(409, deliver(kasia, task, second, delivery(PNG, "image/png", IN_ZONE, ALL_JSON)).statusCode());
    }

    @Test
    void onlyTheAssigneeCanDeliver() throws Exception {
        int task = relocation("w_toku", kasiaId);
        int scooter = scooter(80, "w_serwisie", FAR);
        vehicle(task, scooter, "w_vanie");

        assertEquals(403, deliver(marek, task, scooter, delivery(JPEG, "image/jpeg", IN_ZONE, ALL_JSON)).statusCode());
        assertEquals("w_vanie", vehicleStatus(task, scooter));
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static final String ALL_JSON = "[\"nie_blokuje_chodnika\",\"stoi_pionowo\",\"w_strefie\"]";

    private record Part(String name, String filename, String type, byte[] data) {}

    /** The delivery form; {@code photo} null leaves the photo part out, {@code checklistJson} null the checklist. */
    private static List<Part> delivery(byte[] photo, String photoType, double[] at, String checklistJson) {
        List<Part> parts = new ArrayList<>();
        if (photo != null) parts.add(new Part("zdjecie", "zdjecie.bin", photoType, photo));
        parts.add(new Part("szerokosc", null, null, bytesOf(Double.toString(at[0]))));
        parts.add(new Part("dlugosc", null, null, bytesOf(Double.toString(at[1]))));
        if (checklistJson != null) parts.add(new Part("checklista", null, null, bytesOf(checklistJson)));
        return parts;
    }

    private static byte[] bytesOf(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static HttpResponse<String> deliver(HttpClient client, int task, int scooter, List<Part> parts) throws Exception {
        String boundary = "----scootify" + System.nanoTime();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (Part part : parts) {
            StringBuilder head = new StringBuilder("--" + boundary + "\r\nContent-Disposition: form-data; name=\""
                    + part.name() + "\"");
            if (part.filename() != null) head.append("; filename=\"").append(part.filename()).append('"');
            head.append("\r\n");
            if (part.type() != null) head.append("Content-Type: ").append(part.type()).append("\r\n");
            head.append("\r\n");
            out.write(head.toString().getBytes(StandardCharsets.UTF_8));
            out.write(part.data());
            out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        }
        out.write(("--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return client.send(HttpRequest.newBuilder(server.uri(deliverUrl(task, scooter)))
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray())).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String deliverUrl(int task, int scooter) {
        return "/api/service/relocations/" + task + "/vehicles/" + scooter + "/deliver";
    }

    private static String pickup(int task, int scooter) {
        return "/api/service/relocations/" + task + "/vehicles/" + scooter + "/pickup";
    }

    private static JsonObject pojazd(JsonObject view, int scooter) {
        for (var e : view.getAsJsonArray("pojazdy")) {
            JsonObject p = e.getAsJsonObject();
            if (p.getAsJsonObject("hulajnoga").get("id").getAsInt() == scooter) return p;
        }
        throw new AssertionError("vehicle " + scooter + " not in " + view);
    }

    private static void assertFieldError(HttpResponse<String> res, String field) {
        assertFieldError(res, field, "");
    }

    private static void assertFieldError(HttpResponse<String> res, String field, String why) {
        assertEquals(400, res.statusCode(), why + " " + res.body());
        JsonObject error = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", error.get("kod").getAsString());
        assertTrue(error.getAsJsonObject("pola").has(field), "pola should contain " + field + ": " + res.body());
    }

    private static int metres(String message) {
        Matcher m = Pattern.compile("(\\d+) m od jej środka").matcher(message);
        assertTrue(m.find(), message);
        return Integer.parseInt(m.group(1));
    }

    private static int scooter(int battery, String status, double[] at) throws Exception {
        return insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                + "VALUES (?, 1, 1, ?, ?, ?, ?)", "RL-" + SEQ.incrementAndGet() + "-" + System.nanoTime(), battery, status,
                at[0], at[1]);
    }

    private static int relocation(String status, Integer assignee) throws Exception {
        return task("relokacja", null, "wysoki", status, assignee);
    }

    private static int task(String typ, Integer scooter, String priority, String status, Integer assignee)
            throws Exception {
        return insert("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, przypisany_id, strefa_docelowa_id, priorytet, "
                + "status, utworzono) VALUES (?, ?, ?, ?, ?, ?, ?)", typ, scooter, assignee,
                "relokacja".equals(typ) ? 1 : null, priority, status, CREATED);
    }

    private static void vehicle(int task, int scooter, String status) throws Exception {
        exec("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (?, ?, ?)", task, scooter, status);
    }

    private static String vehicleStatus(int task, int scooter) throws Exception {
        return text("SELECT status FROM relokacje_pojazdy WHERE zadanie_id = " + task + " AND hulajnoga_id = " + scooter);
    }

    private static HttpResponse<String> post(HttpClient client, String path, String body) throws Exception {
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

    private static byte[] bytes(int... values) {
        byte[] out = new byte[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (byte) values[i];
        return out;
    }
}
