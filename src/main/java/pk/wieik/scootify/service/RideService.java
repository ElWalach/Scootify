package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.db.Database;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.RentalRepository;
import pk.wieik.scootify.repository.RideRepository;
import pk.wieik.scootify.repository.RideRepository.RideRow;
import pk.wieik.scootify.repository.RideSettlementRepository;
import pk.wieik.scootify.repository.RideSettlementRepository.MinuteTariff;
import pk.wieik.scootify.repository.RideSettlementRepository.PackageBucket;
import pk.wieik.scootify.repository.RideSettlementRepository.ScooterRow;
import pk.wieik.scootify.repository.ScooterRepository;
import pk.wieik.scootify.repository.ScooterRepository.Visibility;
import pk.wieik.scootify.repository.ZoneRepository;
import pk.wieik.scootify.repository.ZoneRepository.ZoneRow;
import pk.wieik.scootify.service.PricingCalculator.Breakdown;
import pk.wieik.scootify.service.PricingCalculator.Entitlements;
import pk.wieik.scootify.service.PricingCalculator.Tariff;
import pk.wieik.scootify.service.ScooterService.Scooter;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.random.RandomGenerator;

/**
 * The running ride: live values, pause/resume and the end-of-ride settlement. A paused ride is billed exactly like a
 * running one. Ending is one transaction ({@link Tx}); reads for the live view take no write lock.
 */
public class RideService {
    /** The balance may not drop below this; a ride that would push it lower ends as {@code nieoplacony}. */
    static final BigDecimal DEBT_LIMIT = new BigDecimal("-50.00");
    static final int LOW_BATTERY = 20;

    public record EndRequest(Double szerokosc, Double dlugosc) {}

    /** {@code zPakietu} = minutes covered by a package or the subscription's daily allowance. */
    public record Rozliczenie(double odblokowanie, int minuty, double stawka, int zPakietu, double rabat,
                              double oplataDodatkowa, double razem) {}

    public record RideSummary(Ride przejazd, Rozliczenie rozliczenie, double saldoPo, boolean pozaStrefa) {}

    private record Held(Entitlements entitlements, List<PackageBucket> packages) {}

    private final RideRepository rides;
    private final RideSettlementRepository settlement;
    private final RentalRepository rentals;
    private final ScooterRepository scooters;
    private final ZoneRepository zones;
    private final Clock clock;
    private final RandomGenerator random;
    private final TaskGenerator tasks = new TaskGenerator();

    public RideService() {
        this(new RideRepository(), new RideSettlementRepository(), new RentalRepository(), new ScooterRepository(),
                new ZoneRepository(), Clock.system(Timestamps.ZONE), RandomGenerator.getDefault());
    }

    public RideService(RideRepository rides, RideSettlementRepository settlement, RentalRepository rentals,
                       ScooterRepository scooters, ZoneRepository zones, Clock clock, RandomGenerator random) {
        this.rides = rides;
        this.settlement = settlement;
        this.rentals = rentals;
        this.scooters = scooters;
        this.zones = zones;
        this.clock = clock;
        this.random = random;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
    }

    // ---- reading -----------------------------------------------------------------------------------------------

    /** The caller's {@code aktywny}/{@code wstrzymany} ride with live time, cost, distance and battery. */
    public Optional<Ride> active(int userId) throws SQLException {
        try (Connection c = Database.getConnection()) {
            Optional<RideRow> row = rides.findActiveByUser(c, userId);
            return row.isPresent() ? Optional.of(live(c, row.get())) : Optional.empty();
        }
    }

    private Ride live(Connection c, RideRow row) throws SQLException {
        LocalDateTime now = now();
        long seconds = secondsBetween(row.rozpoczecie(), now);
        int minutes = PricingCalculator.billableMinutes(seconds);
        Breakdown price = PricingCalculator.calculate(seconds, tariff(c), held(c, row.uzytkownikId(), now).entitlements(),
                false);
        Scooter scooter = scooter(row.hulajnogaId());
        int battery = RideSimulation.batteryAfter(scooter.bateria(), minutes);
        Scooter simulated = new Scooter(scooter.id(), scooter.kodQr(), scooter.status(), battery, scooter.szerokosc(),
                scooter.dlugosc(), scooter.bateria() == 0 ? 0 : Math.round(scooter.zasiegKm() * battery * 10.0
                / scooter.bateria()) / 10.0, scooter.model(), scooter.strefa(), scooter.odleglosc());
        return Ride.of(row, simulated, now).live(simulated, RideSimulation.distanceKm(minutes),
                price.przejazd().doubleValue());
    }

    // ---- pause / resume ----------------------------------------------------------------------------------------

    public Ride pause(int userId, int rideId) throws SQLException {
        return transition(userId, rideId, "aktywny", "wstrzymany", "Przejazd jest już wstrzymany.");
    }

    public Ride resume(int userId, int rideId) throws SQLException {
        return transition(userId, rideId, "wstrzymany", "aktywny", "Przejazd nie jest wstrzymany.");
    }

    private Ride transition(int userId, int rideId, String from, String to, String wrongState) throws SQLException {
        Tx.run(c -> {
            RideRow ride = ownRunningRide(c, userId, rideId, wrongState, from);
            if (!rides.changeStatus(c, ride.id(), from, to)) throw ApiException.konflikt(wrongState);
        });
        try (Connection c = Database.getConnection()) {
            return live(c, rides.findById(c, rideId).orElseThrow());
        }
    }

    /** 404 unknown, 403 somebody else's, 409 already finished or not in the {@code required} state. */
    private RideRow ownRunningRide(Connection c, int userId, int rideId, String wrongState, String required)
            throws SQLException {
        RideRow ride = rides.findById(c, rideId).orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono przejazdu."));
        if (ride.uzytkownikId() != userId) throw ApiException.brakUprawnien("To nie jest Twój przejazd.");
        if (!isRunning(ride)) throw ApiException.konflikt("Ten przejazd został już zakończony.");
        if (required != null && !required.equals(ride.status())) throw ApiException.konflikt(wrongState);
        return ride;
    }

    private static boolean isRunning(RideRow ride) {
        return ride.status().equals("aktywny") || ride.status().equals("wstrzymany");
    }

    // ---- ending ------------------------------------------------------------------------------------------------

    public RideSummary end(int userId, int rideId, EndRequest request) throws SQLException {
        Double lat = request == null ? null : request.szerokosc();
        Double lng = request == null ? null : request.dlugosc();
        validatePoint(lat, lng);
        List<ZoneRow> allZones = zones.find(null); // read before the write lock is taken

        Settled settled = Tx.run(c -> {
            return settle(c, userId, rideId, lat, lng, allZones);
        });
        RideRow row = rides.findById(rideId).orElseThrow();
        Ride ride = Ride.of(row, scooter(row.hulajnogaId()), now());
        Breakdown b = settled.breakdown();
        Rozliczenie bill = new Rozliczenie(b.odblokowanie().doubleValue(), b.minuty(), b.stawka().doubleValue(),
                b.zAbonamentu() + b.zPakietu(), b.rabat().doubleValue(), b.oplataDodatkowa().doubleValue(),
                b.razem().doubleValue());
        return new RideSummary(ride, bill, settled.saldoPo(), settled.outOfZone());
    }

    private record Settled(Breakdown breakdown, double saldoPo, boolean outOfZone) {}

    private Settled settle(Connection c, int userId, int rideId, Double givenLat, Double givenLng,
                           List<ZoneRow> allZones) throws SQLException {
        RideRow ride = ownRunningRide(c, userId, rideId, null, null);
        ScooterRow scooter = settlement.findScooter(c, ride.hulajnogaId()).orElseThrow();
        LocalDateTime now = now();
        String nowText = Timestamps.format(now);
        long seconds = secondsBetween(ride.rozpoczecie(), now);
        int minutes = PricingCalculator.billableMinutes(seconds);

        // Where it ends: the client's point or a simulated one inside the operating area.
        double lat;
        double lng;
        if (givenLat != null) {
            lat = givenLat;
            lng = givenLng;
        } else {
            List<List<double[]>> areas = allZones.stream().filter(z -> z.typ().equals("obszar"))
                    .map(ZoneRow::wielokat).filter(p -> p.size() >= 3).toList();
            double[] end = RideSimulation.endPoint(ride.startSzer(), ride.startDl(), RideSimulation.distanceKm(minutes),
                    areas, random);
            lat = end[0];
            lng = end[1];
        }
        Integer zoneId = parkingZone(allZones, lat, lng);
        boolean outOfZone = zoneId == null;

        Held held = held(c, userId, now);
        Breakdown b = PricingCalculator.calculate(seconds, tariff(c), held.entitlements(), outOfZone);

        BigDecimal balanceBefore = BigDecimal.valueOf(settlement.balance(c, userId));
        boolean unpaid = balanceBefore.subtract(b.razem()).compareTo(DEBT_LIMIT) < 0;
        Integer packageId = consumePackages(c, held.packages(), b.zPakietu());
        int battery = RideSimulation.batteryAfter(scooter.bateria(), minutes);
        boolean finished = rides.finish(c, rideId, unpaid ? "nieoplacony" : "zakonczony", nowText,
                RideSimulation.distanceKm(minutes), b.przejazd().doubleValue(), b.oplataDodatkowa().doubleValue(), lat,
                lng, packageId);
        if (!finished) throw ApiException.konflikt("Ten przejazd został już zakończony.");

        settlement.debit(c, userId, b.razem().doubleValue());
        settlement.addTransaction(c, userId, "przejazd", b.przejazd().negate().doubleValue(), rideId,
                "Przejazd #" + rideId + " (" + minutes + " min)", nowText);
        if (outOfZone) {
            settlement.addTransaction(c, userId, "kara", b.oplataDodatkowa().negate().doubleValue(), rideId,
                    "Opłata za pozostawienie hulajnogi poza strefą (przejazd #" + rideId + ")", nowText);
        }
        double saldoPo = Money.round(settlement.balance(c, userId));

        String status = battery < LOW_BATTERY ? "do_naladowania" : "dostepna";
        settlement.park(c, scooter.id(), status, battery, lat, lng, zoneId, nowText);
        if (scooter.status().equals("w_uzyciu")) {
            rentals.addScooterHistory(c, scooter.id(), "w_uzyciu", status, userId, "Zakończenie przejazdu #" + rideId,
                    nowText);
        }
        tasks.openBatteryTaskIfLow(c, scooter.id(), battery,
                "Niski poziom baterii (" + battery + "%) po przejeździe #" + rideId, nowText);
        tasks.generate(c, nowText);
        return new Settled(b, saldoPo, outOfZone);
    }

    /** Takes {@code minutes} from the packages in order; returns the first package used (for {@code pakiet_id}). */
    private Integer consumePackages(Connection c, List<PackageBucket> packages, int minutes) throws SQLException {
        Integer first = null;
        int left = minutes;
        for (PackageBucket p : packages) {
            if (left == 0) break;
            int take = p.pozostaleMinuty() == null ? left : Math.min(left, p.pozostaleMinuty());
            if (p.pozostaleMinuty() != null) settlement.consumePackageMinutes(c, p.id(), take);
            if (first == null) first = p.id();
            left -= take;
        }
        return first;
    }

    private static void validatePoint(Double lat, Double lng) {
        if (lat == null && lng == null) return;
        if (lat == null || lng == null || lat.isNaN() || lng.isNaN() || lat < -90 || lat > 90 || lng < -180
                || lng > 180) {
            throw ApiException.walidacja("Nieprawidłowa lokalizacja zakończenia przejazdu.", Map.of(
                    "szerokosc", "Podaj szerokość z zakresu od -90 do 90 oraz długość z zakresu od -180 do 180."));
        }
    }

    /** Id of a parking zone that contains the point, null when it is in none. */
    private static Integer parkingZone(List<ZoneRow> zones, double lat, double lng) {
        for (ZoneRow z : zones) {
            if (z.typ().equals("parkowanie") && Geo.pointInPolygon(lat, lng, z.wielokat())) return z.id();
        }
        return null;
    }

    // ---- what the user pays with -------------------------------------------------------------------------------

    private Tariff tariff(Connection c) throws SQLException {
        MinuteTariff t = settlement.minuteTariff(c);
        return new Tariff(BigDecimal.valueOf(t.odblokowanie()), BigDecimal.valueOf(t.stawka()));
    }

    /** Package minutes left plus, for a subscriber, today's free minutes not used by earlier rides. */
    private Held held(Connection c, int userId, LocalDateTime now) throws SQLException {
        String nowText = Timestamps.format(now);
        List<PackageBucket> packages = settlement.activePackages(c, userId, nowText);
        long packageMinutes = 0;
        for (PackageBucket p : packages) {
            packageMinutes += p.pozostaleMinuty() == null ? PricingCalculator.UNLIMITED : p.pozostaleMinuty();
        }
        Optional<String> since = settlement.subscriptionSince(c, userId, nowText);
        int freeLeft = 0;
        if (since.isPresent()) {
            LocalDateTime dayStart = now.toLocalDate().atStartOfDay();
            String from = Timestamps.format(dayStart);
            if (since.get().compareTo(from) > 0) from = since.get(); // rides before the purchase were not free
            int used = 0;
            for (String[] ride : settlement.endedRides(c, userId, from, Timestamps.format(dayStart.plusDays(1)))) {
                used += PricingCalculator.billableMinutes(
                        Duration.between(Timestamps.parse(ride[0]), Timestamps.parse(ride[1])).getSeconds());
            }
            freeLeft = Math.max(0, PricingCalculator.SUBSCRIPTION_FREE_MINUTES_PER_DAY - used);
        }
        int minutes = (int) Math.min(PricingCalculator.UNLIMITED, packageMinutes);
        return new Held(new Entitlements(minutes, since.isPresent(), freeLeft), new ArrayList<>(packages));
    }

    private long secondsBetween(String start, LocalDateTime now) {
        return Math.max(0, Duration.between(Timestamps.parse(start), now).getSeconds());
    }

    private Scooter scooter(int id) throws SQLException {
        return scooters.findById(id, Visibility.EVERYTHING).map(ScooterService::toScooter).orElseThrow();
    }
}
