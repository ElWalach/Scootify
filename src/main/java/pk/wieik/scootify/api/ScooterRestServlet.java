package pk.wieik.scootify.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.ScooterApiRepository;
import pk.wieik.scootify.repository.ScooterApiRepository.Hulajnoga;
import pk.wieik.scootify.repository.ScooterApiRepository.HulajnogaInput;

import java.io.IOException;
import java.math.BigDecimal;
import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * {@code /api/hulajnogi} – the REST example from the course (BooksApiServlet) for scooters. Public list and detail;
 * POST and PUT need a serwisant or administrator session. The body is checked key by key (exactly the six input
 * fields) so that a wrong key or type gets a 400 with the field named in {@code pola}.
 */
@WebServlet({"/api/hulajnogi", "/api/hulajnogi/*"})
public class ScooterRestServlet extends ApiServlet {
    private static final Pattern KOD_QR = Pattern.compile("[A-Za-z0-9_-]+");
    private static final int MAX_KOD_QR = 32;
    /** SQLite SQLITE_CONSTRAINT; extended codes (FK 787, UNIQUE 2067) keep it in the low byte. */
    private static final int SQLITE_CONSTRAINT = 19;
    private static final List<String> FIELDS = List.of("kodQr", "modelId", "strefaId", "bateria", "szerokosc",
            "dlugosc");

    private final ScooterApiRepository hulajnogi = new ScooterApiRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) {
            Json.write(resp, 200, hulajnogi.findAll());
            return;
        }
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        int id = id(segments);
        Hulajnoga found = hulajnogi.findById(id).orElseThrow(() -> notFound());
        Json.write(resp, 200, found);
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        requireStaff(req);
        if (!pathSegments(req).isEmpty()) {
            throw ApiException.walidacja("POST wykonujemy na /api/hulajnogi (bez ID).");
        }
        HulajnogaInput input = input(req);
        int id;
        try {
            id = hulajnogi.create(input);
        } catch (SQLException e) {
            throw constraint(e);
        }
        Hulajnoga created = hulajnogi.findById(id).orElseThrow(() -> new IllegalStateException("Nowa hulajnoga zniknęła"));
        Json.created(req, resp, created.id(), created);
    }

    @Override
    protected void handlePut(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        requireStaff(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) throw ApiException.walidacja("PUT wymaga ID w adresie /api/hulajnogi/ID.");
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        int id = id(segments);
        HulajnogaInput input = input(req);
        boolean updated;
        try {
            updated = hulajnogi.update(id, input);
        } catch (SQLException e) {
            throw constraint(e);
        }
        if (!updated) throw notFound();
        Hulajnoga saved = hulajnogi.findById(id).orElseThrow(() -> notFound());
        Json.write(resp, 200, saved);
    }

    /**
     * Session or JWT (set by {@link ApiSecurityFilter} for Bearer requests) with uprawnienia ≥ 1 (serwisant or
     * administrator); checked before the body is read.
     */
    private static void requireStaff(HttpServletRequest req) {
        CurrentUser user = req.getAttribute(ApiSecurityFilter.JWT_USER) instanceof CurrentUser jwt
                ? jwt : Sessions.requireUser(req);
        if (!user.isService()) {
            throw ApiException.brakUprawnien("Operacja wymaga uprawnień serwisanta lub administratora.");
        }
    }

    private static ApiException notFound() {
        return ApiException.nieZnaleziono("Nie znaleziono hulajnogi.");
    }

    /** Positive integer id segment; anything else is 400 (the GET/PUT rule of this resource). */
    private static int id(List<String> segments) {
        try {
            int value = Integer.parseInt(segments.get(0));
            if (value > 0) return value;
        } catch (NumberFormatException ignored) {
            // falls through to the validation error
        }
        throw ApiException.walidacja("Nieprawidłowe ID hulajnogi.",
                Map.of("id", "ID musi być dodatnią liczbą całkowitą."));
    }

    /** SQLite constraint violation (unknown modelId/strefaId, duplicate kodQr) → 400; anything else → 500. */
    private static ApiException constraint(SQLException e) throws SQLException {
        if ((e.getErrorCode() & 0xFF) == SQLITE_CONSTRAINT) {
            return ApiException.walidacja("Sprawdź modelId, strefaId i unikalność kodQr.");
        }
        throw e;
    }

    /** Reads the body as a JSON object with exactly the six input fields and their types. */
    private static HulajnogaInput input(HttpServletRequest req) throws IOException {
        JsonElement json = Json.read(req, JsonElement.class);
        if (!json.isJsonObject()) throw ApiException.walidacja("Oczekiwano obiektu JSON z polami hulajnogi.");
        JsonObject body = json.getAsJsonObject();

        Map<String, String> errors = new LinkedHashMap<>();
        for (String key : body.keySet()) {
            if (!FIELDS.contains(key)) errors.put(key, "Nieznane pole.");
        }
        for (String field : FIELDS) {
            if (!body.has(field)) errors.put(field, "Pole jest wymagane.");
        }

        String kodQr = kodQr(primitive(body, "kodQr", errors), errors);
        int modelId = whole(primitive(body, "modelId", errors), 1, Integer.MAX_VALUE, "modelId", errors);
        int strefaId = whole(primitive(body, "strefaId", errors), 1, Integer.MAX_VALUE, "strefaId", errors);
        int bateria = whole(primitive(body, "bateria", errors), 0, 100, "bateria", errors);
        double szerokosc = decimal(primitive(body, "szerokosc", errors), -90, 90, "szerokosc", errors);
        double dlugosc = decimal(primitive(body, "dlugosc", errors), -180, 180, "dlugosc", errors);

        if (!errors.isEmpty()) throw ApiException.walidacja("Popraw zaznaczone pola.", errors);
        return new HulajnogaInput(kodQr, modelId, strefaId, bateria, szerokosc, dlugosc);
    }

    /** The field as a primitive; absent → null (reported as missing), wrong structure → type error. */
    private static JsonPrimitive primitive(JsonObject body, String key, Map<String, String> errors) {
        JsonElement value = body.get(key);
        if (value == null) return null;
        if (value.isJsonPrimitive()) return value.getAsJsonPrimitive();
        errors.put(key, "Nieprawidłowy typ wartości.");
        return null;
    }

    private static String kodQr(JsonPrimitive value, Map<String, String> errors) {
        if (value == null) return null;
        if (!value.isString()) {
            errors.put("kodQr", "Nieprawidłowy typ wartości.");
            return null;
        }
        String code = value.getAsString().trim();
        if (code.isEmpty() || code.length() > MAX_KOD_QR || !KOD_QR.matcher(code).matches()) {
            errors.put("kodQr", "Dozwolone litery, cyfry, „-” i „_”, maksymalnie " + MAX_KOD_QR + " znaków.");
            return null;
        }
        return code;
    }

    private static int whole(JsonPrimitive value, int min, int max, String key, Map<String, String> errors) {
        if (value == null) return 0;
        if (!value.isNumber()) {
            errors.put(key, "Oczekiwano liczby całkowitej.");
            return 0;
        }
        BigDecimal number = value.getAsBigDecimal();
        boolean inRange = number.compareTo(BigDecimal.valueOf(min)) >= 0 && number.compareTo(BigDecimal.valueOf(max)) <= 0;
        if (number.stripTrailingZeros().scale() > 0 || !inRange) {
            String range = max == Integer.MAX_VALUE ? "co najmniej " + min : "od " + min + " do " + max;
            errors.put(key, "Wartość musi być liczbą całkowitą " + range + ".");
            return 0;
        }
        return number.intValueExact();
    }

    private static double decimal(JsonPrimitive value, double min, double max, String key,
                                  Map<String, String> errors) {
        if (value == null) return 0;
        if (!value.isNumber()) {
            errors.put(key, "Oczekiwano liczby.");
            return 0;
        }
        double number = value.getAsDouble();
        if (number < min || number > max) {
            errors.put(key, "Wartość musi mieścić się w przedziale od " + min + " do " + max + ".");
            return 0;
        }
        return number;
    }
}
