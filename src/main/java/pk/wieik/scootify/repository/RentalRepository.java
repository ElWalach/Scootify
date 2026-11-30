package pk.wieik.scootify.repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

/**
 * Statements for reserving and renting a scooter. Every method takes the caller's connection so that the service can
 * run them in one transaction. Reservations are "active" only while {@code zarezerwowana_do} is not in the past.
 */
public class RentalRepository {
    public record ScooterState(int id, String status, Integer zarezerwowanaPrzez, String zarezerwowanaDo,
                               double szerokosc, double dlugosc) {
        /** Status with an expired reservation treated as free. */
        public String effectiveStatus(String now) {
            boolean expired = "zarezerwowana".equals(status) && zarezerwowanaDo != null
                    && zarezerwowanaDo.compareTo(now) < 0;
            return expired ? "dostepna" : status;
        }
    }

    public record Account(double saldo, boolean zablokowany) {}

    public Optional<ScooterState> findScooter(Connection c, int id) throws SQLException {
        String sql = "SELECT id, status, zarezerwowana_przez, zarezerwowana_do, szerokosc, dlugosc "
                + "FROM hulajnogi WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                int by = rs.getInt("zarezerwowana_przez");
                return Optional.of(new ScooterState(rs.getInt("id"), rs.getString("status"),
                        rs.wasNull() ? null : by, rs.getString("zarezerwowana_do"),
                        rs.getDouble("szerokosc"), rs.getDouble("dlugosc")));
            }
        }
    }

    public Optional<Account> findAccount(Connection c, int userId) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT saldo, zablokowany FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(new Account(rs.getDouble(1), rs.getInt(2) == 1)) : Optional.empty();
            }
        }
    }

    /** Does the user hold a reservation that has not expired yet (on any scooter)? */
    public boolean hasActiveReservation(Connection c, int userId, String now) throws SQLException {
        String sql = "SELECT 1 FROM hulajnogi WHERE zarezerwowana_przez = ? AND status = 'zarezerwowana' "
                + "AND zarezerwowana_do >= ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, now);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Conditional reserve: succeeds (true) only for a free scooter or one whose reservation has expired. */
    public boolean reserve(Connection c, int scooterId, int userId, String until, String now) throws SQLException {
        String sql = "UPDATE hulajnogi SET status = 'zarezerwowana', zarezerwowana_przez = ?, zarezerwowana_do = ? "
                + "WHERE id = ? AND (status = 'dostepna' OR (status = 'zarezerwowana' AND zarezerwowana_do < ?))";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, until);
            ps.setInt(3, scooterId);
            ps.setString(4, now);
            return ps.executeUpdate() == 1;
        }
    }

    /** Frees the scooter if it is reserved by this user. */
    public boolean release(Connection c, int scooterId, int userId) throws SQLException {
        String sql = "UPDATE hulajnogi SET status = 'dostepna', zarezerwowana_przez = NULL, zarezerwowana_do = NULL "
                + "WHERE id = ? AND status = 'zarezerwowana' AND zarezerwowana_przez = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, scooterId);
            ps.setInt(2, userId);
            return ps.executeUpdate() == 1;
        }
    }

    /**
     * Conditional start of use: only a free scooter, one reserved by this user, or one whose reservation expired.
     * The row count is the arbiter when two clients race for the same scooter.
     */
    public boolean markInUse(Connection c, int scooterId, int userId, String now) throws SQLException {
        String sql = "UPDATE hulajnogi SET status = 'w_uzyciu', zarezerwowana_przez = NULL, zarezerwowana_do = NULL "
                + "WHERE id = ? AND (status = 'dostepna' OR (status = 'zarezerwowana' AND "
                + "(zarezerwowana_przez = ? OR zarezerwowana_do < ?)))";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, scooterId);
            ps.setInt(2, userId);
            ps.setString(3, now);
            return ps.executeUpdate() == 1;
        }
    }

    /** Unlock fee of the active per-minute tariff; 0 when none is configured. */
    public double unlockFee(Connection c) throws SQLException {
        String sql = "SELECT oplata_odblokowanie FROM cennik WHERE typ = 'minutowy' AND aktywny = 1 "
                + "ORDER BY kolejnosc, id LIMIT 1";
        try (PreparedStatement ps = c.prepareStatement(sql); ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getDouble(1) : 0;
        }
    }

    /** A package that has not expired and has minutes left (or is unlimited: {@code pozostale_minuty IS NULL}). */
    public boolean hasActivePackage(Connection c, int userId, String now) throws SQLException {
        String sql = "SELECT 1 FROM pakiety_uzytkownika WHERE uzytkownik_id = ? AND wazny_do > ? "
                + "AND (pozostale_minuty IS NULL OR pozostale_minuty > 0)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, now);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    /** Appends a {@code historia_statusow} row for a scooter status change. */
    public void addScooterHistory(Connection c, int scooterId, String from, String to, int userId, String note,
                                  String at) throws SQLException {
        String sql = "INSERT INTO historia_statusow (encja, encja_id, z_statusu, na_status, zmienil_id, notatka, "
                + "zmieniono) VALUES ('hulajnoga', ?, ?, ?, ?, ?, ?)";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setInt(1, scooterId);
            ps.setString(2, from);
            ps.setString(3, to);
            ps.setInt(4, userId);
            ps.setString(5, note);
            ps.setString(6, at);
            ps.executeUpdate();
        }
    }
}
