package pk.wieik.scootify;

import org.apache.catalina.startup.Tomcat;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.DevSeeder;
import pk.wieik.scootify.service.SimulationScheduler;
import pk.wieik.scootify.testing.TestServer;

/**
 * Runs the backend without IntelliJ at http://localhost:8080/scootify (DB from scootify.db.path / default).
 * ./mvnw -q -Pskip-frontend test-compile exec:java -Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test
 * An optional first argument is the port (default 8080), e.g. {@code -Dexec.args=8081} – used by the Playwright e2e run.
 */
public final class DevServer {
    private static final int DEFAULT_PORT = 8080;

    public static void main(String[] args) throws Exception {
        int port = args.length > 0 ? Integer.parseInt(args[0].trim()) : DEFAULT_PORT;
        // Seed dev data into an empty DB by default; opt out with -Dscootify.seed=false.
        if (System.getProperty(DevSeeder.FLAG_PROPERTY) == null) System.setProperty(DevSeeder.FLAG_PROPERTY, "true");
        // The fleet simulation runs by default too; opt out with -Dscootify.simulation=false.
        if (System.getProperty(SimulationScheduler.ENABLED_PROPERTY) == null) {
            System.setProperty(SimulationScheduler.ENABLED_PROPERTY, "true");
        }
        Tomcat tomcat = TestServer.startTomcat(port);
        System.out.println("Scootify API running: http://localhost:" + port + TestServer.CONTEXT_PATH
                + "/api/health  (DB: " + Database.getDatabaseFile() + ")  – SPA: npm run dev in frontend/");
        tomcat.getServer().await();
    }
}
