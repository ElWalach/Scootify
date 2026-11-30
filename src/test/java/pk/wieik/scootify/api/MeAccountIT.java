package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** /api/me/* (rides, wallet, transactions, profile, password): register through the Auth API, then act. */
class MeAccountIT {
    private static final String PASSWORD = "correct-horse-battery";
    private static final AtomicInteger SEQ = new AtomicInteger();
    private static TestDatabase db;
    private static TestServer server;
    private static long scooter;
    private static long pakiet60;
    private static long abonament;
    private static long minutowy;
    private static long nieaktywny;

    /** A registered, logged-in user with its own cookie jar. */
    private record Client(HttpClient http, int id, String email) {}

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create(); // before the server, so AppListener sees the temp DB
        long rynek = insert("INSERT INTO strefy (nazwa, typ, wielokat) VALUES ('Rynek', 'parkowanie', "
                + "'[[50.05,19.93],[50.05,19.95],[50.07,19.95],[50.07,19.93]]')");
        insert("INSERT INTO strefy (nazwa, typ, wielokat) VALUES ('AGH', 'parkowanie', "
                + "'[[50.06,19.90],[50.06,19.91],[50.07,19.91],[50.07,19.90]]')");
        insert("INSERT INTO strefy (nazwa, typ, wielokat) VALUES ('Popyt', 'popyt', "
                + "'[[50.00,19.00],[50.00,19.20],[50.20,19.20],[50.20,19.00]]')");
        long model = insert("INSERT INTO modele (producent, nazwa, max_predkosc, zasieg_km) VALUES ('X', 'Y', 25, 30)");
        scooter = insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc) "
                + "VALUES ('SC-0001', " + model + ", " + rynek + ", 80, 50.06, 19.94)");
        pakiet60 = insert("INSERT INTO cennik (nazwa, typ, cena, minuty, waznosc_dni) "
                + "VALUES ('Pakiet 60 min', 'pakiet', 29.99, 60, 30)");
        abonament = insert("INSERT INTO cennik (nazwa, typ, cena, waznosc_dni) VALUES ('Abonament', 'abonament', 99, 30)");
        minutowy = insert("INSERT INTO cennik (nazwa, typ, cena) VALUES ('Minutowy', 'minutowy', 0.59)");
        nieaktywny = insert("INSERT INTO cennik (nazwa, typ, cena, minuty, aktywny) VALUES ('Stary', 'pakiet', 5, 10, 0)");
        server = TestServer.start();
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

    private static void setSaldo(Client c, double saldo) throws Exception {
        insert("UPDATE uzytkownicy SET saldo = ? WHERE id = ?", saldo, c.id());
    }

    private static long count(String sql, Object... params) throws Exception {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getLong(1);
            }
        }
    }

    private static Client register() throws Exception {
        HttpClient http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        String email = "me" + SEQ.incrementAndGet() + "@example.com";
        HttpResponse<String> res = call(http, "POST", "/api/auth/register", Json.toJson(Map.of(
                "imieNazwisko", "Jan Kowalski", "email", email, "telefon", "+48 123 456 789", "haslo", PASSWORD,
                "haslo2", PASSWORD, "akceptacjaRegulaminu", true)));
        assertEquals(201, res.statusCode(), res.body());
        return new Client(http, json(res).get("id").getAsInt(), email);
    }

    private static HttpResponse<String> call(HttpClient http, String method, String path, String body) throws Exception {
        var b = HttpRequest.newBuilder(server.uri(path)).header("X-Requested-With", "XMLHttpRequest");
        if (body != null) b.header("Content-Type", "application/json");
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> get(Client c, String path) throws Exception {
        return call(c.http(), "GET", path, null);
    }

    private static HttpResponse<String> send(Client c, String method, String path, Object body) throws Exception {
        return call(c.http(), method, path, Json.toJson(body));
    }

    private static JsonObject json(HttpResponse<String> res) {
        return Json.parse(res.body(), JsonObject.class);
    }

    private static JsonObject fieldErrors(HttpResponse<String> res, int status) {
        assertEquals(status, res.statusCode(), res.body());
        return json(res).getAsJsonObject("blad").getAsJsonObject("pola");
    }

    private static String code(HttpResponse<String> res) {
        return json(res).getAsJsonObject("blad").get("kod").getAsString();
    }

    private static String sessionId(Client c) {
        return ((CookieManager) c.http().cookieHandler().orElseThrow()).getCookieStore().getCookies().stream()
                .filter(x -> x.getName().equals("JSESSIONID")).map(HttpCookie::getValue).findFirst().orElse(null);
    }

    private static Map<String, Object> amount(Object kwota) {
        Map<String, Object> m = new HashMap<>();
        m.put("kwota", kwota);
        return m;
    }

    // ---- access -----------------------------------------------------------------------------------------------

    @Test
    void anonymousIsRejectedAndUnknownPathsAre404() throws Exception {
        HttpClient anon = HttpClient.newHttpClient();
        for (String path : new String[] {"/api/me", "/api/me/wallet", "/api/me/rides", "/api/me/transactions"}) {
            assertEquals(401, call(anon, "GET", path, null).statusCode(), path);
        }
        Client c = register();
        assertEquals(404, get(c, "/api/me/nothing").statusCode());
        assertEquals(405, send(c, "POST", "/api/me/rides", Map.of()).statusCode());
        assertEquals(405, get(c, "/api/me/password").statusCode());
        assertEquals(405, send(c, "DELETE", "/api/me", Map.of()).statusCode());
    }

    @Test
    void profileReadReturnsTheUserAndTheNotificationFlag() throws Exception {
        Client c = register();
        HttpResponse<String> res = get(c, "/api/me");
        assertEquals(200, res.statusCode(), res.body());
        JsonObject user = json(res);
        assertEquals(c.email(), user.get("email").getAsString());
        assertEquals("Jan Kowalski", user.get("imieNazwisko").getAsString());
        assertEquals("klient", user.get("rola").getAsString());
        assertTrue(user.get("powiadomienia").getAsBoolean(), "database default is on");
        assertFalse(user.has("haslo"));

        assertEquals(200, send(c, "PATCH", "/api/me", Map.of("powiadomienia", false)).statusCode());
        assertFalse(json(get(c, "/api/me")).get("powiadomienia").getAsBoolean(), "flag survives a fresh read");
    }

    // ---- ride history -----------------------------------------------------------------------------------------

    private static String iso(LocalDateTime t) {
        return java.time.format.DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(t.withNano(0));
    }

    private static void ride(Client c, LocalDateTime start, int minutes, double km, double koszt, double oplata,
                             String status, double[] from, double[] to) throws Exception {
        insert("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, zakonczenie, koszt, oplata_dodatkowa, "
                        + "dystans_km, status, start_szer, start_dl, koniec_szer, koniec_dl) VALUES (?,?,?,?,?,?,?,?,?,?,?,?)",
                c.id(), scooter, iso(start), status.equals("aktywny") ? null : iso(start.plusMinutes(minutes)),
                koszt, oplata, km, status, from[0], from[1], to[0], to[1]);
    }

    @Test
    void rideHistoryFiltersByPeriodAndSummarisesIt() throws Exception {
        Client c = register();
        Client other = register();
        LocalDateTime thisMonth = LocalDate.now().withDayOfMonth(1).atTime(12, 0);
        LocalDateTime lastMonth = thisMonth.minusMonths(1).plusDays(5);
        double[] rynek = {50.06, 19.94};
        double[] agh = {50.065, 19.905};
        double[] nowhere = {51.5, 20.5};
        ride(c, thisMonth, 14, 3.1, 11.25, 0, "zakonczony", rynek, agh);
        ride(c, thisMonth.plusHours(2), 30, 8.2, 20.0, 1.5, "nieoplacony", agh, nowhere);
        ride(c, thisMonth.plusHours(5), 5, 9.9, 9.0, 0, "anulowany", rynek, rynek);
        ride(c, thisMonth.plusHours(6), 0, 0, 0, 0, "aktywny", rynek, rynek);
        ride(c, lastMonth, 22, 5.4, 15.97, 0, "zakonczony", agh, rynek);
        ride(c, thisMonth.minusMonths(3), 9, 1.8, 8.3, 0, "zakonczony", rynek, rynek);
        ride(other, thisMonth, 10, 2.0, 5.0, 0, "zakonczony", rynek, rynek);

        // default period = this month; newest first; cancelled and active rides are not history
        JsonObject current = json(get(c, "/api/me/rides"));
        assertEquals(2, current.get("razem").getAsInt());
        JsonArray items = current.getAsJsonArray("elementy");
        assertEquals("nieoplacony", items.get(0).getAsJsonObject().get("status").getAsString());
        JsonObject first = items.get(1).getAsJsonObject();
        assertEquals(840, first.get("czasSek").getAsInt());
        assertEquals(3.1, first.get("dystansKm").getAsDouble());
        assertEquals(11.25, first.get("koszt").getAsDouble());
        assertEquals("Rynek", first.get("skad").getAsString());
        assertEquals("AGH", first.get("dokad").getAsString());
        assertEquals("SC-0001", first.getAsJsonObject("hulajnoga").get("kodQr").getAsString());
        JsonObject unpaid = items.get(0).getAsJsonObject();
        assertEquals("Poza strefą", unpaid.get("dokad").getAsString());
        assertEquals(1.5, unpaid.get("oplataDodatkowa").getAsDouble());
        JsonObject summary = current.getAsJsonObject("podsumowanie");
        assertEquals(2, summary.get("liczba").getAsInt());
        assertEquals(11.3, summary.get("km").getAsDouble(), 1e-9);
        assertEquals(32.75, summary.get("kwota").getAsDouble(), 1e-9); // 11.25 + 20.00 + 1.50

        JsonObject previous = json(get(c, "/api/me/rides?okres=poprzedni_miesiac"));
        assertEquals(1, previous.get("razem").getAsInt());
        assertEquals(15.97, previous.getAsJsonObject("podsumowanie").get("kwota").getAsDouble(), 1e-9);

        JsonObject all = json(get(c, "/api/me/rides?okres=wszystkie"));
        assertEquals(4, all.get("razem").getAsInt());
        assertEquals(4, all.getAsJsonObject("podsumowanie").get("liczba").getAsInt());
        assertEquals(57.02, all.getAsJsonObject("podsumowanie").get("kwota").getAsDouble(), 1e-9);

        // paging slices the list but the summary stays for the whole period
        JsonObject page2 = json(get(c, "/api/me/rides?okres=wszystkie&liczba=3&strona=2"));
        assertEquals(1, page2.getAsJsonArray("elementy").size());
        assertEquals(2, page2.get("strona").getAsInt());
        assertEquals(4, page2.getAsJsonObject("podsumowanie").get("liczba").getAsInt());

        assertEquals(1, json(get(other, "/api/me/rides")).get("razem").getAsInt());
    }

    @Test
    void rideHistoryRejectsBadParameters() throws Exception {
        Client c = register();
        assertTrue(fieldErrors(get(c, "/api/me/rides?okres=zawsze"), 400).has("okres"));
        assertTrue(fieldErrors(get(c, "/api/me/rides?liczba=0"), 400).has("liczba"));
        JsonObject empty = json(get(c, "/api/me/rides"));
        assertEquals(0, empty.get("razem").getAsInt());
        assertEquals(0, empty.getAsJsonObject("podsumowanie").get("kwota").getAsDouble());
    }

    // ---- wallet -----------------------------------------------------------------------------------------------

    @Test
    void newWalletIsEmpty() throws Exception {
        Client c = register();
        JsonObject w = json(get(c, "/api/me/wallet"));
        assertEquals(0, w.get("saldo").getAsDouble());
        assertTrue(w.get("aktywnyPakiet").isJsonNull());
        assertEquals("karta", w.getAsJsonObject("metodaPlatnosci").get("typ").getAsString());
        assertEquals("4242", w.getAsJsonObject("metodaPlatnosci").get("ostatnie4").getAsString());
    }

    @Test
    void topUpAddsToTheBalanceAndRecordsATransaction() throws Exception {
        Client c = register();
        HttpResponse<String> res = send(c, "POST", "/api/me/wallet/topup", amount(50));
        assertEquals(200, res.statusCode(), res.body());
        assertEquals(50.0, json(res).get("saldo").getAsDouble());
        JsonObject tx = json(get(c, "/api/me/transactions")).getAsJsonArray("elementy").get(0).getAsJsonObject();
        assertEquals("doladowanie", tx.get("typ").getAsString());
        assertEquals(50.0, tx.get("kwota").getAsDouble());
    }

    @Test
    void topUpAcceptsCustomAmountsWithTwoDecimals() throws Exception {
        Client c = register();
        assertEquals(5.1, json(send(c, "POST", "/api/me/wallet/topup", amount(5.1))).get("saldo").getAsDouble());
        assertEquals(15.2, json(send(c, "POST", "/api/me/wallet/topup", amount(10.1))).get("saldo").getAsDouble());
        assertEquals(515.2, json(send(c, "POST", "/api/me/wallet/topup", amount(500))).get("saldo").getAsDouble());
        assertEquals(515.2, json(get(c, "/api/me/wallet")).get("saldo").getAsDouble());
        assertEquals(3, count("SELECT COUNT(*) FROM transakcje WHERE uzytkownik_id = ? AND typ = 'doladowanie'", c.id()));
        assertEquals(515.2, json(get(c, "/api/auth/me")).get("saldo").getAsDouble());
    }

    @Test
    void topUpValidatesTheAmount() throws Exception {
        Client c = register();
        for (Object bad : new Object[] {4.99, 500.01, 10.005, -20, 0, null}) {
            assertTrue(fieldErrors(send(c, "POST", "/api/me/wallet/topup", amount(bad)), 400).has("kwota"), "" + bad);
        }
        assertEquals(400, send(c, "POST", "/api/me/wallet/topup", amount("abc")).statusCode());
        assertEquals(400, call(c.http(), "POST", "/api/me/wallet/topup", "{}").statusCode());
        assertEquals(0, count("SELECT COUNT(*) FROM transakcje WHERE uzytkownik_id = ?", c.id()));
        assertEquals(0, json(get(c, "/api/me/wallet")).get("saldo").getAsDouble());
    }

    @Test
    void buyingAPackageWithoutFundsChangesNothing() throws Exception {
        Client c = register();
        setSaldo(c, 29.98);
        HttpResponse<String> res = send(c, "POST", "/api/me/wallet/packages", Map.of("cennikId", pakiet60));
        assertEquals(409, res.statusCode());
        assertEquals("BRAK_SRODKOW", code(res));
        assertEquals(29.98, json(get(c, "/api/me/wallet")).get("saldo").getAsDouble());
        assertEquals(0, count("SELECT COUNT(*) FROM pakiety_uzytkownika WHERE uzytkownik_id = ?", c.id()));
        assertEquals(0, count("SELECT COUNT(*) FROM transakcje WHERE uzytkownik_id = ?", c.id()));
    }

    @Test
    void buyingAPackageDebitsTheBalanceAndActivatesIt() throws Exception {
        Client c = register();
        setSaldo(c, 30);
        HttpResponse<String> res = send(c, "POST", "/api/me/wallet/packages", Map.of("cennikId", pakiet60));
        assertEquals(201, res.statusCode(), res.body());
        assertEquals(0.01, json(res).get("saldo").getAsDouble(), 1e-9);
        JsonObject active = json(res).getAsJsonObject("aktywnyPakiet");
        assertEquals("Pakiet 60 min", active.get("nazwa").getAsString());
        assertEquals(60, active.get("pozostaleMinuty").getAsInt());
        assertFalse(active.get("waznyDo").isJsonNull());

        JsonObject wallet = json(get(c, "/api/me/wallet"));
        assertEquals("Pakiet 60 min", wallet.getAsJsonObject("aktywnyPakiet").get("nazwa").getAsString());
        JsonObject tx = json(get(c, "/api/me/transactions")).getAsJsonArray("elementy").get(0).getAsJsonObject();
        assertEquals("pakiet", tx.get("typ").getAsString());
        assertEquals(-29.99, tx.get("kwota").getAsDouble());
    }

    @Test
    void subscriptionHasUnlimitedMinutes() throws Exception {
        Client c = register();
        setSaldo(c, 100);
        HttpResponse<String> res = send(c, "POST", "/api/me/wallet/packages", Map.of("cennikId", abonament));
        assertEquals(201, res.statusCode(), res.body());
        assertEquals(1.0, json(res).get("saldo").getAsDouble());
        assertTrue(json(res).getAsJsonObject("aktywnyPakiet").get("pozostaleMinuty").isJsonNull());
    }

    @Test
    void packagePurchaseValidatesTheItem() throws Exception {
        Client c = register();
        setSaldo(c, 500);
        assertTrue(fieldErrors(send(c, "POST", "/api/me/wallet/packages", Map.of("cennikId", minutowy)), 400).has("cennikId"));
        assertTrue(fieldErrors(send(c, "POST", "/api/me/wallet/packages", Map.of()), 400).has("cennikId"));
        assertEquals(404, send(c, "POST", "/api/me/wallet/packages", Map.of("cennikId", 99999)).statusCode());
        assertEquals(404, send(c, "POST", "/api/me/wallet/packages", Map.of("cennikId", nieaktywny)).statusCode());
        assertEquals(500.0, json(get(c, "/api/me/wallet")).get("saldo").getAsDouble());
    }

    @Test
    void transactionsArePagedNewestFirst() throws Exception {
        Client c = register();
        for (int amount : new int[] {20, 50, 100}) send(c, "POST", "/api/me/wallet/topup", amount(amount));
        JsonObject page1 = json(get(c, "/api/me/transactions?liczba=2"));
        assertEquals(3, page1.get("razem").getAsInt());
        assertEquals(2, page1.getAsJsonArray("elementy").size());
        assertEquals(100.0, page1.getAsJsonArray("elementy").get(0).getAsJsonObject().get("kwota").getAsDouble());
        JsonObject page2 = json(get(c, "/api/me/transactions?liczba=2&strona=2"));
        assertEquals(1, page2.getAsJsonArray("elementy").size());
        JsonObject last = page2.getAsJsonArray("elementy").get(0).getAsJsonObject();
        assertEquals(20.0, last.get("kwota").getAsDouble());
        assertEquals("doladowanie", last.get("typ").getAsString());
        assertNotNull(last.get("utworzono").getAsString());
        assertTrue(fieldErrors(get(c, "/api/me/transactions?strona=0"), 400).has("strona"));
        // other users' transactions never leak
        assertEquals(0, json(get(register(), "/api/me/transactions")).get("razem").getAsInt());
    }

    // ---- profile ----------------------------------------------------------------------------------------------

    @Test
    void profileUpdateIsPartialAndPersisted() throws Exception {
        Client c = register();
        HttpResponse<String> res = send(c, "PATCH", "/api/me", Map.of("imieNazwisko", "  Anna Nowak ", "powiadomienia", false));
        assertEquals(200, res.statusCode(), res.body());
        JsonObject user = json(res);
        assertEquals("Anna Nowak", user.get("imieNazwisko").getAsString());
        assertEquals(c.email(), user.get("email").getAsString());
        assertEquals("+48 123 456 789", user.get("telefon").getAsString());
        assertFalse(user.get("powiadomienia").getAsBoolean());
        assertEquals("klient", user.get("rola").getAsString());
        assertFalse(user.has("haslo"));

        res = send(c, "PATCH", "/api/me", Map.of("email", "NEW." + c.email(), "telefon", "500600700"));
        assertEquals(200, res.statusCode(), res.body());
        assertEquals("new." + c.email(), json(res).get("email").getAsString()); // lower-cased like registration
        assertFalse(json(res).get("powiadomienia").getAsBoolean()); // untouched fields keep their value
        assertEquals("Anna Nowak", json(get(c, "/api/auth/me")).get("imieNazwisko").getAsString());
    }

    @Test
    void profileUpdateValidatesLikeRegistration() throws Exception {
        Client c = register();
        JsonObject pola = fieldErrors(send(c, "PATCH", "/api/me",
                Map.of("imieNazwisko", "Al", "email", "not-an-email", "telefon", "12")), 400);
        assertTrue(pola.has("imieNazwisko") && pola.has("email") && pola.has("telefon"), pola.toString());
        assertEquals(400, send(c, "PATCH", "/api/me", Map.of()).statusCode());
        assertEquals(c.email(), json(get(c, "/api/auth/me")).get("email").getAsString());
    }

    @Test
    void profileUpdateRejectsAnEmailOfAnotherAccount() throws Exception {
        Client c = register();
        Client other = register();
        HttpResponse<String> res = send(c, "PATCH", "/api/me", Map.of("email", other.email().toUpperCase()));
        assertEquals(409, res.statusCode());
        assertTrue(fieldErrors(res, 409).has("email"));
        // keeping your own address (any case) is fine
        assertEquals(200, send(c, "PATCH", "/api/me", Map.of("email", c.email().toUpperCase())).statusCode());
    }

    // ---- password ---------------------------------------------------------------------------------------------

    @Test
    void passwordChangeVerifiesTheCurrentPassword() throws Exception {
        Client c = register();
        HttpResponse<String> wrong = send(c, "POST", "/api/me/password",
                Map.of("obecne", "not-the-password", "nowe", "brand-new-password", "nowe2", "brand-new-password"));
        assertTrue(fieldErrors(wrong, 400).has("obecne"));

        JsonObject pola = fieldErrors(send(c, "POST", "/api/me/password",
                Map.of("obecne", PASSWORD, "nowe", "short", "nowe2", "different")), 400);
        assertTrue(pola.has("nowe") && pola.has("nowe2"), pola.toString());
        assertTrue(fieldErrors(send(c, "POST", "/api/me/password",
                Map.of("obecne", PASSWORD, "nowe", PASSWORD, "nowe2", PASSWORD)), 400).has("nowe"));
        assertTrue(fieldErrors(send(c, "POST", "/api/me/password",
                Map.of("nowe", "brand-new-password", "nowe2", "brand-new-password")), 400).has("obecne"));
    }

    @Test
    void passwordChangeRotatesTheSessionAndTheNewPasswordLogsIn() throws Exception {
        Client c = register();
        String before = sessionId(c);
        HttpResponse<String> res = send(c, "POST", "/api/me/password",
                Map.of("obecne", PASSWORD, "nowe", "brand-new-password", "nowe2", "brand-new-password"));
        assertEquals(204, res.statusCode(), res.body());
        assertNotNull(sessionId(c));
        assertNotEquals(before, sessionId(c));
        assertEquals(200, get(c, "/api/me/wallet").statusCode()); // still logged in on the new session id

        HttpClient fresh = HttpClient.newBuilder().cookieHandler(new CookieManager()).build();
        assertEquals(401, call(fresh, "POST", "/api/auth/login",
                Json.toJson(Map.of("login", c.email(), "haslo", PASSWORD))).statusCode());
        assertEquals(200, call(fresh, "POST", "/api/auth/login",
                Json.toJson(Map.of("login", c.email(), "haslo", "brand-new-password"))).statusCode());
    }
}
