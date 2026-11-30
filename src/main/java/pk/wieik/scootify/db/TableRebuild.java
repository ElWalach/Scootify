package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.List;

/**
 * Helper for the SQLite "rebuild table" pattern, needed whenever a migration changes something
 * {@code ALTER TABLE} cannot (CHECK constraints, column types, NOT NULL, foreign keys).
 *
 * <p>The full recipe, of which {@link Migrator} performs the steps marked (M):
 * <ol>
 *   <li>(M) {@code PRAGMA foreign_keys = OFF} – outside the transaction, it is ignored inside one.</li>
 *   <li>(M) {@code BEGIN} – the migration and its {@code schema_version} row commit together.</li>
 *   <li>{@code CREATE TABLE <table>_new (...)} with the new definition.</li>
 *   <li>{@code INSERT INTO <table>_new (cols) SELECT cols FROM <table>}.</li>
 *   <li>{@code DROP TABLE <table>}, then {@code ALTER TABLE <table>_new RENAME TO <table>}.</li>
 *   <li>Recreate the indexes (they are dropped with the old table).</li>
 *   <li>(M) {@code PRAGMA foreign_key_check} – a violation aborts and rolls back the migration.</li>
 *   <li>(M) {@code COMMIT}, then {@code PRAGMA foreign_keys = ON}.</li>
 * </ol>
 * Steps 3–6 are done by {@link #rebuild}. Views and triggers referencing the table must be dropped and recreated by
 * the migration itself.
 */
public final class TableRebuild {
    private TableRebuild() {}

    /**
     * @param table          existing table to replace
     * @param createNewTable full {@code CREATE TABLE <table>_new (...)} statement with the new definition
     * @param copiedColumns  columns copied verbatim from the old to the new table (new columns with defaults can be
     *                       omitted)
     * @param indexes        {@code CREATE INDEX} statements to run after the rename
     */
    public static void rebuild(Connection connection, String table, String createNewTable,
                               List<String> copiedColumns, List<String> indexes) throws SQLException {
        String newTable = table + "_new";
        String columns = String.join(", ", copiedColumns);
        try (Statement st = connection.createStatement()) {
            st.execute("DROP TABLE IF EXISTS " + newTable);
            st.execute(createNewTable);
            st.execute("INSERT INTO " + newTable + " (" + columns + ") SELECT " + columns + " FROM " + table);
            st.execute("DROP TABLE " + table);
            st.execute("ALTER TABLE " + newTable + " RENAME TO " + table);
            for (String index : indexes) {
                st.execute(index);
            }
        }
    }
}
