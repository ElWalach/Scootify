package pk.wieik.scootify.repository;

import java.util.List;

/**
 * Validated catalog search criteria (all filters optional, {@code null}/empty = not set). Built by the API layer; the
 * repository trusts it and only ever binds the values as SQL parameters.
 *
 * @param prefiksKodu case-insensitive prefix of {@code kod_qr}
 * @param lat         reference point (with {@code lng}); enables {@code odleglosc} and {@link Sort#ODLEGLOSC}
 * @param promien     radius in meters around the reference point; {@code null} = no radius filter
 */
public record ScooterQuery(List<String> statusy, Integer bateriaOd, Integer bateriaDo, Integer strefaId,
                           Integer modelId, String prefiksKodu, Double lat, Double lng, Integer promien,
                           Double minLat, Double maxLat, Double minLng, Double maxLng,
                           Sort sort, int strona, int liczba) {

    public enum Sort { ID, BATERIA, BATERIA_MALEJACO, KOD_QR, ODLEGLOSC }

    public ScooterQuery {
        statusy = statusy == null ? List.of() : List.copyOf(statusy);
    }

    public boolean hasPoint() {
        return lat != null && lng != null;
    }

    public boolean hasBox() {
        return minLat != null && maxLat != null && minLng != null && maxLng != null;
    }

    public long offset() {
        return (long) (strona - 1) * liczba;
    }
}
