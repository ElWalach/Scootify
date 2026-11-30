package pk.wieik.scootify.service;

import pk.wieik.scootify.model.Geo;
import pk.wieik.scootify.repository.ZoneRepository.ZoneRow;

import java.util.ArrayList;
import java.util.List;

/** Names the parking zone a coordinate belongs to ("Poza strefą" when it is in none). */
public class ZoneLocator {
    public static final String OUTSIDE = "Poza strefą";

    private record Candidate(String name, List<double[]> polygon, double[] centroid) {}

    private final List<Candidate> parking = new ArrayList<>();

    public ZoneLocator(List<ZoneRow> zones) {
        for (ZoneRow zone : zones) {
            if (!"parkowanie".equals(zone.typ())) continue;
            double[] centroid = Geo.centroid(zone.wielokat());
            if (centroid != null && zone.wielokat().size() >= 3) {
                parking.add(new Candidate(zone.nazwa(), zone.wielokat(), centroid));
            }
        }
    }

    /**
     * Among the parking polygons that contain the point, the one whose centroid is nearest (haversine); null for
     * unknown coordinates, {@link #OUTSIDE} when no parking polygon contains the point.
     */
    public String nameFor(Double lat, Double lng) {
        if (lat == null || lng == null) return null;
        String best = OUTSIDE;
        double bestDistance = Double.MAX_VALUE;
        for (Candidate c : parking) {
            if (!Geo.pointInPolygon(lat, lng, c.polygon())) continue;
            double distance = Geo.haversineMeters(lat, lng, c.centroid()[0], c.centroid()[1]);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = c.name();
            }
        }
        return best;
    }
}
