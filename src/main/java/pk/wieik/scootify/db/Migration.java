package pk.wieik.scootify.db;

import java.sql.Connection;
import java.sql.SQLException;

/**
 * One numbered, immutable schema change. Never edit a migration that has been released – add a new one.
 *
 * <p>{@link #apply(Connection)} runs inside a transaction opened by {@link Migrator}; do not commit, roll back or
 * change {@code autoCommit} in it. Foreign-key enforcement is switched off for the duration of the migration (see
 * {@link TableRebuild}) and {@code PRAGMA foreign_key_check} runs before the commit.
 */
public interface Migration {
    /** Strictly increasing, starting at 1. */
    int version();

    /** Short human-readable description stored in {@code schema_version.opis}. */
    String description();

    void apply(Connection connection) throws SQLException;
}
