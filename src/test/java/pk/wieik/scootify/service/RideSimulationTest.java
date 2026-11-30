package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pk.wieik.scootify.model.Geo;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RideSimulationTest {
    @Test
    void distanceIsAQuarterKilometrePerMinute() {
        assertEquals(0.25, RideSimulation.distanceKm(1), 1e-9);
        assertEquals(7.5, RideSimulation.distanceKm(30), 1e-9);
    }

    @ParameterizedTest
    @CsvSource({"1,1", "2,1", "3,2", "4,2", "10,5", "11,6"})
    void batteryDropsOnePercentPerTwoStartedMinutes(int minutes, int drop) {
        assertEquals(drop, RideSimulation.batteryDrop(minutes));
    }

    @Test
    void batteryNeverGoesBelowZero() {
        assertEquals(0, RideSimulation.batteryAfter(3, 100));
        assertEquals(77, RideSimulation.batteryAfter(80, 6));
    }

    @Test
    void endPointStaysWithinTheDistanceAndTheArea() {
        List<double[]> area = List.of(new double[] {52.20, 20.95}, new double[] {52.20, 21.05},
                new double[] {52.26, 21.05}, new double[] {52.26, 20.95});
        Random random = new Random(7);
        for (int i = 0; i < 200; i++) {
            double[] p = RideSimulation.endPoint(52.23, 21.0, 2.0, List.of(area), random);
            assertTrue(Geo.haversineMeters(52.23, 21.0, p[0], p[1]) <= 2000.5);
            assertTrue(Geo.pointInPolygon(p[0], p[1], area));
        }
    }

    @Test
    void endPointFallsBackToTheStartWhenNothingFits() {
        List<double[]> faraway = List.of(new double[] {10, 10}, new double[] {10, 11}, new double[] {11, 11});
        double[] p = RideSimulation.endPoint(52.23, 21.0, 1.0, List.of(faraway), new Random(1));
        assertEquals(52.23, p[0]);
        assertEquals(21.0, p[1]);
    }
}
