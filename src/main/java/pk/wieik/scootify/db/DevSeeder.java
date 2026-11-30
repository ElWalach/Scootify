package pk.wieik.scootify.db;

import pk.wieik.scootify.auth.PasswordUtil;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;

/**
 * Deterministic development data: one account per role, 50 Kraków scooters, zones, pricing, ride history,
 * fault reports and service tasks. Runs only when {@code SCOOTIFY_SEED=true} (env) or {@code -Dscootify.seed=true}
 * and only against a database without scooters, so restarting the server never duplicates anything.
 * Never enable it in production: all accounts share the well-known password {@link #PASSWORD}.
 */
public final class DevSeeder {
    public static final String FLAG_PROPERTY = "scootify.seed";
    public static final String FLAG_ENV = "SCOOTIFY_SEED";
    public static final String PASSWORD = "Scootify2026!";

    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final int SCOOTERS = 50;
    private static final int RIDES = 40;

    private record Zone(String name, String type, String color, double lat, double lng, double dLat, double dLng) {}

    private static final String PARKING = "parkowanie";
    private static final Zone[] PARKING_ZONES = {
            new Zone("Rynek Główny", PARKING, "#2E7D4F", 50.0617, 19.9373, 0.0014, 0.0030),
            new Zone("Kazimierz", PARKING, "#2E7D4F", 50.0510, 19.9450, 0.0014, 0.0030),
            new Zone("Czyżyny – kampus PK", PARKING, "#2E7D4F", 50.0710, 20.0070, 0.0016, 0.0034),
            new Zone("Nowa Huta", PARKING, "#2E7D4F", 50.0720, 20.0370, 0.0016, 0.0034),
    };
    private static final Zone STATION = new Zone("Dworzec Główny", "popyt", "#B4572B", 50.0680, 19.9470, 0.0014, 0.0030);
    private static final String AREA_NAME = "Obszar działania – Kraków";
    /** Operating area, roughly lat 50.03–50.09, lng 19.88–20.06. */
    private static final double[][] AREA = {
            {50.090, 19.930}, {50.090, 20.010}, {50.085, 20.060}, {50.040, 20.060},
            {50.030, 19.980}, {50.035, 19.900}, {50.060, 19.880},
    };

    private final Connection c;
    private final LocalDateTime now;
    private final Random rnd = new Random(13);
    private final Set<String> usedSerials = new HashSet<>();
    private final Set<Long> created = new HashSet<>();

    private DevSeeder(Connection c, LocalDateTime now) {
        this.c = c;
        this.now = now;
    }

    /** True when the property (preferred) or the env variable is {@code "true"}; either may be {@code null}. */
    public static boolean isEnabled(String property, String env) {
        String value = property != null && !property.isBlank() ? property : env;
        return value != null && value.trim().equalsIgnoreCase("true");
    }

    /** Seeds the configured database if the flag is set; returns whether anything was inserted. */
    public static boolean runIfEnabled() throws SQLException {
        if (!isEnabled(System.getProperty(FLAG_PROPERTY), System.getenv(FLAG_ENV))) return false;
        try (Connection connection = Database.getConnection()) {
            return seed(connection, LocalDateTime.now());
        }
    }

    /** Seeds in one transaction unless scooters already exist; {@code now} anchors the ride history. */
    public static boolean seed(Connection connection, LocalDateTime now) throws SQLException {
        try (Statement st = connection.createStatement(); ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM hulajnogi")) {
            rs.next();
            if (rs.getInt(1) > 0) return false;
        }
        boolean autoCommit = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            new DevSeeder(connection, now.truncatedTo(ChronoUnit.SECONDS)).run();
            connection.commit();
            return true;
        } catch (SQLException | RuntimeException e) {
            connection.rollback();
            throw e;
        } finally {
            connection.setAutoCommit(autoCommit);
        }
    }

    private void run() throws SQLException {
        user("admin", "admin@scootify.pl", "Anna Nowak", "+48 600 100 001", 2, 0, false);
        Long serwis = user("serwis", "serwis@scootify.pl", "Piotr Wiśniewski", "+48 600 100 002", 1, 0, false);
        Long jan = user("JanKowalski", "jan.kowalski@example.com", "Jan Kowalski", "+48 600 100 003", 0, 50.00, false);
        Long anna = user("AnnaNowak", "anna.nowakowska@example.com", "Anna Nowakowska", "+48 600 100 004", 0, 12.50, false);
        user("zablokowany", "zablokowany@example.com", "Marek Zieliński", "+48 600 100 005", 0, 0, true);

        long[] models = {
                model("Xiaomi", "Mi Pro 2", 25, 45),
                model("Segway", "Ninebot Max G30", 25, 65),
                model("Okai", "ES400", 25, 60)};

        long[] parking = new long[PARKING_ZONES.length];
        for (int i = 0; i < parking.length; i++) parking[i] = zone(PARKING_ZONES[i]);
        long station = zone(STATION);
        long area = zone(AREA_NAME, "obszar", AREA, "#4B0F1F");

        pricing();
        long[] scooters = scooters(models, parking, area);
        rides(new Long[] {jan, anna}, new double[] {50.00, 12.50}, scooters);
        reportsAndTasks(serwis, jan, anna, station, parking[0]);
    }

    // ---- accounts, models, zones ------------------------------------------------------------------------------

    /**
     * Creates the account and returns its id. A pre-existing account (e.g. from the ADMIN_LOGIN bootstrap) is never
     * touched: it is reused (id returned) only if it has the same login and role, otherwise the account is skipped
     * (null) – also when the e-mail is taken by someone else – and dependent rows are left out.
     */
    private Long user(String login, String email, String name, String phone, int role, double saldo, boolean blocked)
            throws SQLException {
        List<Long> byLogin = ids("SELECT id FROM uzytkownicy WHERE login = ? AND uprawnienia = ?", login, role);
        if (!byLogin.isEmpty()) return byLogin.get(0);
        if (idOf("SELECT id FROM uzytkownicy WHERE login = ? OR email = ? COLLATE NOCASE", login, email) != null) {
            return null;
        }
        long id = insert("INSERT INTO uzytkownicy (login, haslo, uprawnienia, saldo, zablokowany, imie_nazwisko, email, "
                        + "telefon, utworzono) VALUES (?,?,?,?,?,?,?,?,?)",
                login, PasswordUtil.hashPassword(PASSWORD), role, saldo, blocked ? 1 : 0, name, email, phone,
                iso(now.minusDays(90)));
        created.add(id);
        return id;
    }

    private long model(String producer, String name, int speed, int range) throws SQLException {
        update("INSERT OR IGNORE INTO modele (producent, nazwa, max_predkosc, zasieg_km) VALUES (?,?,?,?)",
                producer, name, speed, range);
        return idOf("SELECT id FROM modele WHERE producent = ? AND nazwa = ?", producer, name);
    }

    /** Upsert by name: stage-1 data may already contain zones without polygons. */
    private long zone(String name, String type, double[][] polygon, String color) throws SQLException {
        update("INSERT INTO strefy (nazwa, typ, wielokat, kolor) VALUES (?,?,?,?) ON CONFLICT(nazwa) DO UPDATE SET "
                + "typ = excluded.typ, wielokat = excluded.wielokat, kolor = excluded.kolor",
                name, type, json(polygon), color);
        return idOf("SELECT id FROM strefy WHERE nazwa = ?", name);
    }

    private long zone(Zone z) throws SQLException {
        return zone(z.name(), z.type(), hexagon(z), z.color());
    }

    private static double[][] hexagon(Zone z) {
        double la = z.lat(), lo = z.lng(), dy = z.dLat(), dx = z.dLng();
        return new double[][] {{la + dy, lo}, {la + dy / 2, lo + dx}, {la - dy / 2, lo + dx},
                {la - dy, lo}, {la - dy / 2, lo - dx}, {la + dy / 2, lo - dx}};
    }

    private static String json(double[][] polygon) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < polygon.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.ROOT, "[%.4f,%.4f]", polygon[i][0], polygon[i][1]));
        }
        return sb.append(']').toString();
    }

    // ---- pricing ----------------------------------------------------------------------------------------------

    private void pricing() throws SQLException {
        update("INSERT INTO cennik (nazwa, typ, cena, oplata_odblokowanie, opis, cechy, wyrozniony, kolejnosc) "
                        + "VALUES (?,?,?,?,?,?,?,?)", "Na minutę", "minutowy", 0.59, 2.99,
                "Płacisz tylko za przejazd.",
                "[\"Płacisz tylko za przejazd\",\"Bez zobowiązań\",\"Płatność z portfela\"]", 0, 1);
        update("INSERT INTO cennik (nazwa, typ, cena, oplata_odblokowanie, minuty, waznosc_dni, opis, cechy, "
                        + "wyrozniony, kolejnosc) VALUES (?,?,?,?,?,?,?,?,?,?)", "Pakiet 60 min", "pakiet", 29.99, 0,
                60, 30, "Pakiet minut ważny 30 dni.",
                "[\"60 minut jazdy\",\"Darmowe odblokowania\",\"Oszczędzasz do 20%\"]", 1, 2);
        update("INSERT INTO cennik (nazwa, typ, cena, oplata_odblokowanie, minuty, waznosc_dni, opis, cechy, "
                        + "wyrozniony, kolejnosc) VALUES (?,?,?,?,?,?,?,?,?,?)", "Abonament", "abonament", 99.00, 0,
                30, 30, "Odnawia się automatycznie co miesiąc. Rabat 10% na minuty ponad limit dzienny.",
                "[\"30 min dziennie w cenie\",\"Priorytetowa rezerwacja\",\"Rabat 10% na resztę\"]", 0, 3);
    }

    // ---- scooters ---------------------------------------------------------------------------------------------

    /** 70% dostepna, 10% w_uzyciu, 10% do_naladowania, 6% w_serwisie, 4% dostepna but outside every parking zone. */
    private long[] scooters(long[] models, long[] parking, long area) throws SQLException {
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < SCOOTERS; i++) order.add(i);
        Collections.shuffle(order, rnd);
        String[] status = new String[SCOOTERS];
        boolean[] outside = new boolean[SCOOTERS];
        for (int k = 0; k < SCOOTERS; k++) {
            int i = order.get(k);
            status[i] = k < 5 ? "w_uzyciu" : k < 10 ? "do_naladowania" : k < 13 ? "w_serwisie" : "dostepna";
            outside[i] = k >= 13 && k < 15;
        }
        long[] ids = new long[SCOOTERS];
        for (int i = 0; i < SCOOTERS; i++) {
            double lat, lng;
            long zoneId;
            if (outside[i]) {
                double[] p = pointOutsideParking();
                lat = p[0];
                lng = p[1];
                zoneId = area;
            } else {
                int zi = rnd.nextInt(PARKING_ZONES.length);
                double[] p = pointIn(PARKING_ZONES[zi]);
                lat = p[0];
                lng = p[1];
                zoneId = parking[zi];
            }
            int battery = switch (status[i]) {
                case "do_naladowania" -> 5 + rnd.nextInt(15);
                case "dostepna" -> 25 + rnd.nextInt(76);
                default -> 20 + rnd.nextInt(71);
            };
            ids[i] = insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc, "
                            + "numer_seryjny, data_zakupu, online, aktualizacja) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    String.format("SC-%04d", i + 1), models[rnd.nextInt(models.length)], zoneId, battery, status[i],
                    round(lat, 5), round(lng, 5), serial(), LocalDate.of(2025, 3, 1).plusDays(rnd.nextInt(240)).toString(),
                    1, iso(now.minusMinutes(rnd.nextInt(30))));
        }
        return ids;
    }

    private double[] pointIn(Zone z) {
        return new double[] {z.lat() + (rnd.nextDouble() * 2 - 1) * z.dLat() * 0.45,
                z.lng() + (rnd.nextDouble() * 2 - 1) * z.dLng() * 0.9};
    }

    /** Random point in the operating area's inner box (inside the polygon) that is clear of every zone's box. */
    private double[] pointOutsideParking() {
        while (true) {
            double lat = 50.040 + rnd.nextDouble() * 0.038, lng = 19.925 + rnd.nextDouble() * 0.115;
            boolean clear = true;
            for (Zone z : PARKING_ZONES) clear &= !near(z, lat, lng);
            if (clear && !near(STATION, lat, lng)) return new double[] {lat, lng};
        }
    }

    private static boolean near(Zone z, double lat, double lng) {
        return Math.abs(lat - z.lat()) < z.dLat() * 3 && Math.abs(lng - z.lng()) < z.dLng() * 3;
    }

    private String serial() {
        String s;
        do {
            s = String.format("SN-%08X", rnd.nextInt());
        } while (!usedSerials.add(s));
        return s;
    }

    // ---- rides and wallet -------------------------------------------------------------------------------------

    /** 40 finished rides in the last 60 days + top-ups; an opening top-up makes sum(transakcje) equal the saldo. */
    private void rides(Long[] all, double[] allSaldo, long[] scooters) throws SQLException {
        int[][] allExtra = {{20, 50}, {20}};
        List<Integer> present = new ArrayList<>();
        for (int i = 0; i < all.length; i++) if (all[i] != null) present.add(i);
        if (present.isEmpty()) return;
        long[] users = new long[present.size()];
        double[] saldo = new double[users.length];
        int[][] extraTopups = new int[users.length][];
        for (int i = 0; i < users.length; i++) {
            users[i] = all[present.get(i)];
            saldo[i] = allSaldo[present.get(i)];
            extraTopups[i] = allExtra[present.get(i)];
        }
        double[] spent = new double[users.length];
        double[] topups = new double[users.length];
        for (int r = 0; r < RIDES; r++) {
            int u = Math.min(r % 5 < 3 ? 0 : 1, users.length - 1); // Jan rides a bit more than Anna
            int minutes = 5 + rnd.nextInt(36);
            LocalDateTime start = now.minusDays(1 + rnd.nextInt(60)).withHour(7 + rnd.nextInt(14)).withMinute(rnd.nextInt(60))
                    .withSecond(0);
            LocalDateTime end = start.plusMinutes(minutes);
            double cost = BigDecimal.valueOf(0.59).multiply(BigDecimal.valueOf(minutes)).add(BigDecimal.valueOf(2.99))
                    .setScale(2, RoundingMode.HALF_UP).doubleValue();
            double[] from = pointIn(PARKING_ZONES[rnd.nextInt(PARKING_ZONES.length)]);
            double[] to = pointIn(PARKING_ZONES[rnd.nextInt(PARKING_ZONES.length)]);
            long ride = insert("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, zakonczenie, koszt, status, "
                            + "start_szer, start_dl, koniec_szer, koniec_dl, dystans_km) VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                    users[u], scooters[rnd.nextInt(scooters.length)], iso(start), iso(end), cost, "zakonczony",
                    round(from[0], 5), round(from[1], 5), round(to[0], 5), round(to[1], 5), round(minutes * 0.19, 1));
            transaction(users[u], "przejazd", -cost, ride, "Przejazd " + minutes + " min", end);
            spent[u] += cost;
        }
        for (int u = 0; u < users.length; u++) {
            if (!created.contains(users[u])) continue; // an existing client keeps their own wallet history
            for (int amount : extraTopups[u]) {
                transaction(users[u], "doladowanie", amount, null, "Doładowanie portfela",
                        now.minusDays(1 + rnd.nextInt(55)));
                topups[u] += amount;
            }
            double opening = BigDecimal.valueOf(saldo[u] + spent[u] - topups[u]).setScale(2, RoundingMode.HALF_UP)
                    .doubleValue();
            transaction(users[u], "doladowanie", opening, null, "Doładowanie portfela", now.minusDays(61));
        }
    }

    private void transaction(long user, String type, double amount, Long ride, String description, LocalDateTime at)
            throws SQLException {
        update("INSERT INTO transakcje (uzytkownik_id, typ, kwota, przejazd_id, opis, utworzono) VALUES (?,?,?,?,?,?)",
                user, type, amount, ride, description, iso(at));
    }

    // ---- fault reports and service tasks ----------------------------------------------------------------------

    private void reportsAndTasks(Long serwis, Long jan, Long anna, long station,
                                 long rynek) throws SQLException {
        List<Long> serviced = scootersWith("w_serwisie");
        List<Long> lowBattery = scootersWith("do_naladowania");
        List<Long> available = scootersWith("dostepna");
        List<Long> outside = scootersOutsideParking();

        long r1 = report(serviced.get(0), jan, "hamulec", "Hamulec nie reaguje, przy hamowaniu piszczy.", true, "wysoki",
                "w_naprawie", serwis, 3);
        report(lowBattery.get(0), anna, "bateria", "Bateria rozładowuje się w kilka minut.", false, "sredni", "nowe",
                null, 1);
        report(available.get(0), jan, "oswietlenie", "Przednie światło nie działa.", false, "niski",
                "przypisane", serwis, 4);
        report(available.get(1), anna, "opona", "Spuszczone powietrze w tylnym kole.", false, "sredni", "rozwiazane",
                serwis, 9);
        report(available.get(2), jan, "kod_qr", "Kod QR jest porysowany i nie skanuje się.", false, "niski", "nowe",
                null, 0);

        task("bateria", lowBattery.get(0), null, null, null, "wysoki", "otwarte", "Wymiana baterii przed szczytem.", 1);
        task("bateria", lowBattery.get(1), null, serwis, null, "sredni", "w_toku", "Bateria na 8%, w drodze.", 2);
        task("naprawa", serviced.get(0), r1, serwis, null, "wysoki", "w_toku", "Wymiana klocków hamulcowych.", 3);
        task("poza_strefa", outside.get(0), null, null, rynek, "pilne", "otwarte",
                "Hulajnoga stoi poza strefą parkowania.", 0);
        long relocation = task("relokacja", available.get(3), null, serwis, station, "sredni", "otwarte",
                "Przewieź pod Dworzec Główny – wysoki popyt.", 1);
        update("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (?,?,?)",
                relocation, available.get(3), "do_pobrania");
        long done = task("przeglad", available.get(4), null, serwis, null, "niski", "wykonane",
                "Przegląd okresowy – bez uwag.", 7);
        update("UPDATE zadania_serwisowe SET wykonano = ? WHERE id = ?", iso(now.minusDays(6)), done);
        update("INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, notatka, zmieniono) "
                + "VALUES ('zadanie', ?, 'w_toku', 'wykonane', ?, 'Przegląd zakończony', ?)", done, serwis, iso(now.minusDays(6)));
    }

    private long report(long scooter, Long reporter, String category, String description, boolean unusable,
                        String priority, String status, Long assignee, int daysAgo) throws SQLException {
        LocalDateTime created = now.minusDays(daysAgo).minusHours(2);
        long id = insert("INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, opis, niezdatna, priorytet, "
                        + "status, przypisany_id, utworzono, zaktualizowano) VALUES (?,?,?,?,?,?,?,?,?,?)",
                scooter, reporter, category, description, unusable ? 1 : 0, priority, status, assignee, iso(created),
                iso(created.plusHours(1)));
        history("zgloszenie", id, null, "nowe", reporter, created);
        if (!status.equals("nowe")) history("zgloszenie", id, "nowe", status, assignee, created.plusHours(1));
        return id;
    }

    private long task(String type, long scooter, Long report, Long assignee, Long targetZone, String priority,
                      String status, String note, int daysAgo) throws SQLException {
        LocalDateTime created = now.minusDays(daysAgo);
        long id = insert("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, przypisany_id, "
                        + "strefa_docelowa_id, priorytet, status, notatka, utworzono) VALUES (?,?,?,?,?,?,?,?,?)",
                type, scooter, report, assignee, targetZone, priority, status, note, iso(created));
        history("zadanie", id, null, "otwarte", null, created);
        return id;
    }

    private void history(String entity, long id, String from, String to, Long by, LocalDateTime at) throws SQLException {
        update("INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, zmieniono) "
                + "VALUES (?,?,?,?,?,?)", entity, id, from, to, by, iso(at));
    }

    private List<Long> scootersWith(String status) throws SQLException {
        return ids("SELECT id FROM hulajnogi WHERE status = ? "
                + "AND strefa_id NOT IN (SELECT id FROM strefy WHERE typ = 'obszar') ORDER BY id", status);
    }

    private List<Long> scootersOutsideParking() throws SQLException {
        return ids("SELECT h.id FROM hulajnogi h JOIN strefy s ON s.id = h.strefa_id "
                + "WHERE s.typ = 'obszar' ORDER BY h.id");
    }

    // ---- JDBC helpers -----------------------------------------------------------------------------------------

    private List<Long> ids(String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, args);
            try (ResultSet rs = ps.executeQuery()) {
                List<Long> out = new ArrayList<>();
                while (rs.next()) out.add(rs.getLong(1));
                return out;
            }
        }
    }

    private Long idOf(String sql, Object... args) throws SQLException {
        List<Long> found = ids(sql, args);
        return found.isEmpty() ? null : found.get(0);
    }

    private long insert(String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, args);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private void update(String sql, Object... args) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, args);
            ps.executeUpdate();
        }
    }

    private static void bind(PreparedStatement ps, Object[] args) throws SQLException {
        for (int i = 0; i < args.length; i++) ps.setObject(i + 1, args[i]);
    }

    private static String iso(LocalDateTime t) {
        return t.format(ISO);
    }

    private static double round(double v, int places) {
        return BigDecimal.valueOf(v).setScale(places, RoundingMode.HALF_UP).doubleValue();
    }
}
