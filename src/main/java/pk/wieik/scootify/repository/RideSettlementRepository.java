package pk.wieik.scootify.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Everything ending a ride touches besides the {@code przejazdy} row: tariff and what the user holds (packages,
 * subscription), the wallet ({@code saldo} + {@code transakcje}), the scooter's state after the ride and the
 * automatic low-battery service task. Every method uses the caller's connection (one transaction).
 */
public class RideSettlementRepository {
    public record MinuteTariff(double odblokowanie, double stawka) {}

    /** {@code pozostaleMinuty == null} means the package has no minute limit. */
    public record PackageBucket(int id, Integer pozostaleMinuty) {}

    /** The scooter as it is when a ride ends. */
    public record ScooterRow(int id, String status, int bateria) {}

    /** Active {@code minutowy} tariff; free of charge when none is configured. */
    public MinuteTariff minuteTariff(Connection c) throws SQLException {
        String sql = "SELECT cena, oplata_odblokowanie FROM cennik WHERE typ = 'minutowy' AND aktywny = 1 "
                + "ORDER BY kolejnosc, id LIMIT 1";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            // cena = price per minute
            return rs.next() ? new MinuteTariff(rs.getDouble("oplata_odblokowanie"), rs.getDouble("cena"))
                    : new MinuteTariff(0, 0);
        }
    }

    /** Unexpired {@code pakiet}s with minutes left, those expiring first first. */
    public List<PackageBucket> activePackages(Connection c, int userId, String now) throws SQLException {
        String sql = """
                SELECT p.id, p.pozostale_minuty
                FROM pakiety_uzytkownika p JOIN cennik t ON t.id = p.cennik_id
                WHERE p.uzytkownik_id = ? AND t.typ = 'pakiet'
                  AND (p.wazny_do IS NULL OR p.wazny_do > ?)
                  AND (p.pozostale_minuty IS NULL OR p.pozostale_minuty > 0)
                ORDER BY p.wazny_do IS NULL, p.wazny_do, p.id
                """;
        List<PackageBucket> buckets = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, now);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    int minutes = rs.getInt(2);
                    buckets.add(new PackageBucket(rs.getInt(1), rs.wasNull() ? null : minutes));
                }
            }
        }
        return buckets;
    }

    /** Purchase time of the newest unexpired {@code abonament}, empty for a user without one. */
    public Optional<String> subscriptionSince(Connection c, int userId, String now) throws SQLException {
        String sql = """
                SELECT MAX(p.kupiono)
                FROM pakiety_uzytkownika p JOIN cennik t ON t.id = p.cennik_id
                WHERE p.uzytkownik_id = ? AND t.typ = 'abonament' AND (p.wazny_do IS NULL OR p.wazny_do > ?)
                """;
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, now);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.ofNullable(rs.getString(1)) : Optional.empty();
            }
        }
    }

    /** Finished rides of the user that ended in {@code [from, to)}: pairs {@code [rozpoczecie, zakonczenie]}. */
    public List<String[]> endedRides(Connection c, int userId, String from, String to) throws SQLException {
        String sql = "SELECT rozpoczecie, zakonczenie FROM przejazdy WHERE uzytkownik_id = ? "
                + "AND status IN ('zakonczony', 'nieoplacony') AND zakonczenie >= ? AND zakonczenie < ?";
        List<String[]> rides = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, from);
            ps.setString(3, to);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) rides.add(new String[] {rs.getString(1), rs.getString(2)});
            }
        }
        return rides;
    }

    public void consumePackageMinutes(Connection c, int packageId, int minutes) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement(
                "UPDATE pakiety_uzytkownika SET pozostale_minuty = pozostale_minuty - ? WHERE id = ?")) {
            ps.setInt(1, minutes);
            ps.setInt(2, packageId);
            ps.executeUpdate();
        }
    }

    public double balance(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT saldo FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) throw new SQLException("Użytkownik nie istnieje: " + userId);
                return rs.getDouble(1);
            }
        }
    }

    public void debit(Connection c, int userId, double amount) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE uzytkownicy SET saldo = ROUND(saldo - ?, 2) WHERE id = ?")) {
            ps.setDouble(1, amount);
            ps.setInt(2, userId);
            ps.executeUpdate();
        }
    }

    /** Ledger row; {@code amount} is negative for money out. */
    public void addTransaction(Connection c, int userId, String type, double amount, int rideId, String description,
                               String at) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO transakcje (uzytkownik_id, typ, kwota, "
                + "przejazd_id, opis, utworzono) VALUES (?, ?, ?, ?, ?, ?)")) {
            ps.setInt(1, userId);
            ps.setString(2, type);
            ps.setDouble(3, amount);
            ps.setInt(4, rideId);
            ps.setString(5, description);
            ps.setString(6, at);
            ps.executeUpdate();
        }
    }

    public Optional<ScooterRow> findScooter(Connection c, int id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id, status, bateria FROM hulajnogi WHERE id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new ScooterRow(rs.getInt(1), rs.getString(2), rs.getInt(3)))
                        : Optional.empty();
            }
        }
    }

    /**
     * Parks the scooter: new battery and position (and zone when {@code zoneId} is not null); the status only
     * changes from {@code w_uzyciu}, so a status set by the service team meanwhile is kept.
     */
    public void park(Connection c, int scooterId, String status, int battery, double lat, double lng, Integer zoneId,
                     String at) throws SQLException {
        String sql = "UPDATE hulajnogi SET status = CASE WHEN status = 'w_uzyciu' THEN ? ELSE status END, "
                + "bateria = ?, szerokosc = ?, dlugosc = ?, strefa_id = COALESCE(?, strefa_id), aktualizacja = ? "
                + "WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setInt(2, battery);
            ps.setDouble(3, lat);
            ps.setDouble(4, lng);
            ps.setObject(5, zoneId);
            ps.setString(6, at);
            ps.setInt(7, scooterId);
            ps.executeUpdate();
        }
    }

    /** Opens a {@code bateria} service task unless one is already open for the scooter; true when it was created. */
    public boolean openBatteryTask(Connection c, int scooterId, String priority, String note, String at)
            throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT 1 FROM zadania_serwisowe WHERE hulajnoga_id = ? "
                + "AND typ = 'bateria' AND status IN ('otwarte', 'w_toku')")) {
            ps.setInt(1, scooterId);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return false;
            }
        }
        int taskId;
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO zadania_serwisowe (typ, hulajnoga_id, priorytet, "
                + "status, notatka, utworzono) VALUES ('bateria', ?, ?, 'otwarte', ?, ?)",
                java.sql.Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, scooterId);
            ps.setString(2, priority);
            ps.setString(3, note);
            ps.setString(4, at);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                taskId = keys.getInt(1);
            }
        }
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO historia_statusow (encja, encja_id, z_statusu, "
                + "na_status, notatka, zmieniono) VALUES ('zadanie', ?, NULL, 'otwarte', ?, ?)")) {
            ps.setInt(1, taskId);
            ps.setString(2, note);
            ps.setString(3, at);
            ps.executeUpdate();
        }
        return true;
    }
}
