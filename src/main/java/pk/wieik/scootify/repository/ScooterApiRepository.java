package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** SQL for {@code /api/hulajnogi} (the course's "books" resource, renamed to scooters). */
public class ScooterApiRepository {
    public record Hulajnoga(int id, String kodQr, int modelId, int strefaId, int bateria, String status,
                            double szerokosc, double dlugosc, String model, String strefa) {}

    public record HulajnogaInput(String kodQr, int modelId, int strefaId, int bateria, double szerokosc,
                                 double dlugosc) {}

    private static final String SELECT = """
            SELECT h.id, h.kod_qr, h.model_id, h.strefa_id, h.bateria, h.status, h.szerokosc, h.dlugosc,
                   m.producent || ' ' || m.nazwa AS model, s.nazwa AS strefa
            FROM hulajnogi h
            JOIN modele m ON m.id = h.model_id
            JOIN strefy s ON s.id = h.strefa_id
            """;

    public List<Hulajnoga> findAll() throws SQLException {
        List<Hulajnoga> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(SELECT + " ORDER BY h.id");
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) rows.add(map(rs));
        }
        return rows;
    }

    public Optional<Hulajnoga> findById(int id) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(SELECT + " WHERE h.id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    /** Inserts a row (status keeps its DB default) and returns its id from {@code last_insert_rowid()}. */
    public int create(HulajnogaInput in) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("INSERT INTO hulajnogi (kod_qr, model_id, strefa_id, "
                     + "bateria, szerokosc, dlugosc) VALUES (?, ?, ?, ?, ?, ?)")) {
            bind(ps, in);
            ps.executeUpdate();
            try (Statement st = connection.createStatement();
                 ResultSet rs = st.executeQuery("SELECT last_insert_rowid()")) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    /** Updates the six editable columns (never {@code status}); false when no row has this id. */
    public boolean update(int id, HulajnogaInput in) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement("UPDATE hulajnogi SET kod_qr = ?, model_id = ?, "
                     + "strefa_id = ?, bateria = ?, szerokosc = ?, dlugosc = ? WHERE id = ?")) {
            bind(ps, in);
            ps.setInt(7, id);
            return ps.executeUpdate() > 0;
        }
    }

    private static void bind(PreparedStatement ps, HulajnogaInput in) throws SQLException {
        ps.setString(1, in.kodQr());
        ps.setInt(2, in.modelId());
        ps.setInt(3, in.strefaId());
        ps.setInt(4, in.bateria());
        ps.setDouble(5, in.szerokosc());
        ps.setDouble(6, in.dlugosc());
    }

    private static Hulajnoga map(ResultSet rs) throws SQLException {
        return new Hulajnoga(rs.getInt("id"), rs.getString("kod_qr"), rs.getInt("model_id"), rs.getInt("strefa_id"),
                rs.getInt("bateria"), rs.getString("status"), rs.getDouble("szerokosc"), rs.getDouble("dlugosc"),
                rs.getString("model"), rs.getString("strefa"));
    }
}
