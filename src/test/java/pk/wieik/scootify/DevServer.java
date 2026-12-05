package pk.wieik.scootify;

import org.apache.catalina.startup.Tomcat;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.DevSeeder;
import pk.wieik.scootify.service.SimulationScheduler;
import pk.wieik.scootify.testing.TestServer;

/**
 * Runs the backend without IntelliJ at http://localhost:8080/scootify (DB from scootify.db.path / default).
 * ./mvnw -q -Pskip-frontend test-compile exec:java -Dexec.mainClass=pk.wieik.scootify.DevServer -Dexec.classpathScope=test
 */
public final class DevServer {
    public static void main(String[] args) throws Exception {
        // Seed dev data into an empty DB by default; opt out with -Dscootify.seed=false.
        if (System.getProperty(DevSeeder.FLAG_PROPERTY) == null) System.setProperty(DevSeeder.FLAG_PROPERTY, "true");
        // The fleet simulation runs by default too; opt out with -Dscootify.simulation=false.
        if (System.getProperty(SimulationScheduler.ENABLED_PROPERTY) == null) {
            System.setProperty(SimulationScheduler.ENABLED_PROPERTY, "true");
        }
        Tomcat tomcat = TestServer.startTomcat(8080);
        System.out.println("Scootify API running: http://localhost:8080" + TestServer.CONTEXT_PATH
                + "/api/health  (DB: " + Database.getDatabaseFile() + ")  – SPA: npm run dev in frontend/");
        tomcat.getServer().await();
    }
}
