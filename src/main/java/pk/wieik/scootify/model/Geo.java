package pk.wieik.scootify.model;

/** Pure geo helpers: great-circle distance and a bounding box that is guaranteed to contain a circle. */
public final class Geo {
    private static final double EARTH_RADIUS_M = 6_371_000.0;
    private static final double METERS_PER_DEGREE_LAT = Math.PI * EARTH_RADIUS_M / 180.0;

    private Geo() {}

    public record Box(double minLat, double maxLat, double minLng, double maxLng) {}

    /** Haversine distance in meters. */
    public static double haversineMeters(double lat1, double lng1, double lat2, double lng2) {
        double p1 = Math.toRadians(lat1);
        double p2 = Math.toRadians(lat2);
        double dp = p2 - p1;
        double dl = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dp / 2) * Math.sin(dp / 2)
                + Math.cos(p1) * Math.cos(p2) * Math.sin(dl / 2) * Math.sin(dl / 2);
        return 2 * EARTH_RADIUS_M * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    /**
     * Bounding box around a point for a radius in meters, used as a cheap SQL pre-filter before the exact haversine
     * check. Clamped to valid coordinates (a circle crossing the antimeridian is not wrapped).
     */
    public static Box boundingBox(double lat, double lng, double radiusMeters) {
        double dLat = radiusMeters / METERS_PER_DEGREE_LAT;
        double cos = Math.cos(Math.toRadians(lat));
        double minLat = Math.max(-90, lat - dLat);
        double maxLat = Math.min(90, lat + dLat);
        // Near the poles the longitude span explodes: do not restrict longitude at all there.
        double dLng = cos < 1e-6 ? 360 : Math.min(360, dLat / cos);
        return new Box(minLat, maxLat, Math.max(-180, lng - dLng), Math.min(180, lng + dLng));
    }
}
