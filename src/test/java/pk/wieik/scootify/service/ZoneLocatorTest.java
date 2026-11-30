package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.repository.ZoneRepository.ZoneRow;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class ZoneLocatorTest {
    private static List<double[]> square(double lat, double lng, double half) {
        return List.of(new double[] {lat - half, lng - half}, new double[] {lat - half, lng + half},
                new double[] {lat + half, lng + half}, new double[] {lat + half, lng - half});
    }

    private final ZoneLocator locator = new ZoneLocator(List.of(
            new ZoneRow(1, "Duża", "parkowanie", square(50.0, 20.0, 0.10), 0),
            new ZoneRow(2, "Mała", "parkowanie", square(50.0, 20.05, 0.01), 0), // inside "Duża"
            new ZoneRow(3, "Popyt", "popyt", square(60.0, 30.0, 1), 0),
            new ZoneRow(4, "Bez wielokąta", "parkowanie", List.of(), 0)));

    @Test
    void picksTheContainingZoneWithTheNearestCentroid() {
        assertEquals("Duża", locator.nameFor(50.0, 19.95));
        assertEquals("Mała", locator.nameFor(50.0, 20.05)); // overlap: Mała's centroid is nearer
    }

    @Test
    void outsideEveryParkingPolygonIsPozaStrefa() {
        assertEquals("Poza strefą", locator.nameFor(52.0, 21.0));
        assertEquals("Poza strefą", locator.nameFor(60.0, 30.0)); // only a non-parking zone contains it
    }

    @Test
    void unknownCoordinatesGiveNull() {
        assertNull(locator.nameFor(null, 20.0));
        assertNull(locator.nameFor(50.0, null));
    }
}
