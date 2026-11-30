package pk.wieik.scootify.db;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class DevSeederTest {
    private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 30, 12, 0, 0);
    private static TestDatabase db;

    @BeforeAll
    static void seed() throws Exception {
        db = TestDatabase.create();
        try (Connection c = Database.getConnection()) {
            assertTrue(DevSeeder.seed(c, NOW));
        }
    }

    @AfterAll
    static void tearDown() throws Exception {
        db.close();
    }

    private static long count(String sql) throws SQLException {
        try (Connection c = Database.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void flagParsing() {
        assertTrue(DevSeeder.isEnabled("true", null));
        assertTrue(DevSeeder.isEnabled(null, "TRUE"));
        assertTrue(DevSeeder.isEnabled("true", "false"));
        assertFalse(DevSeeder.isEnabled("false", "true"));
        assertFalse(DevSeeder.isEnabled(null, null));
        assertFalse(DevSeeder.isEnabled("", "1"));
    }

    @Test
    void producesExpectedCounts() throws Exception {
        assertEquals(5, count("SELECT COUNT(*) FROM uzytkownicy"));
        assertEquals(3, count("SELECT COUNT(*) FROM modele"));
        assertEquals(6, count("SELECT COUNT(*) FROM strefy"));
        assertEquals(1, count("SELECT COUNT(*) FROM strefy WHERE typ = 'obszar'"));
        assertEquals(1, count("SELECT COUNT(*) FROM strefy WHERE typ = 'popyt'"));
        assertEquals(4, count("SELECT COUNT(*) FROM strefy WHERE typ = 'parkowanie'"));
        assertEquals(3, count("SELECT COUNT(*) FROM cennik"));
        assertEquals(1, count("SELECT COUNT(*) FROM cennik WHERE wyrozniony = 1 AND nazwa = 'Pakiet 60 min'"));
        assertEquals(50, count("SELECT COUNT(*) FROM hulajnogi"));
        assertEquals(50, count("SELECT COUNT(DISTINCT numer_seryjny) FROM hulajnogi WHERE numer_seryjny GLOB 'SN-[0-9A-F]*'"));
        assertEquals(37, count("SELECT COUNT(*) FROM hulajnogi WHERE status = 'dostepna'"));
        assertEquals(5, count("SELECT COUNT(*) FROM hulajnogi WHERE status = 'w_uzyciu'"));
        assertEquals(5, count("SELECT COUNT(*) FROM hulajnogi WHERE status = 'do_naladowania' AND bateria < 20"));
        assertEquals(3, count("SELECT COUNT(*) FROM hulajnogi WHERE status = 'w_serwisie'"));
        assertEquals(40, count("SELECT COUNT(*) FROM przejazdy WHERE status = 'zakonczony'"));
        assertEquals(4, count("SELECT COUNT(DISTINCT status) FROM zgloszenia"));
        assertEquals(5, count("SELECT COUNT(*) FROM zgloszenia"));
        assertEquals(6, count("SELECT COUNT(*) FROM zadania_serwisowe"));
    }

    @Test
    void allAccountsUseTheDocumentedPassword() throws Exception {
        String[] logins = {"admin", "serwis", "JanKowalski", "AnnaNowak", "zablokowany"};
        try (Connection c = Database.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT login, haslo, email, imie_nazwisko, telefon, utworzono FROM uzytkownicy")) {
            int seen = 0;
            while (rs.next()) {
                assertTrue(PasswordUtil.verifyPassword(DevSeeder.PASSWORD, rs.getString("haslo")), rs.getString("login"));
                assertNotNull(rs.getString("email"));
                assertNotNull(rs.getString("imie_nazwisko"));
                assertNotNull(rs.getString("telefon"));
                assertEquals("2026-09-01T12:00:00", rs.getString("utworzono"));
                seen++;
            }
            assertEquals(logins.length, seen);
        }
        UserRepository users = new UserRepository();
        assertEquals(2, users.authenticate("admin", DevSeeder.PASSWORD).orElseThrow().uprawnienia());
        assertEquals(1, users.authenticate("serwis", DevSeeder.PASSWORD).orElseThrow().uprawnienia());
        assertEquals(0, users.authenticate("JanKowalski", DevSeeder.PASSWORD).orElseThrow().uprawnienia());
        assertEquals(0, users.authenticate("AnnaNowak", DevSeeder.PASSWORD).orElseThrow().uprawnienia());
        assertTrue(users.authenticate("zablokowany", DevSeeder.PASSWORD).isEmpty(), "blocked account must not log in");
        assertEquals(1, count("SELECT zablokowany FROM uzytkownicy WHERE login = 'zablokowany'"));
    }

    @Test
    void walletTransactionsMatchBalancesAndRides() throws Exception {
        for (Map.Entry<String, Double> e : Map.of("JanKowalski", 50.0, "AnnaNowak", 12.5).entrySet()) {
            try (Connection c = Database.getConnection(); Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT u.saldo, COALESCE(SUM(t.kwota), 0) FROM uzytkownicy u "
                         + "JOIN transakcje t ON t.uzytkownik_id = u.id WHERE u.login = '" + e.getKey() + "'")) {
                rs.next();
                assertEquals(e.getValue(), rs.getDouble(1), 0.0001);
                assertEquals(e.getValue(), rs.getDouble(2), 0.005, e.getKey());
            }
        }
        assertEquals(40, count("SELECT COUNT(*) FROM transakcje t JOIN przejazdy p ON p.id = t.przejazd_id "
                + "WHERE t.typ = 'przejazd' AND t.kwota = -p.koszt"));
        assertEquals(40, count("SELECT COUNT(*) FROM przejazdy WHERE rozpoczecie >= '2026-10-01T00:00:00' "
                + "AND zakonczenie <= '2026-11-30T12:00:00'"));
    }

    @Test
    void scootersLieInsideTheirZones() throws Exception {
        double[][] area = polygon("Obszar działania – Kraków");
        int outside = 0;
        try (Connection c = Database.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT h.szerokosc, h.dlugosc, s.nazwa, s.typ FROM hulajnogi h "
                     + "JOIN strefy s ON s.id = h.strefa_id")) {
            while (rs.next()) {
                double lat = rs.getDouble(1), lng = rs.getDouble(2);
                assertTrue(inside(area, lat, lng), "inside operating area: " + lat + "," + lng);
                if (rs.getString(4).equals("obszar")) {
                    outside++;
                    for (String zone : List.of("Rynek Główny", "Kazimierz", "Czyżyny – kampus PK", "Nowa Huta")) {
                        assertFalse(inside(polygon(zone), lat, lng), "outside " + zone);
                    }
                } else {
                    assertTrue(inside(polygon(rs.getString(3)), lat, lng), rs.getString(3));
                }
            }
        }
        assertEquals(2, outside);
    }

    private static double[][] polygon(String zone) throws SQLException {
        try (Connection c = Database.getConnection();
             var ps = c.prepareStatement("SELECT wielokat FROM strefy WHERE nazwa = ?")) {
            ps.setString(1, zone);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                var array = com.google.gson.JsonParser.parseString(rs.getString(1)).getAsJsonArray();
                List<double[]> points = new ArrayList<>();
                array.forEach(p -> points.add(new double[] {p.getAsJsonArray().get(0).getAsDouble(),
                        p.getAsJsonArray().get(1).getAsDouble()}));
                return points.toArray(new double[0][]);
            }
        }
    }

    /** Ray casting on (lat, lng). */
    private static boolean inside(double[][] poly, double lat, double lng) {
        boolean in = false;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            if ((poly[i][1] > lng) != (poly[j][1] > lng)
                    && lat < (poly[j][0] - poly[i][0]) * (lng - poly[i][1]) / (poly[j][1] - poly[i][1]) + poly[i][0]) {
                in = !in;
            }
        }
        return in;
    }

    @Test
    void seedingTwiceDoesNotDuplicate() throws Exception {
        try (Connection c = Database.getConnection()) {
            assertFalse(DevSeeder.seed(c, NOW));
        }
        assertEquals(50, count("SELECT COUNT(*) FROM hulajnogi"));
        assertEquals(5, count("SELECT COUNT(*) FROM uzytkownicy"));
        assertEquals(40, count("SELECT COUNT(*) FROM przejazdy"));
    }
}
