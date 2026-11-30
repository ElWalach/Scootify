package pk.wieik.scootify.service;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Rules that the HTTP layer pre-empts (a blocked session gets 403 from ApiSecurityFilter first). */
class RentalServiceTest {
    private static TestDatabase db;

    @BeforeAll
    static void start() throws Exception {
        db = TestDatabase.create();
        new UserRepository().createUser("blocked", "correct-horse-battery", 0);
        try (Connection c = Database.getConnection(); Statement s = c.createStatement()) {
            s.execute("UPDATE uzytkownicy SET zablokowany = 1, saldo = 100");
            s.execute("INSERT INTO modele (id, producent, nazwa, max_predkosc, zasieg_km) VALUES (1, 'X', 'Y', 25, 30)");
            s.execute("INSERT INTO strefy (id, nazwa, typ) VALUES (1, 'Centrum', 'parkowanie')");
            s.execute("INSERT INTO hulajnogi (id, kod_qr, model_id, strefa_id, bateria, status, szerokosc, dlugosc) "
                    + "VALUES (1, 'SC-1', 1, 1, 80, 'dostepna', 52.0, 21.0)");
        }
    }

    @AfterAll
    static void stop() throws Exception {
        db.close();
    }

    @Test
    void blockedAccountCannotRent() throws Exception {
        int userId;
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT id FROM uzytkownicy")) {
            rs.next();
            userId = rs.getInt(1);
        }
        ApiException e = assertThrows(ApiException.class, () -> new RentalService().rent(userId, 1));
        assertEquals(409, e.status());
        assertEquals("KONTO_ZABLOKOWANE", e.kod());
        try (Connection c = Database.getConnection(); Statement s = c.createStatement();
             ResultSet rs = s.executeQuery("SELECT status FROM hulajnogi WHERE id = 1")) {
            rs.next();
            assertEquals("dostepna", rs.getString(1));
        }
    }
}
