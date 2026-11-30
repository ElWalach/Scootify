package pk.wieik.scootify.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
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
}
