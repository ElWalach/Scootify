package pk.wieik.scootify.db;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Schema after migrations 2 and 3: upgrade from stage 1, constraints, partial unique indexes, seed script. */
class SchemaV2Test {
    @TempDir
    Path dir;

    private Connection c;

    @BeforeEach
    void open() throws SQLException {
        c = DriverManager.getConnection("jdbc:sqlite:" + dir.resolve("s.db"));
        exec("PRAGMA foreign_keys = ON");
    }

    private void exec(String sql) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.execute(sql);
        }
    }

    private long count(String sql) throws SQLException {
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery(sql)) {
            rs.next();
            return rs.getLong(1);
        }
    }

    private void migrateAll() throws SQLException {
        new Migrator(Migrations.all()).migrate(c);
    }

    private void assertRejected(String sql) {
        assertThrows(SQLException.class, () -> exec(sql), sql);
    }

    private void seedBasics() throws SQLException {
        exec("INSERT INTO uzytkownicy (login, haslo) VALUES ('u1', 'x')");
        exec("INSERT INTO uzytkownicy (login, haslo) VALUES ('u2', 'x')");
        exec("INSERT INTO modele (producent, nazwa, max_predkosc, zasieg_km) VALUES ('A', 'B', 25, 40)");
        exec("INSERT INTO strefy (nazwa) VALUES ('Z')");
        exec("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc) "
                + "VALUES ('Q1', 1, 1, 50, 50.0, 19.9)");
        exec("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, szerokosc, dlugosc) "
                + "VALUES ('Q2', 1, 1, 50, 50.0, 19.9)");
    }

    @Test
    void freshDatabaseHasAllTables() throws Exception {
        migrateAll();
        for (String t : List.of("cennik", "pakiety_uzytkownika", "transakcje", "zgloszenia", "zadania_serwisowe",
                "relokacje_pojazdy", "diagnostyka", "historia_statusow", "wiadomosci_kontaktowe")) {
            assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='" + t + "'"), t);
        }
        assertEquals(0, count("SELECT COUNT(*) FROM pragma_foreign_key_check"));
    }

    @Test
    void stageOneDataSurvivesFinishedRidesKeptAndOpenRidesCancelled() throws Exception {
        new Migrator(Migrations.all().subList(0, 1)).migrate(c);
        seedBasics();
        exec("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                + "VALUES ('Q3', 1, 1, 10, 'w_uzyciu', 50.1, 19.8)");
        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, zakonczenie, koszt) "
                + "VALUES (1, 1, '2025-01-01T10:00:00', '2025-01-01T10:10:00', 5)");
        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, zakonczenie, koszt) "
                + "VALUES (2, 2, '2026-11-20 08:15', '2026-11-20 08:32', 9.3)"); // stage-1 time format
        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, koszt) "
                + "VALUES (2, 3, '2025-01-02T10:00:00', 0)"); // stage-1 "open" ride

        // migration 1 is already applied; everything after it (V2, V3, …) runs here
        assertEquals(Migrations.all().size() - 1, new Migrator(Migrations.all()).migrate(c));

        assertEquals(2, count("SELECT COUNT(*) FROM uzytkownicy WHERE zgoda_marketing = 0 AND powiadomienia = 1"));
        assertEquals(3, count("SELECT COUNT(*) FROM hulajnogi WHERE online = 1"));
        assertEquals(1, count("SELECT COUNT(*) FROM hulajnogi WHERE kod_qr = 'Q3' AND status = 'w_uzyciu' "
                + "AND bateria = 10 AND szerokosc = 50.1 AND id = 3"));
        assertEquals(1, count("SELECT COUNT(*) FROM strefy WHERE typ = 'parkowanie'"));
        assertEquals(2, count("SELECT COUNT(*) FROM przejazdy WHERE status = 'zakonczony' AND dystans_km = 0 "
                + "AND oplata_dodatkowa = 0 AND pakiet_id IS NULL"));
        assertEquals(1, count("SELECT COUNT(*) FROM przejazdy WHERE status = 'anulowany' AND zakonczenie IS NULL "
                + "AND rozpoczecie = '2025-01-02T10:00:00'"));
        assertEquals(1, count("SELECT COUNT(*) FROM przejazdy WHERE rozpoczecie = '2026-11-20T08:15:00' "
                + "AND zakonczenie = '2026-11-20T08:32:00' AND status = 'zakonczony'"));
        assertEquals(1, count("SELECT COUNT(*) FROM przejazdy WHERE rozpoczecie = '2025-01-01T10:00:00' "
                + "AND zakonczenie = '2025-01-01T10:10:00'"), "already-ISO values stay untouched");
        assertEquals(1, count("SELECT COUNT(*) FROM przejazdy WHERE koszt = 5 AND zakonczenie IS NOT NULL"));
    }

    @Test
    void hulajnogiRebuildKeepsForeignKeysAndEnforcement() throws Exception {
        migrateAll();
        seedBasics();
        List<String> parents = new ArrayList<>();
        try (Statement st = c.createStatement(); ResultSet rs = st.executeQuery("PRAGMA foreign_key_list(przejazdy)")) {
            while (rs.next()) parents.add(rs.getString("table"));
        }
        assertTrue(parents.contains("hulajnogi"), parents.toString());
        assertFalse(parents.contains("hulajnogi_new"));
        assertEquals(0, count("SELECT COUNT(*) FROM sqlite_master WHERE name = 'hulajnogi_new'"));

        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie) VALUES (1, 1, '2026-01-01T10:00:00')");
        assertRejected("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie) "
                + "VALUES (1, 999, '2026-01-01T10:00:00')");
        assertRejected("DELETE FROM hulajnogi WHERE id = 1"); // ON DELETE RESTRICT still applies
        assertRejected("UPDATE hulajnogi SET zarezerwowana_przez = 999 WHERE id = 2");
        for (String idx : List.of("idx_hulajnogi_model", "idx_hulajnogi_strefa", "idx_hulajnogi_status")) {
            assertEquals(1, count("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='" + idx + "'"));
        }
    }

    @Test
    void scooterStatusAndNewColumnConstraints() throws Exception {
        migrateAll();
        seedBasics();
        exec("UPDATE hulajnogi SET status = 'zarezerwowana', zarezerwowana_przez = 1, "
                + "zarezerwowana_do = '2026-01-01T10:10:00' WHERE id = 1");
        assertRejected("UPDATE hulajnogi SET status = 'zepsuta' WHERE id = 1");
        assertRejected("UPDATE hulajnogi SET online = 2 WHERE id = 1");
        exec("UPDATE hulajnogi SET numer_seryjny = 'SN-1' WHERE id = 1");
        assertRejected("UPDATE hulajnogi SET numer_seryjny = 'SN-1' WHERE id = 2");
        exec("UPDATE hulajnogi SET numer_seryjny = NULL WHERE id = 1"); // NULLs never collide
    }

    @Test
    void userAndZoneConstraints() throws Exception {
        migrateAll();
        exec("INSERT INTO uzytkownicy (login, haslo, email) VALUES ('a', 'x', 'Jan@Example.com')");
        exec("INSERT INTO uzytkownicy (login, haslo) VALUES ('legacy1', 'x')");
        exec("INSERT INTO uzytkownicy (login, haslo) VALUES ('legacy2', 'x')"); // NULL e-mails coexist
        assertRejected("INSERT INTO uzytkownicy (login, haslo, email) VALUES ('b', 'x', 'jan@example.com')");
        assertRejected("INSERT INTO uzytkownicy (login, haslo, zgoda_marketing) VALUES ('c', 'x', 2)");
        assertRejected("INSERT INTO uzytkownicy (login, haslo, powiadomienia) VALUES ('d', 'x', -1)");
        exec("INSERT INTO strefy (nazwa, typ, wielokat, kolor) VALUES ('P', 'popyt', '[[50.0,19.9]]', '#fff')");
        assertRejected("INSERT INTO strefy (nazwa, typ) VALUES ('Q', 'inna')");
    }

    @Test
    void rideStatusCheckAndPartialUniqueIndexes() throws Exception {
        migrateAll();
        seedBasics();
        assertRejected("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) "
                + "VALUES (1, 1, 't', 'zly')");

        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) "
                + "VALUES (1, 1, '2026-01-01T10:00:00', 'aktywny')");
        // same user, other scooter
        assertRejected("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) "
                + "VALUES (1, 2, '2026-01-01T10:01:00', 'wstrzymany')");
        // same scooter, other user
        assertRejected("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) "
                + "VALUES (2, 1, '2026-01-01T10:01:00', 'aktywny')");
        // finished / unpaid / cancelled rides are unrestricted
        for (String status : List.of("zakonczony", "zakonczony", "nieoplacony", "anulowany")) {
            exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) "
                    + "VALUES (1, 1, '2025-01-01T10:00:00', '" + status + "')");
        }
        // an independent pair is fine, and finishing the first ride frees both slots
        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) "
                + "VALUES (2, 2, '2026-01-01T10:02:00', 'aktywny')");
        exec("UPDATE przejazdy SET status = 'zakonczony' WHERE uzytkownik_id = 1 AND status = 'aktywny'");
        exec("INSERT INTO przejazdy (uzytkownik_id, hulajnoga_id, rozpoczecie, status) "
                + "VALUES (1, 1, '2026-01-01T11:00:00', 'aktywny')");
    }

    @Test
    void newTablesRejectBadValuesAndEnforceForeignKeys() throws Exception {
        migrateAll();
        seedBasics();
        exec("INSERT INTO cennik (nazwa, typ, cena) VALUES ('Minutowy', 'minutowy', 0.5)");
        assertRejected("INSERT INTO cennik (nazwa, typ, cena) VALUES ('X', 'roczny', 1)");
        assertRejected("INSERT INTO cennik (nazwa, typ, cena) VALUES ('X', 'pakiet', -1)");
        assertRejected("INSERT INTO cennik (nazwa, typ, cena, wyrozniony) VALUES ('X', 'pakiet', 1, 5)");

        exec("INSERT INTO pakiety_uzytkownika (uzytkownik_id, cennik_id, pozostale_minuty, kupiono) "
                + "VALUES (1, 1, 60, '2026-01-01T10:00:00')");
        assertRejected("INSERT INTO pakiety_uzytkownika (uzytkownik_id, cennik_id, kupiono) VALUES (1, 99, 't')");

        exec("INSERT INTO transakcje (uzytkownik_id, typ, kwota, utworzono) VALUES (1, 'doladowanie', 20, 't')");
        assertRejected("INSERT INTO transakcje (uzytkownik_id, typ, kwota, utworzono) VALUES (1, 'prezent', 1, 't')");
        assertRejected("INSERT INTO transakcje (uzytkownik_id, typ, kwota, przejazd_id, utworzono) "
                + "VALUES (1, 'przejazd', -1, 99, 't')");

        exec("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, utworzono) "
                + "VALUES (1, 'hamulec', 'pilne', 't')");
        assertEquals(1, count("SELECT COUNT(*) FROM zgloszenia WHERE status = 'nowe' AND niezdatna = 0"));
        assertRejected("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, utworzono) "
                + "VALUES (1, 'inna', 'pilne', 't')");
        assertRejected("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, utworzono) "
                + "VALUES (1, 'bateria', 'krytyczny', 't')");
        assertRejected("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, utworzono) "
                + "VALUES (99, 'bateria', 'niski', 't')");
        assertRejected("INSERT INTO zgloszenia (hulajnoga_id, kategoria, priorytet, status, utworzono) "
                + "VALUES (1, 'bateria', 'niski', 'zamkniete', 't')");

        exec("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, zgloszenie_id, priorytet, utworzono) "
                + "VALUES ('relokacja', 1, 1, 'wysoki', 't')");
        assertEquals(1, count("SELECT COUNT(*) FROM zadania_serwisowe WHERE status = 'otwarte'"));
        assertRejected("INSERT INTO zadania_serwisowe (typ, priorytet, utworzono) VALUES ('sprzatanie', 'niski', 't')");
        assertRejected("INSERT INTO zadania_serwisowe (typ, priorytet, status, utworzono) "
                + "VALUES ('naprawa', 'niski', 'x', 't')");

        exec("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (1, 1, 'do_pobrania')");
        assertRejected("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (1, 1, 'w_vanie')");
        assertRejected("INSERT INTO relokacje_pojazdy (zadanie_id, hulajnoga_id, status) VALUES (1, 2, 'zgubiona')");

        exec("INSERT INTO diagnostyka (hulajnoga_id, serwisant_id, test, wynik, wykonano) VALUES (1, 1, 'hamulec', 'ok', 't')");
        assertRejected("INSERT INTO diagnostyka (hulajnoga_id, serwisant_id, test, wynik, wykonano) "
                + "VALUES (1, 1, 'klakson', 'ok', 't')");
        assertRejected("INSERT INTO diagnostyka (hulajnoga_id, serwisant_id, test, wynik, wykonano) "
                + "VALUES (1, 1, 'hamulec', 'moze', 't')");

        exec("INSERT INTO historia_statusow (encja, encja_id, na_status, zmieniono) VALUES ('hulajnoga', 1, 'dostepna', 't')");
        assertRejected("INSERT INTO historia_statusow (encja, encja_id, na_status, zmieniono) "
                + "VALUES ('uzytkownik', 1, 'x', 't')");
        assertEquals(1, count("SELECT COUNT(*) FROM pragma_index_list('historia_statusow') "
                + "WHERE name = 'idx_historia_encja'"));

        exec("INSERT INTO wiadomosci_kontaktowe (imie, email, wiadomosc, utworzono) VALUES ('Jan', 'j@e.pl', 'hej', 't')");
        assertEquals(1, count("SELECT COUNT(*) FROM wiadomosci_kontaktowe WHERE przeczytana = 0"));

        // ON DELETE: RESTRICT by default, CASCADE for relocation rows when the task goes away
        assertRejected("DELETE FROM hulajnogi WHERE id = 1");
        assertRejected("DELETE FROM zgloszenia WHERE id = 1"); // referenced by the task
        exec("DELETE FROM zadania_serwisowe WHERE id = 1");
        assertEquals(0, count("SELECT COUNT(*) FROM relokacje_pojazdy"));
    }

    @Test
    void testDataScriptRunsOnNewSchemaAndIsIdempotent() throws Exception {
        migrateAll();
        exec("INSERT INTO uzytkownicy (login, haslo) VALUES ('JanKowalski', 'x')");
        exec("INSERT INTO uzytkownicy (login, haslo) VALUES ('AnnaNowak', 'x')");
        String script = Files.readString(Path.of("sql", "dane-testowe.sql"));
        for (int run = 0; run < 2; run++) {
            for (String statement : script.split(";\\s*(\\r?\\n|$)")) {
                if (!statement.isBlank()) exec(statement);
            }
        }
        assertEquals(3, count("SELECT COUNT(*) FROM modele"));
        assertEquals(3, count("SELECT COUNT(*) FROM strefy"));
        assertEquals(4, count("SELECT COUNT(*) FROM hulajnogi"));
        assertEquals(2, count("SELECT COUNT(*) FROM przejazdy WHERE status = 'zakonczony'"));
        assertEquals(0, count("SELECT COUNT(*) FROM pragma_foreign_key_check"));
    }
}
