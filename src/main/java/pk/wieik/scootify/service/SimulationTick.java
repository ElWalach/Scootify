package pk.wieik.scootify.service;

import pk.wieik.scootify.repository.SimulationRepository.FleetRow;

import java.util.ArrayList;
import java.util.List;
import java.util.random.RandomGenerator;

/**
 * One step of the fleet simulation as a pure function: from a snapshot of the fleet it plans the changes, touching
 * nothing itself. Rules (per scooter, in fleet order):
 * <ul>
 *   <li>a reservation with {@code zarezerwowana_do < now} is released ({@link ReleaseExpired}); a reservation that
 *       ends exactly now is still active, as in {@code RentalRepository};</li>
 *   <li>a scooter on an {@code aktywny} ride moves {@link #STEP_METERS} m in a random direction ({@link Move}).
 *       A paused ride ({@code wstrzymany}) stands still;</li>
 *   <li>every scooter flips its {@code online} flag with probability {@link #ONLINE_TOGGLE_CHANCE} ({@link SetOnline}).</li>
 * </ul>
 * <p>The battery is deliberately not a change. {@link RideSimulation#batteryAfter} already drains a scooter by the
 * ride's length, both when the ride is read ({@code RideService.live}) and when it ends ({@code RideService.settle}),
 * so writing a drain here would charge the battery twice. Battery and the {@code do_naladowania} status therefore only
 * change at ride end, as the spec requires.
 */
public final class SimulationTick {
    /** Distance a riding scooter covers per tick: 60 m per 15 s is about the 15 km/h of {@link RideSimulation}. */
    public static final double STEP_METERS = 60;
    /** Chance per tick that a scooter goes on or off line. */
    public static final double ONLINE_TOGGLE_CHANCE = 0.002;

    /** Releases a reservation that ran out at {@code reservedUntil}. */
    public record ReleaseExpired(int scooterId, String reservedUntil) implements Change {}

    public record Move(int scooterId, double lat, double lng) implements Change {}

    public record SetOnline(int scooterId, boolean online) implements Change {}

    public sealed interface Change permits ReleaseExpired, Move, SetOnline {}

    private SimulationTick() {}

    /**
     * Plans one tick. The same fleet, {@code now} and random sequence always give the same changes.
     *
     * @param fleet  snapshot of all scooters with the status of their running ride
     * @param now    local time in the {@code yyyy-MM-dd'T'HH:mm:ss} form used by the database
     * @param random source of all randomness
     */
    public static List<Change> plan(List<FleetRow> fleet, String now, RandomGenerator random) {
        List<Change> changes = new ArrayList<>();
        for (FleetRow scooter : fleet) {
            if (isExpired(scooter, now)) {
                changes.add(new ReleaseExpired(scooter.id(), scooter.zarezerwowanaDo()));
            }
            if ("aktywny".equals(scooter.rideStatus())) {
                double bearing = 2 * Math.PI * random.nextDouble();
                double[] p = RideSimulation.offset(scooter.szerokosc(), scooter.dlugosc(), STEP_METERS / 1000.0,
                        bearing);
                changes.add(new Move(scooter.id(), p[0], p[1]));
            }
            if (random.nextDouble() < ONLINE_TOGGLE_CHANCE) {
                changes.add(new SetOnline(scooter.id(), !scooter.online()));
            }
        }
        return changes;
    }

    /** Same comparison as {@code RentalRepository.hasActiveReservation} and {@code ScooterState.effectiveStatus}. */
    static boolean isExpired(FleetRow scooter, String now) {
        return "zarezerwowana".equals(scooter.status()) && scooter.zarezerwowanaDo() != null
                && scooter.zarezerwowanaDo().compareTo(now) < 0;
    }
}
