package pk.wieik.scootify.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GeoTest {
    @Test
    void haversineKnownDistances() {
        assertEquals(0, Geo.haversineMeters(52.2297, 21.0122, 52.2297, 21.0122), 0.001);
        // Warsaw – Kraków is ~252 km as the crow flies
        assertEquals(252_000, Geo.haversineMeters(52.2297, 21.0122, 50.0647, 19.9450), 2_000);
        // one degree of latitude ≈ 111.2 km
        assertEquals(111_195, Geo.haversineMeters(0, 0, 1, 0), 50);
    }

    @Test
    void boundingBoxContainsTheCircle() {
        double lat = 52.2297;
        double lng = 21.0122;
        Geo.Box box = Geo.boundingBox(lat, lng, 1_000);
        // points exactly 1 km away north / east are inside
        assertTrue(box.maxLat() >= lat + 1_000 / 111_195.0 - 1e-9);
        assertTrue(box.maxLng() >= lng + 1_000 / (111_195.0 * Math.cos(Math.toRadians(lat))) - 1e-9);
        assertTrue(box.minLat() < lat && box.minLng() < lng);
    }

    @Test
    void boundingBoxNearThePoleDoesNotRestrictLongitude() {
        Geo.Box box = Geo.boundingBox(90, 10, 1_000);
        assertEquals(-180, box.minLng());
        assertEquals(180, box.maxLng());
        assertEquals(90, box.maxLat());
    }

    private static final java.util.List<double[]> SQUARE = java.util.List.of(
            new double[] {50.0, 19.0}, new double[] {50.0, 20.0}, new double[] {51.0, 20.0}, new double[] {51.0, 19.0});
    private static final java.util.List<double[]> L_SHAPE = java.util.List.of(
            new double[] {0, 0}, new double[] {0, 2}, new double[] {1, 2}, new double[] {1, 1},
            new double[] {2, 1}, new double[] {2, 0});

    @Test
    void pointInPolygonConvex() {
        assertTrue(Geo.pointInPolygon(50.5, 19.5, SQUARE));
        assertFalse(Geo.pointInPolygon(49.9, 19.5, SQUARE));
        assertFalse(Geo.pointInPolygon(50.5, 20.1, SQUARE));
        assertFalse(Geo.pointInPolygon(52, 21, SQUARE));
    }

    @Test
    void pointInPolygonConcave() {
        assertTrue(Geo.pointInPolygon(0.5, 1.5, L_SHAPE));
        assertTrue(Geo.pointInPolygon(1.5, 0.5, L_SHAPE));
        assertFalse(Geo.pointInPolygon(1.5, 1.5, L_SHAPE)); // the notch
    }

    @Test
    void pointInPolygonDegenerate() {
        assertFalse(Geo.pointInPolygon(1, 1, java.util.List.of()));
        assertFalse(Geo.pointInPolygon(1, 1, java.util.List.of(new double[] {0, 0}, new double[] {2, 2})));
    }

    @Test
    void centroidOfSquareAndDegenerateShapes() {
        double[] c = Geo.centroid(SQUARE);
        assertEquals(50.5, c[0], 1e-9);
        assertEquals(19.5, c[1], 1e-9);
        double[] line = Geo.centroid(java.util.List.of(new double[] {0, 0}, new double[] {2, 2}, new double[] {4, 4}));
        assertEquals(2, line[0], 1e-9);
        assertEquals(2, line[1], 1e-9);
        assertNull(Geo.centroid(java.util.List.of()));
    }
}
