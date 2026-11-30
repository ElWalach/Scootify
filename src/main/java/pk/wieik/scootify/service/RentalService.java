package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.RentalRepository;
import pk.wieik.scootify.repository.RentalRepository.Account;
import pk.wieik.scootify.repository.RentalRepository.ScooterState;
import pk.wieik.scootify.repository.RideRepository;
import pk.wieik.scootify.repository.ScooterRepository;
import pk.wieik.scootify.repository.ScooterRepository.Visibility;
import pk.wieik.scootify.service.ScooterService.Scooter;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Map;

/** Reserving a scooter and starting a ride. Each action is one JDBC transaction (see {@link #inTransaction}). */
public class RentalService {
    public static final int RESERVATION_MINUTES = 10;

    public record Reservation(Scooter hulajnoga, String zarezerwowanaDo) {}

    private final RentalRepository rentals;
    private final RideRepository rides;
    private final ScooterRepository scooters;
    private final Clock clock;

    public RentalService() {
        this(new RentalRepository(), new RideRepository(), new ScooterRepository(), Clock.system(Timestamps.ZONE));
    }

    public RentalService(RentalRepository rentals, RideRepository rides, ScooterRepository scooters, Clock clock) {
        this.rentals = rentals;
        this.rides = rides;
        this.scooters = scooters;
        this.clock = clock;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(java.time.temporal.ChronoUnit.SECONDS);
    }

    public Reservation reserve(int userId, int scooterId) throws SQLException {
        LocalDateTime now = now();
        String nowText = Timestamps.format(now);
        String until = Timestamps.format(now.plusMinutes(RESERVATION_MINUTES));
        inTransaction(c -> {
            ScooterState scooter = rentals.findScooter(c, scooterId)
                    .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono hulajnogi."));
            if (rentals.hasActiveReservation(c, userId, nowText)) {
                throw conflict("AKTYWNA_REZERWACJA", "Masz już aktywną rezerwację. Anuluj ją, aby zarezerwować inną.");
            }
            String before = scooter.effectiveStatus(nowText);
            if (!rentals.reserve(c, scooterId, userId, until, nowText)) throw unavailable();
            rentals.addScooterHistory(c, scooterId, before, "zarezerwowana", userId, "Rezerwacja do " + until, nowText);
        });
        return new Reservation(scooter(scooterId), until);
    }

    /** Releases the caller's own reservation; anything else (also someone else's) is 404. */
    public void cancelReservation(int userId, int scooterId) throws SQLException {
        String nowText = Timestamps.format(now());
        inTransaction(c -> {
            if (!rentals.release(c, scooterId, userId)) {
                throw ApiException.nieZnaleziono("Nie masz rezerwacji tej hulajnogi.");
            }
            rentals.addScooterHistory(c, scooterId, "zarezerwowana", "dostepna", userId, "Anulowanie rezerwacji",
                    nowText);
        });
    }

    public Ride rent(int userId, int scooterId) throws SQLException {
        LocalDateTime now = now();
        String nowText = Timestamps.format(now);
        int rideId = inTransaction(c -> {
            Account account = rentals.findAccount(c, userId).orElseThrow(ApiException::niezalogowany);
            if (account.zablokowany()) {
                throw conflict("KONTO_ZABLOKOWANE", "Twoje konto jest zablokowane. Skontaktuj się z nami.");
            }
            if (rides.findActiveByUser(c, userId).isPresent()) {
                throw conflict("AKTYWNY_PRZEJAZD", "Masz już trwający przejazd. Zakończ go, aby wypożyczyć kolejną.");
            }
            ScooterState scooter = rentals.findScooter(c, scooterId)
                    .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono hulajnogi."));
            String before = scooter.effectiveStatus(nowText);
            boolean mine = "zarezerwowana".equals(scooter.status()) && Integer.valueOf(userId).equals(scooter.zarezerwowanaPrzez());
            if (!"dostepna".equals(before) && !mine) throw unavailable();

            double fee = rentals.unlockFee(c);
            if (money(account.saldo()).compareTo(money(fee)) < 0 && !rentals.hasActivePackage(c, userId, nowText)) {
                throw conflict("BRAK_SRODKOW", String.format(Locale.forLanguageTag("pl-PL"),
                        "Niewystarczające środki na koncie. Wymagane: %.2f zł.", money(fee)));
            }

            // The row count decides a race for the same scooter, not the reads above.
            if (!rentals.markInUse(c, scooterId, userId, nowText)) throw unavailable();
            int id = rides.insertActive(c, userId, scooterId, nowText, scooter.szerokosc(), scooter.dlugosc());
            rentals.addScooterHistory(c, scooterId, mine ? "zarezerwowana" : before, "w_uzyciu", userId,
                    "Rozpoczęcie przejazdu #" + id, nowText);
            return id;
        });
        var row = rides.findById(rideId).orElseThrow();
        return Ride.of(row, scooter(scooterId), now);
    }

    private Scooter scooter(int id) throws SQLException {
        return scooters.findById(id, Visibility.EVERYTHING).map(ScooterService::toScooter).orElseThrow();
    }

    private static BigDecimal money(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP);
    }

    private static ApiException unavailable() {
        return conflict("NIEDOSTEPNA", "Ta hulajnoga nie jest już dostępna.");
    }

    private static ApiException conflict(String kod, String komunikat) {
        return new ApiException(409, kod, komunikat, Map.of());
    }

    // ---- transaction helper ----------------------------------------------------------------------------------

    private interface Work<T> {
        T run(Connection connection) throws SQLException;
    }

    private interface VoidWork {
        void run(Connection connection) throws SQLException;
    }

    private void inTransaction(VoidWork work) throws SQLException {
        inTransaction(c -> {
            work.run(c);
            return null;
        });
    }

    /**
     * Runs {@code work} in one transaction that takes the write lock up front ({@code BEGIN IMMEDIATE}): competing
     * rent/reserve calls queue on SQLite's busy timeout instead of failing on a read→write lock upgrade.
     */
    private <T> T inTransaction(Work<T> work) throws SQLException {
        try (Connection connection = Database.getConnection()) {
            try (Statement st = connection.createStatement()) {
                st.execute("BEGIN IMMEDIATE");
            }
            try {
                T result = work.run(connection);
                try (Statement st = connection.createStatement()) {
                    st.execute("COMMIT");
                }
                return result;
            } catch (Throwable t) {
                try (Statement st = connection.createStatement()) {
                    st.execute("ROLLBACK");
                } catch (SQLException rollbackFailure) {
                    t.addSuppressed(rollbackFailure);
                }
                throw t;
            }
        }
    }
}
