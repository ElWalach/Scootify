package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Wallet data: balance ({@code uzytkownicy.saldo}), bought packages and the {@code transakcje} ledger. */
public class WalletRepository {
    /** Unexpired package with minutes left (or unlimited minutes); {@code pozostaleMinuty}/{@code waznyDo} may be null. */
    public record ActivePackage(int id, String nazwa, Integer pozostaleMinuty, String waznyDo) {}

    /** The {@code cennik} columns needed to sell a package or subscription. */
    public record PricingItem(int id, String nazwa, String typ, double cena, Integer minuty, Integer waznoscDni,
                              boolean aktywny) {}

    public record TransactionRow(int id, String typ, double kwota, String opis, String utworzono) {}

    public Optional<Double> balance(int userId) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            return balance(connection, userId);
        }
    }

    private static Optional<Double> balance(Connection connection, int userId) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement("SELECT saldo FROM uzytkownicy WHERE id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(rs.getDouble(1)) : Optional.empty();
            }
        }
    }

    /** Most recently bought package that is still valid at {@code now} and has minutes left. */
    public Optional<ActivePackage> activePackage(int userId, String now) throws SQLException {
        String sql = """
                SELECT p.id, c.nazwa, p.pozostale_minuty, p.wazny_do
                FROM pakiety_uzytkownika p JOIN cennik c ON c.id = p.cennik_id
                WHERE p.uzytkownik_id = ?
                  AND (p.wazny_do IS NULL OR p.wazny_do > ?)
                  AND (p.pozostale_minuty IS NULL OR p.pozostale_minuty > 0)
                ORDER BY p.kupiono DESC, p.id DESC
                LIMIT 1
                """;
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setString(2, now);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                int minutes = rs.getInt("pozostale_minuty");
                Integer remaining = rs.wasNull() ? null : minutes;
                return Optional.of(new ActivePackage(rs.getInt("id"), rs.getString("nazwa"), remaining,
                        rs.getString("wazny_do")));
            }
        }
    }

    public Optional<PricingItem> findPricing(int id) throws SQLException {
        String sql = "SELECT id, nazwa, typ, cena, minuty, waznosc_dni, aktywny FROM cennik WHERE id = ?";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                int minutes = rs.getInt("minuty");
                Integer minuty = rs.wasNull() ? null : minutes;
                int days = rs.getInt("waznosc_dni");
                Integer waznosc = rs.wasNull() ? null : days;
                return Optional.of(new PricingItem(rs.getInt("id"), rs.getString("nazwa"), rs.getString("typ"),
                        rs.getDouble("cena"), minuty, waznosc, rs.getInt("aktywny") == 1));
            }
        }
    }

    /** Adds {@code amount} to the balance and records a {@code doladowanie} transaction atomically; returns the new balance. */
    public double topUp(int userId, BigDecimal amount, String description, String now) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE uzytkownicy SET saldo = ROUND(saldo + ?, 2) WHERE id = ?")) {
                    ps.setDouble(1, amount.doubleValue());
                    ps.setInt(2, userId);
                    if (ps.executeUpdate() != 1) throw new SQLException("Użytkownik nie istnieje: " + userId);
                }
                insertTransaction(connection, userId, "doladowanie", amount.doubleValue(), description, now);
                double saldo = balance(connection, userId).orElseThrow();
                connection.commit();
                return saldo;
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    /**
     * Buys {@code item} from the balance in one transaction: conditional debit, {@code pakiety_uzytkownika} row and a
     * {@code pakiet} transaction. Returns the new balance, or empty (nothing written) when the balance is too low.
     */
    public Optional<Double> buyPackage(int userId, PricingItem item, String now, String validUntil)
            throws SQLException {
        try (Connection connection = Database.getConnection()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement ps = connection.prepareStatement(
                        "UPDATE uzytkownicy SET saldo = ROUND(saldo - ?, 2) WHERE id = ? AND ROUND(saldo, 2) >= ?")) {
                    ps.setDouble(1, item.cena());
                    ps.setInt(2, userId);
                    ps.setDouble(3, item.cena());
                    if (ps.executeUpdate() != 1) {
                        connection.rollback();
                        return Optional.empty();
                    }
                }
                try (PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO pakiety_uzytkownika (uzytkownik_id, cennik_id, pozostale_minuty, kupiono, wazny_do) "
                                + "VALUES (?, ?, ?, ?, ?)")) {
                    ps.setInt(1, userId);
                    ps.setInt(2, item.id());
                    if (item.minuty() == null) ps.setNull(3, java.sql.Types.INTEGER);
                    else ps.setInt(3, item.minuty());
                    ps.setString(4, now);
                    ps.setString(5, validUntil);
                    ps.executeUpdate();
                }
                insertTransaction(connection, userId, "pakiet", -item.cena(), item.nazwa(), now);
                double saldo = balance(connection, userId).orElseThrow();
                connection.commit();
                return Optional.of(saldo);
            } catch (SQLException | RuntimeException e) {
                connection.rollback();
                throw e;
            }
        }
    }

    private static void insertTransaction(Connection connection, int userId, String type, double amount,
                                          String description, String now) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(
                "INSERT INTO transakcje (uzytkownik_id, typ, kwota, opis, utworzono) VALUES (?, ?, ?, ?, ?)")) {
            ps.setInt(1, userId);
            ps.setString(2, type);
            ps.setDouble(3, amount);
            ps.setString(4, description);
            ps.setString(5, now);
            ps.executeUpdate();
        }
    }

    public long countTransactions(int userId) throws SQLException {
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(
                     "SELECT COUNT(*) FROM transakcje WHERE uzytkownik_id = ?")) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    /** Newest first (ties broken by id, newest first). */
    public List<TransactionRow> transactions(int userId, long offset, int limit) throws SQLException {
        String sql = "SELECT id, typ, kwota, opis, utworzono FROM transakcje WHERE uzytkownik_id = ? "
                + "ORDER BY utworzono DESC, id DESC LIMIT ? OFFSET ?";
        List<TransactionRow> rows = new ArrayList<>();
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, limit);
            ps.setLong(3, offset);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    rows.add(new TransactionRow(rs.getInt("id"), rs.getString("typ"), rs.getDouble("kwota"),
                            rs.getString("opis"), rs.getString("utworzono")));
                }
            }
        }
        return rows;
    }
}
