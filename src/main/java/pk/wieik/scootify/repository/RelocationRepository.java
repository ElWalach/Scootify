package pk.wieik.scootify.repository;

import pk.wieik.scootify.repository.ServiceTaskRepository.ScooterRef;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * SQL specific to relocations: the vehicles of a task with their photo, the target zone, and the pickup / delivery
 * writes. Task rows and the task's status history come from {@link ServiceTaskRepository}. Methods take the caller's
 * connection and run inside its transaction; the write methods return false when the row was not in the expected
 * state (conditional {@code UPDATE} + row count).
 */
public class RelocationRepository {
    /** A relocation vehicle: state in the task ({@code do_pobrania}, {@code w_vanie}, {@code dostarczona}), photo name or null. */
    public record Pojazd(String status, String zdjecie, ScooterRef hulajnoga) {}

    /** A zone with its polygon as {@code [lat, lng]} vertices. */
    public record Zone(int id, String nazwa, List<double[]> wielokat) {}

    private static final String VEHICLE_SELECT = """
            SELECT r.status AS r_status, r.zdjecie AS r_zdjecie,
                   h.id AS h_id, h.kod_qr AS h_kod_qr, h.bateria AS h_bateria, h.szerokosc AS h_szerokosc,
                   h.dlugosc AS h_dlugosc, h.status AS h_status
            FROM relokacje_pojazdy r JOIN hulajnogi h ON h.id = r.hulajnoga_id
            """;

    // ---- reads -----------------------------------------------------------------------------------------------

    public Optional<Pojazd> findVehicle(Connection c, int taskId, int scooterId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(VEHICLE_SELECT
                + " WHERE r.zadanie_id = ? AND r.hulajnoga_id = ?")) {
            ps.setInt(1, taskId);
            ps.setInt(2, scooterId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(map(rs)) : Optional.empty();
            }
        }
    }

    public List<Pojazd> vehicles(Connection c, int taskId) throws SQLException {
        List<Pojazd> rows = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(VEHICLE_SELECT
                + " WHERE r.zadanie_id = ? ORDER BY r.hulajnoga_id")) {
            ps.setInt(1, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rows.add(map(rs));
            }
        }
        return rows;
    }

    public Optional<Zone> findZone(Connection c, int zoneId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id, nazwa, wielokat FROM strefy WHERE id = ?")) {
            ps.setInt(1, zoneId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next()
                        ? Optional.of(new Zone(rs.getInt("id"), rs.getString("nazwa"),
                                ZoneRepository.parsePolygon(rs.getString("wielokat"))))
                        : Optional.empty();
            }
        }
    }

    /** Vehicles of the task that are not delivered yet. */
    public int countUndelivered(Connection c, int taskId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "SELECT COUNT(*) FROM relokacje_pojazdy WHERE zadanie_id = ? AND status <> 'dostarczona'")) {
            ps.setInt(1, taskId);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                return rs.getInt(1);
            }
        }
    }

    // ---- writes ----------------------------------------------------------------------------------------------

    /** {@code do_pobrania} → {@code w_vanie}; false when the vehicle was not waiting for pickup. */
    public boolean markPicked(Connection c, int taskId, int scooterId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE relokacje_pojazdy SET status = 'w_vanie'
                WHERE zadanie_id = ? AND hulajnoga_id = ? AND status = 'do_pobrania'
                """)) {
            ps.setInt(1, taskId);
            ps.setInt(2, scooterId);
            return ps.executeUpdate() == 1;
        }
    }

    /** {@code w_vanie} → {@code dostarczona} with the control photo, the delivery point and the checklist. */
    public boolean markDelivered(Connection c, int taskId, int scooterId, String zdjecie, double lat, double lng,
                                 String checklista, String now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE relokacje_pojazdy
                SET status = 'dostarczona', zdjecie = ?, szerokosc = ?, dlugosc = ?, checklista = ?, dostarczono = ?
                WHERE zadanie_id = ? AND hulajnoga_id = ? AND status = 'w_vanie'
                """)) {
            ps.setString(1, zdjecie);
            ps.setDouble(2, lat);
            ps.setDouble(3, lng);
            ps.setString(4, checklista);
            ps.setString(5, now);
            ps.setInt(6, taskId);
            ps.setInt(7, scooterId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Scooter status change, conditional on its current status being {@code from}. */
    public boolean changeScooterStatus(Connection c, int scooterId, String from, String to, String now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE hulajnogi SET status = ?, aktualizacja = ? WHERE id = ? AND status = ?")) {
            ps.setString(1, to);
            ps.setString(2, now);
            ps.setInt(3, scooterId);
            ps.setString(4, from);
            return ps.executeUpdate() == 1;
        }
    }

    /** Delivered scooter: {@code w_serwisie} → {@code dostepna} at the given point in the given zone. */
    public boolean placeScooter(Connection c, int scooterId, double lat, double lng, int zoneId, String now)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("""
                UPDATE hulajnogi SET status = 'dostepna', szerokosc = ?, dlugosc = ?, strefa_id = ?, aktualizacja = ?
                WHERE id = ? AND status = 'w_serwisie'
                """)) {
            ps.setDouble(1, lat);
            ps.setDouble(2, lng);
            ps.setInt(3, zoneId);
            ps.setString(4, now);
            ps.setInt(5, scooterId);
            return ps.executeUpdate() == 1;
        }
    }

    private static Pojazd map(ResultSet rs) throws SQLException {
        ScooterRef scooter = new ScooterRef(rs.getInt("h_id"), rs.getString("h_kod_qr"), rs.getInt("h_bateria"),
                rs.getDouble("h_szerokosc"), rs.getDouble("h_dlugosc"), rs.getString("h_status"));
        return new Pojazd(rs.getString("r_status"), rs.getString("r_zdjecie"), scooter);
    }
}
