package pk.wieik.scootify.repository;

import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import pk.wieik.scootify.api.Json;
import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class PricingRepository {
    public record PricingRow(int id, String nazwa, String typ, double cena, double oplataOdblokowanie,
                             Integer minuty, Integer waznoscDni, String opis, List<String> cechy,
                             boolean wyrozniony) {}

    /** Active price-list entries in display order. */
    public List<PricingRow> findActive() throws SQLException {
        String sql = """
                SELECT id, nazwa, typ, cena, oplata_odblokowanie, minuty, waznosc_dni, opis, cechy, wyrozniony
                FROM cennik
                WHERE aktywny = 1
                ORDER BY kolejnosc, id
                """;
        List<PricingRow> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                rows.add(new PricingRow(
                        rs.getInt("id"), rs.getString("nazwa"), rs.getString("typ"),
                        rs.getDouble("cena"), rs.getDouble("oplata_odblokowanie"),
                        nullableInt(rs, "minuty"), nullableInt(rs, "waznosc_dni"),
                        rs.getString("opis"), parseFeatures(rs.getString("cechy")),
                        rs.getInt("wyrozniony") == 1));
            }
        }
        return rows;
    }

    private static Integer nullableInt(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : value;
    }

    /** {@code cechy} is a JSON text column; null, blank or malformed content yields an empty list. */
    static List<String> parseFeatures(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> features = Json.gson().fromJson(json, new TypeToken<List<String>>() {}.getType());
            return features == null ? List.of() : features;
        } catch (JsonParseException e) {
            return List.of();
        }
    }
}
