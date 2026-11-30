package pk.wieik.scootify.db;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pk.wieik.scootify.testing.TestDatabase;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class MigratorTest {
    @TempDir
    Path dir;

    private Connection open() throws SQLException {
        Connection c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("m.db"));
        try (Statement st = c.createStatement()) {
            st.execute("PRAGMA foreign_keys = ON");
        }
        return c;
    }

    private static List<Integer> versions(Connection c) throws SQLException {
        List<Integer> out = new ArrayList<>();
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT version FROM schema_version ORDER BY version")) {
            while (rs.next()) out.add(rs.getInt(1));
        }
        return out;
    }

    private static boolean tableExists(Connection c, String name) throws SQLException {
        try (Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name='" + name + "'")) {
            return rs.next();
        }
    }

    private static long count(Connection c, String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private record Simple(int version, String description, SqlAction action) implements Migration {
        @Override
        public void apply(Connection c) throws SQLException {
            action.run(c);
        }
    }

    @FunctionalInterface
    private interface SqlAction {
        void run(Connection c) throws SQLException;
    }

    private static Migration sql(int version, String statement) {
        return new Simple(version, "test " + version, c -> {
            try (Statement st = c.createStatement()) {
                st.execute(statement);
            }
        });
    }

    @Test
    void freshDatabaseGetsAllMigrations() throws Exception {
        List<Migration> all = Migrations.all();
        try (Connection c = open()) {
            assertEquals(all.size(), new Migrator(all).migrate(c));
            List<Integer> expected = new ArrayList<>();
            for (int i = 1; i <= all.size(); i++) expected.add(i);
            assertEquals(expected, versions(c));
            assertTrue(tableExists(c, "hulajnogi"));
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT opis, zastosowano FROM schema_version WHERE version = 1")) {
                assertTrue(rs.next());
                assertFalse(rs.getString("opis").isBlank());
                assertTrue(rs.getString("zastosowano").matches("\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}"));
            }
        }
    }

    @Test
    void rerunIsNoOp() throws Exception {
        Migrator migrator = new Migrator(Migrations.all());
        try (Connection c = open()) {
            migrator.migrate(c);
            String stamp;
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT zastosowano FROM schema_version WHERE version = 1")) {
                rs.next();
                stamp = rs.getString(1);
            }
            assertEquals(0, migrator.migrate(c));
            assertEquals(Migrations.all().size(), versions(c).size());
            try (Statement st = c.createStatement();
                 ResultSet rs = st.executeQuery("SELECT zastosowano FROM schema_version WHERE version = 1")) {
                rs.next();
                assertEquals(stamp, rs.getString(1));
            }
        }
    }

    @Test
    void stageOneDatabaseMigratesWithoutDataLoss() throws Exception {
        try (Connection c = open(); Statement stmt = c.createStatement()) {
            // Exact statements of the stage-1 Database.initialize() (git 4cf807f), no schema_version table.
            // uprawnienia: 0 - klient, 1 - serwisant, 2 - administrator
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS uzytkownicy (
                    id INTEGER PRIMARY KEY,
                    login TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    haslo TEXT NOT NULL,
                    uprawnienia INTEGER NOT NULL DEFAULT 0
                        CHECK (uprawnienia IN (0, 1, 2)),
                    saldo REAL NOT NULL DEFAULT 0,
                    zablokowany INTEGER NOT NULL DEFAULT 0
                        CHECK (zablokowany IN (0, 1))
                )
                """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS modele (
                    id INTEGER PRIMARY KEY,
                    producent TEXT NOT NULL,
                    nazwa TEXT NOT NULL,
                    max_predkosc INTEGER NOT NULL CHECK (max_predkosc > 0),
                    zasieg_km INTEGER NOT NULL CHECK (zasieg_km > 0),
                    UNIQUE (producent, nazwa)
                )
                """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS strefy (
                    id INTEGER PRIMARY KEY,
                    nazwa TEXT NOT NULL UNIQUE
                )
                """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS hulajnogi (
                    id INTEGER PRIMARY KEY,
                    kod_qr TEXT NOT NULL UNIQUE,
                    model_id INTEGER NOT NULL,
                    strefa_id INTEGER NOT NULL,
                    bateria INTEGER NOT NULL CHECK (bateria BETWEEN 0 AND 100),
                    status TEXT NOT NULL DEFAULT 'dostepna'
                        CHECK (status IN ('dostepna', 'w_uzyciu', 'w_serwisie', 'do_naladowania')),
                    szerokosc REAL NOT NULL,
                    dlugosc REAL NOT NULL,
                    FOREIGN KEY (model_id) REFERENCES modele(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT,
                    FOREIGN KEY (strefa_id) REFERENCES strefy(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT
                )
                """);

            stmt.execute("""
                CREATE TABLE IF NOT EXISTS przejazdy (
                    id INTEGER PRIMARY KEY,
                    uzytkownik_id INTEGER NOT NULL,
                    hulajnoga_id INTEGER NOT NULL,
                    rozpoczecie TEXT NOT NULL,
                    zakonczenie TEXT,
                    koszt REAL NOT NULL DEFAULT 0 CHECK (koszt >= 0),
                    FOREIGN KEY (uzytkownik_id) REFERENCES uzytkownicy(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT,
                    FOREIGN KEY (hulajnoga_id) REFERENCES hulajnogi(id)
                        ON UPDATE CASCADE ON DELETE RESTRICT
                )
                """);

            stmt.execute("CREATE INDEX IF NOT EXISTS idx_hulajnogi_model ON hulajnogi(model_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_hulajnogi_strefa ON hulajnogi(strefa_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_przejazdy_uzytkownik ON przejazdy(uzytkownik_id)");
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_przejazdy_hulajnoga ON przejazdy(hulajnoga_id)");

            stmt.execute("INSERT INTO uzytkownicy (login, haslo, uprawnienia, saldo) VALUES ('anna', 'hash', 2, 12.5)");
            stmt.execute("INSERT INTO modele (producent, nazwa, max_predkosc, zasieg_km) VALUES ('Xiaomi', 'Pro 2', 25, 45)");
            stmt.execute("INSERT INTO strefy (nazwa) VALUES ('Centrum')");
            stmt.execute("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES ('QR-1', 1, 1, 80, 'w_uzyciu', 50.06, 19.94)");
            stmt.execute("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, koszt) "
                    + "VALUES (1, 1, '2025-01-01T10:00:00', 3.5)");

            assertEquals(Migrations.all().size(), new Migrator(Migrations.all()).migrate(c));
            assertEquals(List.of(1), versions(c).subList(0, 1));

            assertEquals(1, count(c, "SELECT COUNT(*) FROM uzytkownicy WHERE login='anna' AND saldo=12.5 AND uprawnienia=2"));
            assertEquals(1, count(c, "SELECT COUNT(*) FROM modele"));
            assertEquals(1, count(c, "SELECT COUNT(*) FROM strefy"));
            assertEquals(1, count(c, "SELECT COUNT(*) FROM hulajnogi WHERE kod_qr='QR-1' AND status='w_uzyciu'"));
            assertEquals(1, count(c, "SELECT COUNT(*) FROM przejazdy WHERE koszt=3.5"));
        }
    }

    @Test
    void failingMigrationRollsBackAndKeepsVersion() throws Exception {
        List<Migration> list = List.of(
                sql(1, "CREATE TABLE a (id INTEGER PRIMARY KEY)"),
                new Simple(2, "boom", conn -> {
                    try (Statement st = conn.createStatement()) {
                        st.execute("CREATE TABLE b (id INTEGER PRIMARY KEY)");
                        st.execute("INSERT INTO a (id) VALUES (1)");
                        st.execute("THIS IS NOT SQL");
                    }
                }),
                sql(3, "CREATE TABLE c (id INTEGER PRIMARY KEY)"));
        try (Connection c = open()) {
            assertThrows(SQLException.class, () -> new Migrator(list).migrate(c));
            assertEquals(List.of(1), versions(c));
            assertTrue(tableExists(c, "a"));
            assertFalse(tableExists(c, "b"), "partial changes of the failed migration must be rolled back");
            assertFalse(tableExists(c, "c"), "later migrations must not run");
            assertEquals(0, count(c, "SELECT COUNT(*) FROM a"));
            assertTrue(c.getAutoCommit());
            assertEquals(1, count(c, "PRAGMA foreign_keys"), "foreign keys must be re-enabled after a failure");
        }
    }

    @Test
    void migrationLeavingForeignKeyViolationIsRolledBack() throws Exception {
        List<Migration> list = List.of(
                sql(1, "CREATE TABLE p (id INTEGER PRIMARY KEY)"),
                sql(2, "CREATE TABLE ch (id INTEGER PRIMARY KEY, p_id INTEGER REFERENCES p(id))"),
                new Simple(3, "dangling", conn -> {
                    try (Statement st = conn.createStatement()) {
                        st.execute("INSERT INTO ch (id, p_id) VALUES (1, 99)");
                    }
                }));
        try (Connection c = open()) {
            SQLException e = assertThrows(SQLException.class, () -> new Migrator(list).migrate(c));
            assertTrue(e.getMessage().contains("Foreign key"));
            assertEquals(List.of(1, 2), versions(c));
            assertEquals(0, count(c, "SELECT COUNT(*) FROM ch"));
        }
    }

    @Test
    void rejectsNonSequentialVersions() {
        assertThrows(IllegalArgumentException.class,
                () -> new Migrator(List.of(sql(1, "SELECT 1"), sql(3, "SELECT 1"))));
    }

    @Test
    void tableRebuildChangesCheckConstraintAndKeepsDataAndReferences() throws Exception {
        List<Migration> list = List.of(
                sql(1, "CREATE TABLE t (id INTEGER PRIMARY KEY, status TEXT NOT NULL CHECK (status IN ('a','b')))"),
                sql(2, "CREATE TABLE child (id INTEGER PRIMARY KEY, t_id INTEGER NOT NULL REFERENCES t(id) ON DELETE CASCADE)"),
                sql(3, "CREATE INDEX idx_t_status ON t(status)"),
                new Simple(4, "widen CHECK", conn -> TableRebuild.rebuild(conn, "t",
                        "CREATE TABLE t_new (id INTEGER PRIMARY KEY, status TEXT NOT NULL CHECK (status IN ('a','b','c')))",
                        List.of("id", "status"),
                        List.of("CREATE INDEX idx_t_status ON t(status)"))));
        try (Connection c = open()) {
            new Migrator(list.subList(0, 3)).migrate(c);
            try (Statement st = c.createStatement()) {
                st.execute("INSERT INTO t (id, status) VALUES (1, 'a')");
                st.execute("INSERT INTO child (id, t_id) VALUES (1, 1)");
            }
            assertEquals(1, new Migrator(list).migrate(c));

            assertEquals(1, count(c, "SELECT COUNT(*) FROM child"), "ON DELETE CASCADE must not fire during rebuild");
            assertEquals(1, count(c, "SELECT COUNT(*) FROM t WHERE status='a'"));
            assertEquals(1, count(c, "SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='idx_t_status'"));
            assertFalse(tableExists(c, "t_new"));
            try (Statement st = c.createStatement()) {
                st.execute("INSERT INTO t (id, status) VALUES (2, 'c')");
            }
            assertEquals(1, count(c, "PRAGMA foreign_keys"));
        }
    }

    @Test
    void databaseInitializeUsesMigrator() throws Exception {
        try (TestDatabase db = TestDatabase.create()) {
            Database.initialize(); // second call: no-op
            try (Connection c = Database.getConnection()) {
                assertEquals(Migrations.all().size(), Migrator.currentVersion(c));
                assertEquals(Migrations.all().size(), count(c, "SELECT COUNT(*) FROM schema_version"));
            }
        }
    }
}
