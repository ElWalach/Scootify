package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

public class SchemaVersionRepository {
    /** Highest applied migration; 1 (the stage-1 schema) when {@code schema_version} doesn't exist or is empty. */
    public int currentVersion() {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("SELECT MAX(version) FROM schema_version");
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                int version = rs.getInt(1);
                if (!rs.wasNull()) return version;
            }
        } catch (SQLException tableMissing) {
            // migrations (schema_version) not applied yet → stage-1 schema
        }
        return 1;
    }
}
