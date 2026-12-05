package pk.wieik.scootify.web;

import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.DevSeeder;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.service.TaskGenerator;

@WebListener
public class AppListener implements ServletContextListener {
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
        } catch (Exception e) {
            throw new IllegalStateException("Nie można zainicjalizować bazy SQLite", e);
        }
    }
}