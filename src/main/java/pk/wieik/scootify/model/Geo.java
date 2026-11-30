package pk.wieik.scootify.model;

import java.util.List;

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

    /**
     * Ray-casting point-in-polygon test. {@code polygon} is a list of {@code [lat, lng]} vertices (open ring: the
     * last vertex connects back to the first). Points exactly on an edge may fall on either side; a polygon with
     * fewer than 3 vertices contains nothing. Uses planar geometry, which is exact enough for city-sized zones.
     */
    public static boolean pointInPolygon(double lat, double lng, List<double[]> polygon) {
        int n = polygon.size();
        if (n < 3) return false;
        boolean inside = false;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double latI = polygon.get(i)[0];
            double lngI = polygon.get(i)[1];
            double latJ = polygon.get(j)[0];
            double lngJ = polygon.get(j)[1];
            if ((lngI > lng) != (lngJ > lng)
                    && lat < (latJ - latI) * (lng - lngI) / (lngJ - lngI) + latI) {
                inside = !inside;
            }
        }
        return inside;
    }

    /**
     * Area-weighted centroid {@code [lat, lng]} of a polygon of {@code [lat, lng]} vertices; falls back to the vertex
     * average for degenerate (zero-area) polygons. Returns null for an empty polygon.
     */
    public static double[] centroid(List<double[]> polygon) {
        int n = polygon.size();
        if (n == 0) return null;
        double area2 = 0;
        double cLat = 0;
        double cLng = 0;
        for (int i = 0, j = n - 1; i < n; j = i++) {
            double cross = polygon.get(j)[1] * polygon.get(i)[0] - polygon.get(i)[1] * polygon.get(j)[0];
            area2 += cross;
            cLat += (polygon.get(j)[0] + polygon.get(i)[0]) * cross;
            cLng += (polygon.get(j)[1] + polygon.get(i)[1]) * cross;
        }
        if (Math.abs(area2) < 1e-12) {
            double sumLat = 0;
            double sumLng = 0;
            for (double[] p : polygon) {
                sumLat += p[0];
                sumLng += p[1];
            }
            return new double[] {sumLat / n, sumLng / n};
        }
        return new double[] {cLat / (3 * area2), cLng / (3 * area2)};
    }
}
