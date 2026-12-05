package pk.wieik.scootify.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The automatic task rules of {@link TaskGenerator}, against a temp database. */
class TaskGeneratorTest {
    private static final double[] IN_PARKING = {52.23, 21.01};
    private static final double[] IN_AREA_ONLY = {52.245, 21.03};
    private static final double[] OUTSIDE = {52.40, 21.20};
    private static final String PARKING_POLYGON = "[[52.225,21.005],[52.225,21.015],[52.235,21.015],[52.235,21.005]]";
    private static final String AREA_POLYGON = "[[52.20,20.95],[52.20,21.10],[52.26,21.10],[52.26,20.95]]";

    private static TestDatabase db;
    private static int kasiaId;
    private final TaskGenerator generator = new TaskGenerator();

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        new UserRepository().createUser("kasia", "correct-horse-battery", 1);
        kasiaId = Integer.parseInt(text("SELECT id FROM uzytkownicy WHERE login = 'kasia'"));
        update("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'Xiaomi', 'Mi 4', 25, 30)");
        update("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (1, 'Centrum', 'parkowanie', ?)", PARKING_POLYGON);
        update("INSERT INTO strefy (id, nazwa, typ, wielokat) VALUES (2, 'Obszar', 'obszar', ?)", AREA_POLYGON);
    }

    @AfterAll
    static void stop() throws Exception {
        db.close();
    }

    @BeforeEach
    void clean() throws Exception {
        for (String table : List.of("historia_statusow", "relokacje_pojazdy", "zadania_serwisowe", "zgloszenia",
                "hulajnogi")) {
            update("DELETE FROM " + table);
        }
    }

    // ---- battery ----------------------------------------------------------------------------------------------

    @Test
    void lowBatteryGetsOneTaskWithPriorityByLevelAndAHistoryRow() throws Exception {
        int medium = scooter(15, "dostepna", IN_PARKING);
        int critical = scooter(8, "dostepna", IN_PARKING);
        int healthy = scooter(20, "dostepna", IN_PARKING);

        generator.generate();

        assertEquals("sredni", text("SELECT priorytet FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria'", medium));
        assertEquals("wysoki", text("SELECT priorytet FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria'", critical));
        assertEquals(0, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria'", healthy));
        assertEquals("Niski poziom baterii (15%)",
                text("SELECT notatka FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria'", medium));
        int taskId = Integer.parseInt(text("SELECT id FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria'", medium));
        assertEquals(1, count("SELECT COUNT(*) FROM historia_statusow WHERE encja = 'zadanie' AND encja_id = ? "
                + "AND z_statusu IS NULL AND na_status = 'otwarte'", taskId));
    }

    @Test
    void generatingAgainChangesNothing() throws Exception {
        int low = scooter(12, "dostepna", IN_PARKING);
        scooter(50, "dostepna", OUTSIDE);
        insertReport(scooter(80, "dostepna", IN_PARKING), "nowe", "wysoki", null);

        generator.generate();
        long tasksAfterFirst = count("SELECT COUNT(*) FROM zadania_serwisowe");
        long historyAfterFirst = count("SELECT COUNT(*) FROM historia_statusow");
        generator.generate();
        generator.generate();

        assertEquals(tasksAfterFirst, count("SELECT COUNT(*) FROM zadania_serwisowe"));
        assertEquals(historyAfterFirst, count("SELECT COUNT(*) FROM historia_statusow"));
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria'", low));
    }

    @Test
    void aFinishedTaskDoesNotBlockANewOneButAnOpenOneDoes() throws Exception {
        int scooter = scooter(15, "dostepna", IN_PARKING);
        generator.generate();
        update("UPDATE zadania_serwisowe SET status = 'wykonane', wykonano = '2026-05-01T10:00:00' WHERE hulajnoga_id = ?", scooter);

        generator.generate();
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria' "
                + "AND status = 'otwarte'", scooter));
        assertEquals(2, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'bateria'", scooter));
    }

    @Test
    void rideEndNoteIsKeptAndNoSecondTaskIsOpened() throws Exception {
        int scooter = scooter(14, "dostepna", IN_PARKING);
        try (Connection c = Database.getConnection()) {
            assertTrue(generator.openBatteryTaskIfLow(c, scooter, 14, "Niski poziom baterii (14%) po przejeździe #7",
                    "2026-05-01T10:00:00"));
            assertFalse(generator.openBatteryTaskIfLow(c, scooter, 14, "inna notatka", "2026-05-01T10:01:00"));
            assertFalse(generator.openBatteryTaskIfLow(c, scooter(40, "dostepna", IN_PARKING), 40, "x", "2026-05-01T10:01:00"));
        }
        assertEquals("Niski poziom baterii (14%) po przejeździe #7",
                text("SELECT notatka FROM zadania_serwisowe WHERE hulajnoga_id = ?", scooter));
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ?", scooter));
    }

    // ---- reports ----------------------------------------------------------------------------------------------

    @Test
    void unresolvedReportGetsARepairTaskWithItsPriorityAndAssignee() throws Exception {
        int scooter = scooter(90, "w_serwisie", IN_PARKING);
        int report = insertReport(scooter, "przypisane", "pilne", kasiaId);

        generator.generate();

        int task = Integer.parseInt(text("SELECT id FROM zadania_serwisowe WHERE zgloszenie_id = ? AND typ = 'naprawa'", report));
        assertEquals("pilne", text("SELECT priorytet FROM zadania_serwisowe WHERE id = ?", task));
        assertEquals(String.valueOf(kasiaId), text("SELECT przypisany_id FROM zadania_serwisowe WHERE id = ?", task));
        assertEquals(String.valueOf(scooter), text("SELECT hulajnoga_id FROM zadania_serwisowe WHERE id = ?", task));
        assertEquals("otwarte", text("SELECT status FROM zadania_serwisowe WHERE id = ?", task));
    }

    @Test
    void resolvedReportsAndReportsWithAnyRepairTaskGetNothingNew() throws Exception {
        int scooter = scooter(90, "w_serwisie", IN_PARKING);
        int resolved = insertReport(scooter, "rozwiazane", "wysoki", null);
        int closedRepair = insertReport(scooter, "przypisane", "wysoki", null);
        update("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, priorytet, status, utworzono, wykonano) "
                + "VALUES ('naprawa', ?, ?, 'wysoki', 'wykonane', '2026-05-01T09:00:00', '2026-05-01T10:00:00')",
                scooter, closedRepair);

        generator.generate();

        assertEquals(0, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE zgloszenie_id = ? AND typ = 'naprawa' "
                + "AND status <> 'wykonane'", resolved));
        assertEquals(0, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE zgloszenie_id = ?", resolved));
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE zgloszenie_id = ?", closedRepair),
                "a reopened or already repaired report keeps its one repair task");
    }

    // ---- zones ------------------------------------------------------------------------------------------------

    @Test
    void availableScooterOutsideEveryAreaGetsAnOutOfZoneTask() throws Exception {
        int outside = scooter(80, "dostepna", OUTSIDE);
        int charging = scooter(80, "do_naladowania", OUTSIDE);
        int inParking = scooter(80, "dostepna", IN_PARKING);
        int inAreaOnly = scooter(80, "dostepna", IN_AREA_ONLY);
        int inService = scooter(80, "w_serwisie", OUTSIDE);
        int inUse = scooter(80, "w_uzyciu", OUTSIDE);

        generator.generate();

        for (int s : List.of(outside, charging)) {
            assertEquals("sredni", text("SELECT priorytet FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'poza_strefa'", s));
        }
        for (int s : List.of(inParking, inAreaOnly, inService, inUse)) {
            assertEquals(0, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'poza_strefa'", s),
                    "scooter " + s + " must not get an out-of-zone task");
        }
    }

    @Test
    void openOutOfZoneTaskIsNotDuplicatedAndAFinishedOneIsReplaced() throws Exception {
        int scooter = scooter(80, "dostepna", OUTSIDE);
        generator.generate();
        generator.generate();
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'poza_strefa'", scooter));

        update("UPDATE zadania_serwisowe SET status = 'wykonane', wykonano = '2026-05-01T10:00:00' WHERE hulajnoga_id = ?", scooter);
        generator.generate();
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE hulajnoga_id = ? AND typ = 'poza_strefa' "
                + "AND status = 'otwarte'", scooter));
    }

    // ---- pure rules -------------------------------------------------------------------------------------------

    @Test
    void batteryPriorityIsWysokiBelowTenPercentOtherwiseSredni() {
        assertEquals("wysoki", TaskGenerator.batteryPriority(0));
        assertEquals("wysoki", TaskGenerator.batteryPriority(9));
        assertEquals("sredni", TaskGenerator.batteryPriority(10));
        assertEquals("sredni", TaskGenerator.batteryPriority(19));
    }

    @Test
    void aPointIsInsideWhenAnyPolygonContainsIt() {
        List<double[]> square = List.of(new double[] {0, 0}, new double[] {0, 1}, new double[] {1, 1}, new double[] {1, 0});
        assertFalse(TaskGenerator.outsideAll(0.5, 0.5, List.of(square)));
        assertTrue(TaskGenerator.outsideAll(2, 2, List.of(square)));
        assertTrue(TaskGenerator.outsideAll(0.5, 0.5, List.of()));
    }

    // ---- helpers ----------------------------------------------------------------------------------------------

    private static int scooter(int battery, String status, double[] at) throws SQLException {
        return insert("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                + "VALUES (?, 1, 1, ?, ?, ?, ?)", "G-" + System.nanoTime(), battery, status, at[0], at[1]);
    }

    private static int insertReport(int scooter, String status, String priority, Integer assignee) throws SQLException {
        return insert("INSERT INTO zgloszenia (hulajnoga_id, zglaszajacy_id, kategoria, opis, priorytet, status, "
                + "przypisany_id, utworzono) VALUES (?, ?, 'opona', 'Przebita', ?, ?, ?, '2026-05-01T09:00:00')",
                scooter, kasiaId, priority, status, assignee);
    }

    private static int insert(String sql, Object... params) throws SQLException {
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

    private static void update(String sql, Object... params) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            ps.executeUpdate();
        }
    }

    private static String text(String sql, Object... params) throws SQLException {
        try (Connection c = Database.getConnection(); PreparedStatement ps = c.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getString(1);
            }
        }
    }

    private static long count(String sql, Object... params) throws SQLException {
        return Long.parseLong(text(sql, params));
    }

    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
    }
}
