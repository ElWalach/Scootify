package pk.wieik.scootify.api;

import pk.wieik.scootify.repository.ScooterQuery;
import pk.wieik.scootify.repository.ScooterQuery.Sort;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Parses and validates the query string of {@code GET /api/scooters}; any problem → 400 WALIDACJA with {@code pola}. */
final class ScooterQueryParser {
    static final Set<String> STATUSES =
            Set.of("dostepna", "zarezerwowana", "w_uzyciu", "do_naladowania", "w_serwisie");
    static final int MAX_CODE_PREFIX = 50;
    static final int MAX_RADIUS_M = 100_000;

    private final Map<String, String[]> params;
    private final Map<String, String> errors = new LinkedHashMap<>();

    private ScooterQueryParser(Map<String, String[]> params) {
        this.params = params;
    }

    static ScooterQuery parse(Map<String, String[]> params) {
        return new ScooterQueryParser(params).build();
    }

    private ScooterQuery build() {
        List<String> statuses = statuses();
        Integer od = optInt("bateriaOd", 0, 100);
        Integer doo = optInt("bateriaDo", 0, 100);
        if (od != null && doo != null && od > doo) errors.put("bateriaOd", "Wartość nie może być większa niż bateriaDo.");
        Integer strefa = optInt("strefa", 1, Integer.MAX_VALUE);
        Integer model = optInt("model", 1, Integer.MAX_VALUE);
        String q = first("q");
        if (q != null && q.length() > MAX_CODE_PREFIX) {
            errors.put("q", "Maksymalnie " + MAX_CODE_PREFIX + " znaków.");
        }

        Double lat = optDouble("lat", -90, 90);
        Double lng = optDouble("lng", -180, 180);
        Integer promien = optInt("promien", 1, MAX_RADIUS_M);
        if ((lat == null) != (lng == null) && !errors.containsKey("lat") && !errors.containsKey("lng")) {
            errors.put(lat == null ? "lat" : "lng", "Parametry lat i lng podaje się razem.");
        }
        if (promien != null && lat == null && !errors.containsKey("lat")) {
            errors.put("promien", "Promień wymaga parametrów lat i lng.");
        }

        Double minLat = optDouble("minLat", -90, 90);
        Double maxLat = optDouble("maxLat", -90, 90);
        Double minLng = optDouble("minLng", -180, 180);
        Double maxLng = optDouble("maxLng", -180, 180);
        int boxParts = count(minLat, maxLat, minLng, maxLng);
        if (boxParts > 0 && boxParts < 4 && !hasBoxError()) {
            errors.put("minLat", "Ramka wymaga minLat, maxLat, minLng i maxLng.");
        } else if (boxParts == 4 && (minLat > maxLat || minLng > maxLng)) {
            errors.put("minLat", "Wartości min nie mogą być większe niż max.");
        }

        Sort sort = sort(lat != null && lng != null);

        PageRequest page = new PageRequest(1, PageRequest.DEFAULT_SIZE);
        try {
            page = PageRequest.parse(first("strona"), first("liczba"));
        } catch (ApiException e) {
            errors.putAll(e.pola());
        }

        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe parametry zapytania.", errors);
        return new ScooterQuery(statuses, od, doo, strefa, model, q, lat, lng, promien,
                minLat, maxLat, minLng, maxLng, sort, page.strona(), page.liczba());
    }

    private List<String> statuses() {
        Set<String> result = new LinkedHashSet<>();
        String[] raw = params.get("status");
        if (raw == null) return List.of();
        for (String value : raw) {
            for (String token : value.split(",")) {
                String status = token.trim();
                if (status.isEmpty()) continue;
                if (!STATUSES.contains(status)) {
                    errors.put("status", "Nieznany status „" + status + "”. Dozwolone: "
                            + String.join(", ", new java.util.TreeSet<>(STATUSES)) + ".");
                    return List.of();
                }
                result.add(status);
            }
        }
        return new ArrayList<>(result);
    }

    private Sort sort(boolean hasPoint) {
        String raw = first("sort");
        if (raw == null) return Sort.ID;
        Sort sort = switch (raw) {
            case "id" -> Sort.ID;
            case "bateria" -> Sort.BATERIA;
            case "-bateria" -> Sort.BATERIA_MALEJACO;
            case "kodQr" -> Sort.KOD_QR;
            case "odleglosc" -> Sort.ODLEGLOSC;
            default -> null;
        };
        if (sort == null) {
            errors.put("sort", "Dozwolone wartości: id, bateria, -bateria, kodQr, odleglosc.");
            return Sort.ID;
        }
        if (sort == Sort.ODLEGLOSC && !hasPoint) {
            errors.put("sort", "Sortowanie po odległości wymaga parametrów lat i lng.");
            return Sort.ID;
        }
        return sort;
    }

    private boolean hasBoxError() {
        return errors.containsKey("minLat") || errors.containsKey("maxLat")
                || errors.containsKey("minLng") || errors.containsKey("maxLng");
    }

    private static int count(Object... values) {
        int n = 0;
        for (Object v : values) if (v != null) n++;
        return n;
    }

    /** First non-blank value of a parameter, trimmed; {@code null} when absent or blank. */
    private String first(String name) {
        String[] values = params.get(name);
        if (values == null || values.length == 0 || values[0] == null || values[0].isBlank()) return null;
        return values[0].trim();
    }

    private Integer optInt(String name, int min, int max) {
        String raw = first(name);
        if (raw == null) return null;
        try {
            return ApiServlet.parseInt(name, raw, min, max, 0);
        } catch (ApiException e) {
            errors.putAll(e.pola());
            return null;
        }
    }

    private Double optDouble(String name, double min, double max) {
        String raw = first(name);
        if (raw == null) return null;
        try {
            double value = Double.parseDouble(raw);
            if (Double.isFinite(value) && value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
            // falls through to the validation error
        }
        errors.put(name, "Wartość musi być liczbą od " + trim(min) + " do " + trim(max) + ".");
        return null;
    }

    private static String trim(double v) {
        return String.valueOf((long) v);
    }
}
