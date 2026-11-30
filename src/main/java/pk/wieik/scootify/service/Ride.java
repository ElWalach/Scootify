package pk.wieik.scootify.service;

import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.RideRepository.RideRow;
import pk.wieik.scootify.service.ScooterService.Scooter;

import java.time.Duration;
import java.time.LocalDateTime;

/** API representation of a ride; {@code koniec} is null until the ride ends. */
public record Ride(int id, Scooter hulajnoga, String status, String rozpoczecie, String zakonczenie, long czasSek,
                   double dystansKm, double koszt, double oplataDodatkowa, Point start, Point koniec) {
    public record Point(double szerokosc, double dlugosc) {}

    /** {@code czasSek} runs up to {@code now} for a ride that has not ended. */
    static Ride of(RideRow row, Scooter scooter, LocalDateTime now) {
        LocalDateTime from = Timestamps.parse(row.rozpoczecie());
        LocalDateTime to = row.zakonczenie() == null ? now : Timestamps.parse(row.zakonczenie());
        long seconds = Math.max(0, Duration.between(from, to).getSeconds());
        Point end = row.koniecSzer() == null || row.koniecDl() == null ? null
                : new Point(row.koniecSzer(), row.koniecDl());
        return new Ride(row.id(), scooter, row.status(), row.rozpoczecie(), row.zakonczenie(), seconds,
                row.dystansKm(), row.koszt(), row.oplataDodatkowa(), new Point(row.startSzer(), row.startDl()), end);
    }
}
