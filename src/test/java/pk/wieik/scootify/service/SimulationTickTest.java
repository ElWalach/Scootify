package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.repository.SimulationRepository.FleetRow;
import pk.wieik.scootify.service.SimulationTick.Change;
import pk.wieik.scootify.service.SimulationTick.Move;
import pk.wieik.scootify.service.SimulationTick.ReleaseExpired;
import pk.wieik.scootify.service.SimulationTick.SetOnline;

import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The planning rules of {@link SimulationTick}: pure, so every test uses a fixed fleet, time and seed. */
class SimulationTickTest {
    private static final String NOW = "2026-06-01T12:00:00";
    private static final double LAT = 52.23;
    private static final double LNG = 21.01;

    private static FleetRow reserved(int id, String until) {
        return new FleetRow(id, "zarezerwowana", 7, until, LAT, LNG, true, null);
    }

    private static FleetRow scooter(int id, String status, String rideStatus, boolean online) {
        return new FleetRow(id, status, null, null, LAT, LNG, online, rideStatus);
    }

    private static <T extends Change> List<T> ofType(List<Change> changes, Class<T> type) {
        return changes.stream().filter(type::isInstance).map(type::cast).toList();
    }

    @Test
    void reservationThatRanOutIsReleasedAndOneEndingNowIsKept() {
        List<FleetRow> fleet = List.of(
                reserved(1, "2026-06-01T11:59:59"),
                reserved(2, NOW),
                reserved(3, "2026-06-01T12:10:00"),
                scooter(4, "dostepna", null, true));

        List<ReleaseExpired> released = ofType(SimulationTick.plan(fleet, NOW, new Random(1)), ReleaseExpired.class);

        assertEquals(List.of(new ReleaseExpired(1, "2026-06-01T11:59:59")), released);
    }

    @Test
    void aRidingScooterMovesSixtyMetresPerTickInARandomDirection() {
        List<FleetRow> fleet = List.of(scooter(1, "w_uzyciu", "aktywny", true));
        Random random = new Random(3);
        Set<String> destinations = new HashSet<>();

        for (int tick = 0; tick < 200; tick++) {
            List<Change> changes = SimulationTick.plan(fleet, NOW, random);
            Move move = ofType(changes, Move.class).get(0);
            assertEquals(SimulationTick.STEP_METERS, Geo.haversineMeters(LAT, LNG, move.lat(), move.lng()), 0.5);
            destinations.add(move.lat() + "," + move.lng());
        }

        assertTrue(destinations.size() > 150, "the walk should spread over many directions");
    }

    @Test
    void aRidingScooterOnlyMovesOrGoesOnOrOffLineNeverChangesStatusOrBattery() {
        List<FleetRow> fleet = List.of(scooter(1, "w_uzyciu", "aktywny", true));

        for (int tick = 0; tick < 1_000; tick++) {
            for (Change change : SimulationTick.plan(fleet, NOW, new Random(tick))) {
                assertTrue(change instanceof Move || change instanceof SetOnline, change.toString());
            }
        }
    }

    @Test
    void aPausedRideAndIdleScootersStandStill() {
        List<FleetRow> fleet = List.of(
                scooter(1, "w_uzyciu", "wstrzymany", true),
                scooter(2, "dostepna", null, true),
                scooter(3, "do_naladowania", null, true));

        for (int tick = 0; tick < 500; tick++) {
            assertTrue(ofType(SimulationTick.plan(fleet, NOW, new Random(tick)), Move.class).isEmpty());
        }
    }

    @Test
    void onlineFlagTogglesAboutOnceEvery500Ticks() {
        List<FleetRow> fleet = List.of(scooter(1, "dostepna", null, true));
        Random random = new Random(42);
        int toggles = 0;

        for (int tick = 0; tick < 100_000; tick++) {
            List<SetOnline> changed = ofType(SimulationTick.plan(fleet, NOW, random), SetOnline.class);
            if (!changed.isEmpty()) {
                assertEquals(new SetOnline(1, false), changed.get(0)); // flips the state it was read with
                toggles++;
            }
        }

        assertTrue(toggles > 150 && toggles < 250, "expected about 200 toggles, got " + toggles);
    }

    @Test
    void theSameSeedAndSnapshotGiveTheSameChanges() {
        List<FleetRow> fleet = List.of(
                reserved(1, "2026-06-01T11:00:00"),
                scooter(2, "w_uzyciu", "aktywny", false),
                scooter(3, "dostepna", null, true));

        assertEquals(SimulationTick.plan(fleet, NOW, new Random(11)), SimulationTick.plan(fleet, NOW, new Random(11)));
    }

    @Test
    void anEmptyFleetPlansNothing() {
        assertTrue(SimulationTick.plan(List.of(), NOW, new Random(1)).isEmpty());
    }
}
