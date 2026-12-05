package pk.wieik.scootify.service;

import pk.wieik.scootify.model.Geo;

import java.util.List;
import java.util.random.RandomGenerator;

/** There is no telemetry, so distance, battery use and the end point of a ride are simulated from its length. */
public final class RideSimulation {
    public static final double KM_PER_MINUTE = 0.25; // 15 km/h on average
    private static final double KM_PER_DEGREE_LAT = Math.PI * 6_371.0 / 180.0;
    private static final int ATTEMPTS = 25;

    private RideSimulation() {}

    public static double distanceKm(int minutes) {
        return minutes * KM_PER_MINUTE;
    }

    /** 1 % per 2 started minutes, at least 1 %. */
    public static int batteryDrop(int minutes) {
        return Math.max(1, (minutes + 1) / 2);
    }

    public static int batteryAfter(int battery, int minutes) {
        return Math.max(0, battery - batteryDrop(minutes));
    }

    /** The point {@code km} away from {@code [lat, lng]} on the given bearing (radians clockwise from north). */
    public static double[] offset(double lat, double lng, double km, double bearing) {
        double pLat = lat + km * Math.cos(bearing) / KM_PER_DEGREE_LAT;
        double pLng = lng + km * Math.sin(bearing) / (KM_PER_DEGREE_LAT * Math.cos(Math.toRadians(lat)));
        return new double[] {pLat, pLng};
    }

    /**
     * A random point at most {@code maxKm} from the start that lies in one of the {@code areas} ({@code [lat, lng]}
     * polygons; no areas = no restriction). Falls back to the start itself, which is always "at most" that far.
     */
    public static double[] endPoint(double lat, double lng, double maxKm, List<List<double[]>> areas,
                                    RandomGenerator random) {
        for (int i = 0; i < ATTEMPTS; i++) {
            double km = maxKm * random.nextDouble();
            double bearing = 2 * Math.PI * random.nextDouble();
            double[] p = offset(lat, lng, km, bearing);
            double pLat = p[0];
            double pLng = p[1];
            if (pLat < -90 || pLat > 90 || pLng < -180 || pLng > 180) continue;
            if (areas.isEmpty() || areas.stream().anyMatch(a -> Geo.pointInPolygon(pLat, pLng, a))) {
                return new double[] {round6(pLat), round6(pLng)};
            }
        }
        return new double[] {lat, lng};
    }

    private static double round6(double value) {
        return Math.round(value * 1e6) / 1e6;
    }
}
