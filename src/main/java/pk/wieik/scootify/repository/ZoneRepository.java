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
import java.util.Set;

public class ZoneRepository {
    public static final Set<String> TYPES = Set.of("parkowanie", "popyt", "obszar");

    public record ZoneRow(int id, String nazwa, String typ, List<double[]> wielokat, int liczbaHulajnog) {}

    /** All zones (ordered by id), optionally only those of the given type; counts every scooter assigned to a zone. */
    public List<ZoneRow> find(String typ) throws SQLException {
        String sql = """
                SELECT s.id, s.nazwa, s.typ, s.wielokat,
                       (SELECT COUNT(*) FROM hulajnogi h WHERE h.strefa_id = s.id) AS liczba
                FROM strefy s
                WHERE (? IS NULL OR s.typ = ?)
                ORDER BY s.id
                """;
        List<ZoneRow> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, typ);
            ps.setString(2, typ);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new ZoneRow(rs.getInt("id"), rs.getString("nazwa"), rs.getString("typ"),
                            parsePolygon(rs.getString("wielokat")), rs.getInt("liczba")));
                }
            }
        }
        return rows;
    }

    /** {@code wielokat} is a JSON text column of [lat, lng] pairs; null/blank/malformed yields an empty list. */
    static List<double[]> parsePolygon(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<double[]> polygon = Json.gson().fromJson(json, new TypeToken<List<double[]>>() {}.getType());
            return polygon == null ? List.of() : polygon;
        } catch (JsonParseException e) {
            return List.of();
        }
    }
}
