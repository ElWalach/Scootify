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

public class PricingRepository {
    public record PricingRow(int id, String nazwa, String typ, double cena, double oplataOdblokowanie,
                             Integer minuty, Integer waznoscDni, String opis, List<String> cechy,
                             boolean wyrozniony) {}

    /** Full price-list entry as the administrator sees it (inactive entries included). */
    public record AdminEntry(int id, String nazwa, String typ, double cena, double oplataOdblokowanie,
                             Integer minuty, Integer waznoscDni, String opis, List<String> cechy,
                             boolean wyrozniony, boolean aktywny, int kolejnosc) {}

    /** Validated column values for an insert or a full update. */
    public record Values(String nazwa, String typ, double cena, double oplataOdblokowanie, Integer minuty,
                         Integer waznoscDni, String opis, List<String> cechy, boolean wyrozniony, boolean aktywny,
                         int kolejnosc) {}

    private static final String ADMIN_SELECT = """
            SELECT id, nazwa, typ, cena, oplata_odblokowanie, minuty, waznosc_dni, opis, cechy, wyrozniony,
                   aktywny, kolejnosc
            FROM cennik
            """;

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

    /** Every price-list entry (active and inactive) in display order, for the administrator. */
    public List<AdminEntry> findAllAdmin() throws SQLException {
        List<AdminEntry> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(ADMIN_SELECT + " ORDER BY kolejnosc, id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) rows.add(mapAdmin(rs));
        }
        return rows;
    }

    public Optional<AdminEntry> findAdmin(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(ADMIN_SELECT + " WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapAdmin(rs)) : Optional.empty();
            }
        }
    }

    public int insert(Connection c, Values v) throws SQLException {
        String sql = "INSERT INTO cennik (nazwa, typ, cena, oplata_odblokowanie, minuty, waznosc_dni, opis, cechy, "
                + "wyrozniony, aktywny, kolejnosc) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bindValues(ps, v);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getInt(1);
            }
        }
    }

    public void update(Connection c, int id, Values v) throws SQLException {
        String sql = "UPDATE cennik SET nazwa = ?, typ = ?, cena = ?, oplata_odblokowanie = ?, minuty = ?, "
                + "waznosc_dni = ?, opis = ?, cechy = ?, wyrozniony = ?, aktywny = ?, kolejnosc = ? WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            bindValues(ps, v);
            ps.setInt(12, id);
            ps.executeUpdate();
        }
    }

    public void setActive(Connection c, int id, boolean aktywny) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE cennik SET aktywny = ? WHERE id = ?")) {
            ps.setInt(1, aktywny ? 1 : 0);
            ps.setInt(2, id);
            ps.executeUpdate();
        }
    }

    /** Clears {@code wyrozniony} on every other entry (only one entry may be featured). */
    public void clearFeatured(Connection c, int exceptId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE cennik SET wyrozniony = 0 WHERE wyrozniony = 1 AND id <> ?")) {
            ps.setInt(1, exceptId);
            ps.executeUpdate();
        }
    }

    /** Active {@code minutowy} entries other than {@code exceptId}. */
    public int activeMinuteTariffsExcept(Connection c, int exceptId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM cennik WHERE typ = 'minutowy' AND aktywny = 1 AND id <> ?")) {
            ps.setInt(1, exceptId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Has any customer bought this entry (a package or subscription)? */
    public boolean wasBought(Connection c, int cennikId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT 1 FROM pakiety_uzytkownika WHERE cennik_id = ? LIMIT 1")) {
            ps.setInt(1, cennikId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    private static void bindValues(PreparedStatement ps, Values v) throws SQLException {
        ps.setString(1, v.nazwa());
        ps.setString(2, v.typ());
        ps.setDouble(3, v.cena());
        ps.setDouble(4, v.oplataOdblokowanie());
        setNullableInt(ps, 5, v.minuty());
        setNullableInt(ps, 6, v.waznoscDni());
        ps.setString(7, v.opis());
        ps.setString(8, Json.toJson(v.cechy()));
        ps.setInt(9, v.wyrozniony() ? 1 : 0);
        ps.setInt(10, v.aktywny() ? 1 : 0);
        ps.setInt(11, v.kolejnosc());
    }

    private static void setNullableInt(PreparedStatement ps, int index, Integer value) throws SQLException {
        if (value == null) ps.setNull(index, java.sql.Types.INTEGER);
        else ps.setInt(index, value);
    }

    private static AdminEntry mapAdmin(ResultSet rs) throws SQLException {
        return new AdminEntry(rs.getInt("id"), rs.getString("nazwa"), rs.getString("typ"),
                rs.getDouble("cena"), rs.getDouble("oplata_odblokowanie"),
                nullableInt(rs, "minuty"), nullableInt(rs, "waznosc_dni"),
                rs.getString("opis"), parseFeatures(rs.getString("cechy")),
                rs.getInt("wyrozniony") == 1, rs.getInt("aktywny") == 1, rs.getInt("kolejnosc"));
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
