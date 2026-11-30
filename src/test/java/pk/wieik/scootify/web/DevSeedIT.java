package pk.wieik.scootify.web;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.DevSeeder;
import pk.wieik.scootify.testing.TestDatabase;
import pk.wieik.scootify.testing.TestServer;

import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** AppListener seeds dev data on startup when -Dscootify.seed=true, and the seeded accounts can log in. */
class DevSeedIT {
    private static TestDatabase db;
    private static TestServer server;

    @BeforeAll
    static void start() throws Exception {
        System.setProperty(DevSeeder.FLAG_PROPERTY, "true");
        db = TestDatabase.create();
        server = TestServer.start();
    }

    @AfterAll
    static void stop() throws Exception {
        server.close();
        db.close();
        System.clearProperty(DevSeeder.FLAG_PROPERTY);
    }

    private HttpResponse<String> login(String user) throws Exception {
        var req = HttpRequest.newBuilder(server.uri("/logowanie"))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString("login=" + user + "&haslo=Scootify2026!&password=Scootify2026!"))
                .build();
        return server.client().send(req, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void listenerSeededTheDatabase() throws Exception {
        try (Connection c = Database.getConnection(); Statement st = c.createStatement();
             ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM hulajnogi")) {
            rs.next();
            assertEquals(50, rs.getInt(1));
        }
    }

    @Test
    void seededAccountsCanLogIn() throws Exception {
        for (String user : new String[] {"admin", "serwis", "JanKowalski", "AnnaNowak"}) {
            var res = login(user);
            assertEquals(302, res.statusCode(), user);
            assertTrue(!res.headers().firstValue("Location").orElse("").contains("blad"), user);
        }
        var blocked = login("zablokowany");
        assertTrue(blocked.headers().firstValue("Location").orElse("").contains("blad"));
    }
}
