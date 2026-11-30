package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Applies pending {@link Migration}s to a database. Every migration with a version above the highest recorded one
 * runs in order, each in its own transaction together with its {@code schema_version} row. The first failure rolls
 * that migration back and aborts (fail fast); earlier migrations stay applied.
 */
public final class Migrator {
    private static final System.Logger LOG = System.getLogger(Migrator.class.getName());
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    private final List<Migration> migrations;

    public Migrator(List<Migration> migrations) {
        int expected = 1;
        for (Migration m : migrations) {
            if (m.version() != expected) {
                throw new IllegalArgumentException("Migration versions must be 1,2,3,... in order; found "
                        + m.version() + " where " + expected + " was expected");
            }
            expected++;
        }
        this.migrations = List.copyOf(migrations);
    }

    /** @return the number of migrations applied by this call. */
    public int migrate(Connection connection) throws SQLException {
        boolean originalAutoCommit = connection.getAutoCommit();
        connection.setAutoCommit(true);
        try {
            try (Statement st = connection.createStatement()) {
                st.execute("""
                        CREATE TABLE IF NOT EXISTS schema_version (
                            version INTEGER PRIMARY KEY,
                            opis TEXT NOT NULL,
                            zastosowano TEXT NOT NULL
                        )
                        """);
            }
            int current = currentVersion(connection);
            if (current > migrations.size()) {
                LOG.log(System.Logger.Level.WARNING,
                        "Database schema version {0} is newer than the latest known migration ({1})",
                        current, migrations.size());
            }
            int applied = 0;
            for (Migration migration : migrations) {
                if (migration.version() > current) {
                    applyOne(connection, migration);
                    applied++;
                }
            }
            return applied;
        } finally {
            connection.setAutoCommit(originalAutoCommit);
        }
    }

    public static int currentVersion(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("SELECT COALESCE(MAX(version), 0) FROM schema_version")) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    private void applyOne(Connection connection, Migration migration) throws SQLException {
        // PRAGMA foreign_keys is a no-op inside a transaction, so it is toggled around the transaction. This is what
        // makes the table-rebuild pattern (see TableRebuild) safe: DROP TABLE would otherwise hit ON DELETE RESTRICT.
        try (Statement st = connection.createStatement()) {
            st.execute("PRAGMA foreign_keys = OFF");
        }
        try {
            connection.setAutoCommit(false);
            try {
                migration.apply(connection);
                try (PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO schema_version (version, opis, zastosowano) VALUES (?, ?, ?)")) {
                    ps.setInt(1, migration.version());
                    ps.setString(2, migration.description());
                    ps.setString(3, LocalDateTime.now(ZONE).format(TIMESTAMP));
                    ps.executeUpdate();
                }
                checkForeignKeys(connection);
                connection.commit();
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                LOG.log(System.Logger.Level.ERROR,
                        "Migration " + migration.version() + " failed and was rolled back", e);
                throw e;
            } finally {
                connection.setAutoCommit(true);
            }
        } finally {
            try (Statement st = connection.createStatement()) {
                st.execute("PRAGMA foreign_keys = ON");
            }
        }
        LOG.log(System.Logger.Level.INFO, "Applied migration {0}: {1}", migration.version(), migration.description());
    }

    private static void checkForeignKeys(Connection connection) throws SQLException {
        try (Statement st = connection.createStatement();
             ResultSet rs = st.executeQuery("PRAGMA foreign_key_check")) {
            if (rs.next()) {
                throw new SQLException("Foreign key violation in table '" + rs.getString("table")
                        + "' (rowid " + rs.getLong("rowid") + ") after migration");
            }
        }
    }
}
