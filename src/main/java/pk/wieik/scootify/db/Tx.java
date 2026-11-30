package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/** One JDBC transaction that takes SQLite's write lock up front ({@code BEGIN IMMEDIATE}). */
public final class Tx {
    private Tx() {}

    @FunctionalInterface
    public interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    public interface VoidWork {
        void run(Connection connection) throws SQLException;
    }

    public static void run(VoidWork work) throws SQLException {
        run(c -> {
            work.run(c);
            return null;
        });
    }

    /**
     * Runs {@code work} in one transaction: committed when it returns, rolled back when it throws. Taking the write
     * lock first makes competing writers (rent, end ride, …) queue on SQLite's busy timeout instead of failing on a
     * read→write lock upgrade.
     */
    public static <T> T run(Work<T> work) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            try (Statement st = connection.createStatement()) {
                st.execute("BEGIN IMMEDIATE");
            }
            try {
                T result = work.run(connection);
                try (Statement st = connection.createStatement()) {
                    st.execute("COMMIT");
                }
                return result;
            } catch (Throwable t) {
                try (Statement st = connection.createStatement()) {
                    st.execute("ROLLBACK");
                } catch (SQLException rollbackFailure) {
                    t.addSuppressed(rollbackFailure);
                }
                throw t;
            }
        }
    }
}
