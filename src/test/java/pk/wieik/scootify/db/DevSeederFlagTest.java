package pk.wieik.scootify.db;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.testing.TestDatabase;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The listener entry point {@link DevSeeder#runIfEnabled()} honours the flag. */
class DevSeederFlagTest {
    private TestDatabase db;
    private String previous;

    @BeforeEach
    void setUp() throws Exception {
        Assumptions.assumeTrue(System.getenv(DevSeeder.FLAG_ENV) == null, "SCOOTIFY_SEED is set in the environment");
        previous = System.getProperty(DevSeeder.FLAG_PROPERTY);
        System.clearProperty(DevSeeder.FLAG_PROPERTY);
        db = TestDatabase.create();
    }

    @AfterEach
    void tearDown() throws Exception {
        if (previous == null) System.clearProperty(DevSeeder.FLAG_PROPERTY);
        else System.setProperty(DevSeeder.FLAG_PROPERTY, previous);
        if (db != null) db.close();
    }

    private static long scooters() throws Exception {
        try (Connection c = Database.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM hulajnogi")) {
            rs.next();
            return rs.getLong(1);
        }
    }

    @Test
    void noOpWithoutFlag() throws Exception {
        assertFalse(DevSeeder.runIfEnabled());
        assertEquals(0, scooters());
    }

    @Test
    void seedsWithPropertyAndOnlyOnce() throws Exception {
        System.setProperty(DevSeeder.FLAG_PROPERTY, "true");
        assertTrue(DevSeeder.runIfEnabled());
        assertEquals(50, scooters());
        assertFalse(DevSeeder.runIfEnabled());
        assertEquals(50, scooters());
    }
}
