package pk.wieik.scootify.db;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;


public final class Database {
    private static final String DRIVER = "org.sqlite.JDBC";
    public static final String PATH_PROPERTY = "scootify.db.path";
    public static final String PATH_ENV = "SCOOTIFY_DB_PATH";

    private static volatile Path override;

    private Database() {}

    /** Forces a specific DB file (used by tests); pass null to go back to property/env/default resolution. */
    public static void useFile(Path file) {
        override = file == null ? null : file.toAbsolutePath().normalize();
    }

    /** Resolution order: useFile() override, system property, env variable, ~/data/scootify/scootify.db. */
    public static Path getDatabaseFile() {
        Path forced = override;
        if (forced != null) return forced;
        String configured = System.getProperty(PATH_PROPERTY);
        if (configured == null || configured.isBlank()) configured = System.getenv(PATH_ENV);
        if (configured != null && !configured.isBlank()) {
            return Path.of(configured).toAbsolutePath().normalize();
        }
        return Path.of(System.getProperty("user.home"), "data", "scootify", "scootify.db")
                .toAbsolutePath().normalize();
    }

    public static Connection getConnection() throws SQLException {
        try {
            Class.forName(DRIVER);
        } catch (ClassNotFoundException e) {
            System.err.println("No JDBC driver");
            e.printStackTrace();
        }
        Connection connection = DriverManager.getConnection("jdbc:sqlite:" + getDatabaseFile());
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys = ON");
            statement.execute("PRAGMA busy_timeout = 5000");
        } catch (SQLException ex) {
            connection.close();
            throw ex;
        }
        return connection;
    }

    /** Creates the DB directory and brings the schema up to date by running pending {@link Migrations}. */
    public static void initialize() throws IOException, SQLException {
        Files.createDirectories(getDatabaseFile().getParent());

        try (Connection connection = getConnection()) {
            new Migrator(Migrations.all()).migrate(connection);
        }
    }
}
