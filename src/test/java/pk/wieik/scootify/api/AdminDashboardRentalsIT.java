package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

/** /api/admin/dashboard and /api/admin/rentals(.csv) on a seeded fixture; admin session via POST /api/auth/login. */
class AdminDashboardRentalsIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final String EVIL_NAME = "=Evil, \"Bob\"";
    private static TestDatabase db;
    private static TestServer server;
    private static HttpClient admin;
    private static HttpClient client;
    private static final List<Long> rides = new ArrayList<>();

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        long zone = insert("INSERT INTO strefy (nazwa) VALUES ('Rynek')");
        long model = insert("INSERT INTO modele (producent, nazwa, max_predkosc, zasieg_km) VALUES ('X', 'Y', 25, 30)");
        long[] sc = new long[8];
        Object[][] scooters = {
                {"SC-0001", 80, "dostepna"}, {"SC-0002", 50, "w_uzyciu"}, {"SC-0003", 5, "w_serwisie"},
                {"SC-0004", 9, "do_naladowania"}, {"SC-0005", 70, "zarezerwowana"}, {"SC-0006", 10, "dostepna"},
                {"SC-0007", 100, "dostepna"}};
        for (int i = 0; i < scooters.length; i++) {
            sc[i + 1] = insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES (?, ?, ?, ?, ?, 50.06, 19.94)", scooters[i][0], model, zone, scooters[i][1], scooters[i][2]);
        }

        long adminId = user("admin", 2, null, null);
        long clientId = user("klient", 0, "Klient Testowy", "klient@example.com");
        long anna = user("anna", 0, "Anna Nowak", "anna@example.com");
        long bob = user("bob", 0, EVIL_NAME, "bob@example.com");
        long carol = user("carol", 0, null, null); // stage-1 style account: only a login

        LocalDateTime now = Timestamps.now();
        String running = Timestamps.format(now.minusMinutes(10));
        rides.add(ride(anna, sc[1], "2025-03-10T10:00:00", "2025-03-10T10:10:00", 6.00, 0, "zakonczony"));
        rides.add(ride(anna, sc[2], "2025-03-11T09:00:00", "2025-03-11T09:30:00", 12.50, 5.00, "nieoplacony"));
        rides.add(ride(bob, sc[1], "2025-03-12T12:00:00", "2025-03-12T12:05:00", 3.00, 0, "zakonczony"));
        rides.add(ride(bob, sc[3], "2025-03-13T08:00:00", null, 0, 0, "anulowany"));
        rides.add(ride(carol, sc[2], running, null, 0, 0, "aktywny"));

        String today = Timestamps.format(now.toLocalDate().atTime(12, 0));
        String yesterday = Timestamps.format(now.toLocalDate().minusDays(1).atTime(12, 0));
        String older = Timestamps.format(now.toLocalDate().minusDays(2).atTime(12, 0));
        tx(anna, "przejazd", -5.00, today);
        tx(anna, "kara", -10.00, today);
        tx(anna, "pakiet", -30.00, today);
        tx(anna, "doladowanie", 100.00, today); // not revenue
        tx(anna, "przejazd", -7.50, yesterday);
        tx(anna, "przejazd", -99.00, older); // neither day

        // 7 unresolved + 1 resolved; 2 created today
        report(sc[1], "inne", "niski", "nowe", today);
        report(sc[2], "hamulec", "pilne", "nowe", today);
        report(sc[3], "bateria", "sredni", "przypisane", older);
        report(sc[4], "opona", "wysoki", "w_naprawie", Timestamps.format(now.minusDays(5)));
        report(sc[5], "oswietlenie", "wysoki", "nowe", Timestamps.format(now.minusDays(9)));
        report(sc[6], "kod_qr", "niski", "nowe", Timestamps.format(now.minusDays(8)));
        report(sc[7], "inne", "niski", "nowe", Timestamps.format(now.minusDays(7)));
        report(sc[1], "hamulec", "pilne", "rozwiazane", older);

        server = TestServer.start();
        admin = login("admin");
        client = login("klient");
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static long insert(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            ps.executeUpdate();
            try (ResultSet rs = c.createStatement().executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static long user(String login, int level, String name, String email) throws Exception {
        return insert("INSERT INTO uzytkownicy (login, haslo, uprawnienia, imie_nazwisko, email) VALUES (?, ?, ?, ?, ?)",
                login, PasswordUtil.hashPassword(PASSWORD), level, name, email);
    }

    private static long ride(long user, long scooter, String start, String end, double cost, double extra, String status)
            throws Exception {
        return insert("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, zakonczenie, koszt, "
                + "oplata_dodatkowa, status) VALUES (?, ?, ?, ?, ?, ?, ?)", user, scooter, start, end, cost, extra, status);
    }

    private static void tx(long user, String type, double amount, String at) throws Exception {
        insert("INSERT INTO transakcje (uzytkownik_id, typ, kwota, utworzono) VALUES (?, ?, ?, ?)", user, type, amount, at);
    }

    private static void report(long scooter, String category, String priority, String status, String at) throws Exception {
        insert("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, status, utworzono) VALUES (?, ?, ?, ?, ?)",
                scooter, category, priority, status, at);
    }

    private static HttpClient login(String login) throws Exception {
        HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        HttpResponse<String> res = http.send(HttpRequest.newBuilder(server.uri("/api/auth/login"))
                .header("X-Requested-With", "XMLHttpRequest").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(Json.toJson(Map.of("login", login, "haslo", PASSWORD))))
                .build(), HttpResponse.BodyHandlers.ofString());
        assertEquals(200, res.statusCode(), res.body());
        return http;
    }

    private static HttpResponse<String> get(HttpClient http, String path) throws Exception {
        return http.send(HttpRequest.newBuilder(server.uri(path)).GET().build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> getAnonymous(String path) throws Exception {
        return get(HttpClient.newHttpClient(), path);
    }

    private static JsonObject json(HttpResponse<String> res) {
        return JsonParser.parseString(res.body()).getAsJsonObject();
    }

    private static String enc(String s) {
        return URLEncoder.encode(s, StandardCharsets.UTF_8);
    }

    private static JsonObject rentals(String query) throws Exception {
        HttpResponse<String> res = get(admin, "/api/admin/rentals" + query);
        assertEquals(200, res.statusCode(), res.body());
        return json(res);
    }

    private static List<String> numbers(JsonObject page) {
        List<String> out = new ArrayList<>();
        for (var e : page.getAsJsonArray("elementy")) out.add(e.getAsJsonObject().get("numer").getAsString());
        return out;
    }

    private static String numer(int index) {
        return String.format("W-%06d", rides.get(index));
    }

    // ---- dashboard --------------------------------------------------------------------------------------------

    @Test
    void dashboardKpisOnSeededFixture() throws Exception {
        HttpResponse<String> res = get(admin, "/api/admin/dashboard");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject kpi = json(res).getAsJsonObject("kpi");
        assertEquals(1, kpi.get("wUzyciu").getAsInt());
        assertEquals(3, kpi.get("dostepne").getAsInt());
        assertEquals(1, kpi.get("wSerwisie").getAsInt());
        assertEquals(1, kpi.get("doNaladowania").getAsInt());
        assertEquals(1, kpi.get("zarezerwowane").getAsInt());
        assertEquals(45.00, kpi.get("przychodDzis").getAsDouble(), 1e-9);
        assertEquals(7.50, kpi.get("przychodWczoraj").getAsDouble(), 1e-9);
        assertEquals(2, kpi.get("noweZgloszeniaDzis").getAsInt());
        assertEquals(2, kpi.get("krytyczneBaterie").getAsInt()); // 5% and 9%; exactly 10% is not critical
    }

    @Test
    void dashboardStatusDistributionListsEveryStatusInFixedOrder() throws Exception {
        JsonArray dist = json(get(admin, "/api/admin/dashboard")).getAsJsonArray("rozkladStatusow");
        List<String> flat = new ArrayList<>();
        for (var e : dist) flat.add(e.getAsJsonObject().get("status").getAsString() + "=" + e.getAsJsonObject().get("liczba"));
        assertEquals(List.of("dostepna=3", "zarezerwowana=1", "w_uzyciu=1", "do_naladowania=1", "w_serwisie=1"), flat);
    }

    @Test
    void dashboardOpenReportsAreTopFiveByPriorityThenAge() throws Exception {
        JsonArray open = json(get(admin, "/api/admin/dashboard")).getAsJsonArray("biezaceZgloszenia");
        assertEquals(5, open.size());
        List<String> order = new ArrayList<>();
        for (var e : open) order.add(e.getAsJsonObject().get("priorytet").getAsString() + "/"
                + e.getAsJsonObject().get("kategoria").getAsString());
        // pilne (hamulec; the resolved one is excluded), then wysoki oldest first (oswietlenie 9d, opona 5d), then sredni, niski
        assertEquals(List.of("pilne/hamulec", "wysoki/oswietlenie", "wysoki/opona", "sredni/bateria", "niski/kod_qr"), order);
        JsonObject first = open.get(0).getAsJsonObject();
        assertEquals("SC-0002", first.getAsJsonObject("hulajnoga").get("kodQr").getAsString());
        assertTrue(first.getAsJsonObject("hulajnoga").get("id").getAsInt() > 0);
        assertFalse(first.get("utworzono").getAsString().isBlank());
    }

    @Test
    void adminEndpointsRequireAnAdministrator() throws Exception {
        for (String path : List.of("/api/admin/dashboard", "/api/admin/rentals", "/api/admin/rentals.csv")) {
            assertEquals(401, getAnonymous(path).statusCode(), path);
            HttpResponse<String> forbidden = get(client, path);
            assertEquals(403, forbidden.statusCode(), path);
            assertEquals("BRAK_UPRAWNIEN", json(forbidden).getAsJsonObject("blad").get("kod").getAsString());
        }
    }

    // ---- rentals ----------------------------------------------------------------------------------------------

    @Test
    void rentalsDefaultToNewestFirstWithShapeFromTheContract() throws Exception {
        JsonObject page = rentals("");
        assertEquals(5, page.get("razem").getAsInt());
        assertEquals(1, page.get("strona").getAsInt());
        assertEquals(20, page.get("liczba").getAsInt());
        assertEquals(List.of(numer(4), numer(3), numer(2), numer(1), numer(0)), numbers(page));

        JsonObject unpaid = page.getAsJsonArray("elementy").get(3).getAsJsonObject();
        assertEquals(rides.get(1).intValue(), unpaid.get("id").getAsInt());
        assertEquals("Anna Nowak", unpaid.getAsJsonObject("klient").get("imieNazwisko").getAsString());
        assertEquals("anna@example.com", unpaid.getAsJsonObject("klient").get("email").getAsString());
        assertEquals("SC-0002", unpaid.getAsJsonObject("hulajnoga").get("kodQr").getAsString());
        assertEquals("2025-03-11T09:00:00", unpaid.get("rozpoczecie").getAsString());
        assertEquals(1800, unpaid.get("czasSek").getAsLong());
        assertEquals(17.50, unpaid.get("koszt").getAsDouble(), 1e-9); // fare + extra fee
        assertEquals("nieoplacony", unpaid.get("status").getAsString());

        JsonObject active = page.getAsJsonArray("elementy").get(0).getAsJsonObject();
        assertEquals("carol", active.getAsJsonObject("klient").get("imieNazwisko").getAsString()); // login fallback
        assertTrue(active.getAsJsonObject("klient").get("email").isJsonNull());
        long running = active.get("czasSek").getAsLong();
        assertTrue(running >= 600 && running < 700, "running ride lasts ~10 min, was " + running);
        assertEquals(0, page.getAsJsonArray("elementy").get(1).getAsJsonObject().get("czasSek").getAsLong()); // cancelled
    }

    @Test
    void rentalsFilterByStatus() throws Exception {
        assertEquals(List.of(numer(1)), numbers(rentals("?status=nieoplacony")));
        assertEquals(List.of(numer(4)), numbers(rentals("?status=aktywny")));
        assertEquals(2, rentals("?status=zakonczony").get("razem").getAsInt());
    }

    @Test
    void rentalsSearchByClientNameEmailOrScooterCode() throws Exception {
        assertEquals(List.of(numer(1), numer(0)), numbers(rentals("?q=" + enc("anna"))));
        assertEquals(List.of(numer(1), numer(0)), numbers(rentals("?q=" + enc("NOWAK"))));
        assertEquals(List.of(numer(3), numer(2)), numbers(rentals("?q=" + enc("bob@example"))));
        assertEquals(List.of(numer(3)), numbers(rentals("?q=" + enc("SC-0003"))));
        assertEquals(List.of(numer(2)), numbers(rentals("?q=" + enc("Evil, \"Bob\"") + "&od=2025-03-12&do=2025-03-12")));
        assertEquals(0, rentals("?q=" + enc("%")).get("razem").getAsInt()); // LIKE wildcards are literal
        assertEquals(0, rentals("?q=" + enc("_")).get("razem").getAsInt());
    }

    @Test
    void rentalsFilterByInclusiveDateRange() throws Exception {
        assertEquals(List.of(numer(2), numer(1)), numbers(rentals("?od=2025-03-11&do=2025-03-12")));
        assertEquals(List.of(numer(4), numer(3), numer(2), numer(1)), numbers(rentals("?od=2025-03-11")));
        assertEquals(List.of(numer(1), numer(0)), numbers(rentals("?do=2025-03-11")));
    }

    @Test
    void rentalsSortWhitelist() throws Exception {
        assertEquals(numer(0), numbers(rentals("?sort=rozpoczecie")).get(0));
        // equal costs (0) fall back to newest id first
        assertEquals(List.of(numer(4), numer(3), numer(2), numer(0), numer(1)), numbers(rentals("?sort=koszt")));
        assertEquals(List.of(numer(1), numer(0), numer(2)), numbers(rentals("?sort=-koszt")).subList(0, 3));
        List<String> byTime = numbers(rentals("?sort=-czas"));
        assertEquals(numer(1), byTime.get(0));
        assertEquals(numer(3), byTime.get(4));
        assertEquals(numer(3), numbers(rentals("?sort=czas")).get(0)); // cancelled ride, 0 s; ties broken by newest id
    }

    @Test
    void rentalsArePaged() throws Exception {
        JsonObject second = rentals("?liczba=2&strona=2");
        assertEquals(5, second.get("razem").getAsInt());
        assertEquals(2, second.get("strona").getAsInt());
        assertEquals(List.of(numer(2), numer(1)), numbers(second));
        assertEquals(List.of(numer(0)), numbers(rentals("?liczba=2&strona=3")));
        assertEquals(400, get(admin, "/api/admin/rentals?liczba=101").statusCode());
    }

    @Test
    void rentalsRejectInvalidFilters() throws Exception {
        HttpResponse<String> res = get(admin, "/api/admin/rentals?status=foo&sort=kod_qr&od=wczoraj");
        assertEquals(400, res.statusCode());
        JsonObject error = json(res).getAsJsonObject("blad");
        assertEquals("WALIDACJA", error.get("kod").getAsString());
        assertTrue(error.getAsJsonObject("pola").has("status"));
        assertTrue(error.getAsJsonObject("pola").has("sort"));
        assertTrue(error.getAsJsonObject("pola").has("od"));
    }

    // ---- CSV --------------------------------------------------------------------------------------------------

    @Test
    void csvExportHasBomSemicolonsCrlfQuotingAndInjectionGuard() throws Exception {
        HttpResponse<String> res = get(admin, "/api/admin/rentals.csv?sort=rozpoczecie");
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("text/csv;charset=utf-8",
                res.headers().firstValue("Content-Type").orElseThrow().replace(" ", "").toLowerCase());
        assertTrue(res.headers().firstValue("Content-Disposition").orElseThrow()
                .matches("attachment; filename=\"wypozyczenia-\\d{4}-\\d{2}-\\d{2}\\.csv\""));

        String body = res.body();
        assertTrue(body.startsWith("﻿"), "UTF-8 BOM");
        String[] lines = body.substring(1).split("\r\n", -1);
        assertEquals(7, lines.length); // header + 5 rows + empty tail after the final CRLF
        assertEquals("", lines[6]);
        assertEquals("Numer;Klient;E-mail;Hulajnoga;Rozpoczęcie;Czas (s);Koszt (PLN);Status", lines[0]);
        assertEquals(numer(0) + ";Anna Nowak;anna@example.com;SC-0001;2025-03-10T10:00:00;600;6,00;zakonczony", lines[1]);
        assertEquals(numer(1) + ";Anna Nowak;anna@example.com;SC-0002;2025-03-11T09:00:00;1800;17,50;nieoplacony", lines[2]);
        // name starts with '=' and contains ';'-free comma + quotes → guarded, then quoted with doubled quotes
        assertEquals(numer(2) + ";\"'=Evil, \"\"Bob\"\"\";bob@example.com;SC-0001;2025-03-12T12:00:00;300;3,00;zakonczony",
                lines[3]);
    }

    @Test
    void csvHonoursTheSameFiltersWithoutPaging() throws Exception {
        String body = get(admin, "/api/admin/rentals.csv?status=zakonczony&liczba=1").body();
        assertEquals(3, body.substring(1).split("\r\n").length); // header + both finished rides, `liczba` ignored
        String none = get(admin, "/api/admin/rentals.csv?q=" + enc("nobody")).body();
        assertEquals("﻿Numer;Klient;E-mail;Hulajnoga;Rozpoczęcie;Czas (s);Koszt (PLN);Status\r\n", none);
    }

    @Test
    void csvRejectsInvalidFiltersWithJsonError() throws Exception {
        HttpResponse<String> res = get(admin, "/api/admin/rentals.csv?od=nie-data");
        assertEquals(400, res.statusCode());
        assertTrue(res.headers().firstValue("Content-Type").orElse("").startsWith("application/json"));
        assertEquals("WALIDACJA", json(res).getAsJsonObject("blad").get("kod").getAsString());
    }
}
