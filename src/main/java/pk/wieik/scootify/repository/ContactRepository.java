package pk.wieik.scootify.repository;

import pk.wieik.scootify.db.Database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

public class ContactRepository {
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");

    /** Stores a contact message and returns its id. */
    public int create(String imie, String email, String wiadomosc) throws SQLException {
        String sql = "INSERT INTO wiadomosci_kontaktowe (imie, email, wiadomosc, utworzono) VALUES (?, ?, ?, ?)";
        try (Connection connection = Database.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, imie);
            ps.setString(2, email);
            ps.setString(3, wiadomosc);
            ps.setString(4, LocalDateTime.now(ZONE).format(TIMESTAMP));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("Brak wygenerowanego id wiadomości.");
                return keys.getInt(1);
            }
        }
    }
}
