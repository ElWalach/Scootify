package pk.wieik.scootify.repository;

import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import pk.wieik.scootify.api.Json;
import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public class ZoneRepository {
    public static final Set<String> TYPES = Set.of("parkowanie", "popyt", "obszar");

    public record ZoneRow(int id, String nazwa, String typ, List<double[]> wielokat, int liczbaHulajnog) {}

    private static final String ZONE_SELECT = """
            SELECT s.id, s.nazwa, s.typ, s.wielokat,
                   (SELECT COUNT(*) FROM hulajnogi h WHERE h.strefa_id = s.id) AS liczba
            FROM strefy s
            """;

    /** All zones (ordered by id), optionally only those of the given type; counts every scooter assigned to a zone. */
    public List<ZoneRow> find(String typ) throws SQLException {
        String sql = ZONE_SELECT + " WHERE (? IS NULL OR s.typ = ?) ORDER BY s.id";
        List<ZoneRow> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, typ);
            ps.setString(2, typ);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(map(rs));
            }
        }
        return rows;
    }

    /** Every zone ordered by name (then id): the administrator's list and form lookup. */
    public List<ZoneRow> findAllByName() throws SQLException {
        List<ZoneRow> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(ZONE_SELECT + " ORDER BY s.nazwa, s.id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) rows.add(map(rs));
        }
        return rows;
    }

    public Optional<ZoneRow> findById(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(ZONE_SELECT + " WHERE s.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Is the name already used by another zone ({@code exceptId} = 0 for none)? Names are unique in the schema. */
    public boolean nameTaken(Connection c, String nazwa, int exceptId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM strefy WHERE nazwa = ? AND id <> ? LIMIT 1")) {
            ps.setString(1, nazwa);
            ps.setInt(2, exceptId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    public int insert(Connection c, String nazwa, String typ, List<double[]> wielokat) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "INSERT INTO strefy (nazwa, typ, wielokat) VALUES (?, ?, ?)", Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, nazwa);
            ps.setString(2, typ);
            ps.setString(3, Json.toJson(wielokat));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    public void update(Connection c, int id, String nazwa, String typ, List<double[]> wielokat) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE strefy SET nazwa = ?, typ = ?, wielokat = ? WHERE id = ?")) {
            ps.setString(1, nazwa);
            ps.setString(2, typ);
            ps.setString(3, Json.toJson(wielokat));
            ps.setInt(4, id);
            ps.executeUpdate();
        }
    }

    public void delete(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("DELETE FROM strefy WHERE id = ?")) {
            ps.setInt(1, id);
            ps.executeUpdate();
        }
    }

    /** Scooters currently assigned to the zone. */
    public int scooterCount(Connection c, int id) throws SQLException {
        return count(c, "SELECT COUNT(*) FROM hulajnogi WHERE strefa_id = ?", id);
    }

    /** Service tasks whose target zone is this one (any status). */
    public int serviceTaskCount(Connection c, int id) throws SQLException {
        return count(c, "SELECT COUNT(*) FROM zadania_serwisowe WHERE strefa_docelowa_id = ?", id);
    }

    private static int count(Connection c, String sql, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    private static ZoneRow map(ResultSet rs) throws SQLException {
        return new ZoneRow(rs.getInt("id"), rs.getString("nazwa"), rs.getString("typ"),
                parsePolygon(rs.getString("wielokat")), rs.getInt("liczba"));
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
