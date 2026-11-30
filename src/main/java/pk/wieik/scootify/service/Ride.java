package pk.wieik.scootify.service;

import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.RideRepository.RideRow;
import pk.wieik.scootify.service.ScooterService.Scooter;

import java.time.Duration;
import java.time.LocalDateTime;

/**
 * API representation of a ride; {@code koniec} is null until the ride ends. {@code kosztBiezacy} is only filled for a
 * running ride that is read through {@code /api/rides} (the price if it ended now, without the out-of-zone fee).
 */
public record Ride(int id, Scooter hulajnoga, String status, String rozpoczecie, String zakonczenie, long czasSek,
                   double dystansKm, double koszt, Double kosztBiezacy, double oplataDodatkowa, Point start,
                   Point koniec) {
    public record Point(double szerokosc, double dlugosc) {}

    /** {@code czasSek} runs up to {@code now} for a ride that has not ended. */
    static Ride of(RideRow row, Scooter scooter, LocalDateTime now) {
        LocalDateTime from = Timestamps.parse(row.rozpoczecie());
        LocalDateTime to = row.zakonczenie() == null ? now : Timestamps.parse(row.zakonczenie());
        long seconds = Math.max(0, Duration.between(from, to).getSeconds());
        Point end = row.koniecSzer() == null || row.koniecDl() == null ? null
                : new Point(row.koniecSzer(), row.koniecDl());
        return new Ride(row.id(), scooter, row.status(), row.rozpoczecie(), row.zakonczenie(), seconds,
                row.dystansKm(), row.koszt(), null, row.oplataDodatkowa(), new Point(row.startSzer(), row.startDl()), end);
    }

    /** The running ride with simulated distance and battery and the price so far. */
    Ride live(Scooter scooterNow, double distanceKm, double costNow) {
        return new Ride(id, scooterNow, status, rozpoczecie, zakonczenie, czasSek, distanceKm, koszt, costNow,
                oplataDodatkowa, start, koniec);
    }
}
