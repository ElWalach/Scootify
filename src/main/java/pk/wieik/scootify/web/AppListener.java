package pk.wieik.scootify.web;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.DevSeeder;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.service.SimulationScheduler;
import pk.wieik.scootify.service.TaskGenerator;

import java.time.Clock;
import java.util.random.RandomGenerator;

@WebListener
public class AppListener implements ServletContextListener {
    private SimulationScheduler simulation; // one listener instance per web app, so a field is enough

    @Override
    public void contextInitialized(ServletContextEvent event) {
        try {
            Database.initialize();
            event.getServletContext().log("SQLite: " + Database.getDatabaseFile());
            System.out.println("SQLite: " + Database.getDatabaseFile());

            String login = System.getenv("ADMIN_LOGIN");
            String password = System.getenv("ADMIN_PASSWORD");
            if ((login == null) != (password == null)) {
                throw new IllegalStateException("Ustaw oba parametry ADMIN_LOGIN i ADMIN_PASSWORD");
            }
            if (login != null && new UserRepository().countUsers() == 0) {
                new UserRepository().createUser(login, password, 2);
                event.getServletContext().log("Utworzono pierwsze konto administratora");
            }

            // After the admin bootstrap, so an ADMIN_LOGIN account is never replaced or duplicated by the seed.
            if (DevSeeder.runIfEnabled()) {
                event.getServletContext().log("Wczytano dane deweloperskie (SCOOTIFY_SEED)");
            }

            new TaskGenerator().generate(); // automatic service tasks for the data as it is at start-up

            if (SimulationScheduler.enabledFromConfig()) {
                simulation = new SimulationScheduler(SimulationScheduler.intervalFromConfig(),
                        Clock.system(Timestamps.ZONE), RandomGenerator.getDefault());
                simulation.start();
                event.getServletContext().log("Symulacja floty uruchomiona");
            }
        } catch (Exception e) {
            throw new IllegalStateException("Nie można zainicjalizować bazy SQLite", e);
        }
    }

    @Override
    public void contextDestroyed(ServletContextEvent event) {
        if (simulation != null) simulation.stop();
    }
}