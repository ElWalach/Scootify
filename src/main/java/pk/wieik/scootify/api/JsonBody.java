package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Strict JSON type checks for admin request bodies. A field of the wrong JSON type is recorded in {@code errors}
 * (returned as {@code pola}); absent or {@code null} fields yield {@code null} and are left to the service rules.
 */
final class JsonBody {
    private JsonBody() {}

    /** The body must be a JSON object; anything else is 400 WALIDACJA. */
    static JsonObject object(HttpServletRequest req) throws IOException {
        JsonElement value = Json.read(req, JsonElement.class);
        if (!value.isJsonObject()) throw ApiException.walidacja("Oczekiwano obiektu JSON.");
        return value.getAsJsonObject();
    }

    static String text(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (absent(value)) return null;
        if (isPrimitive(value, "string")) return value.getAsString();
        errors.put(field, "Oczekiwano tekstu.");
        return null;
    }

    static Boolean bool(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (absent(value)) return null;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean()) return value.getAsBoolean();
        errors.put(field, "Oczekiwano wartości true lub false.");
        return null;
    }

    /** Any JSON number (finiteness and ranges are checked by the service). */
    static Double number(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (absent(value)) return null;
        if (isPrimitive(value, "number")) return value.getAsDouble();
        errors.put(field, "Oczekiwano liczby.");
        return null;
    }

    /** A JSON number without a fraction that fits into an {@code int}. */
    static Integer integer(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (absent(value)) return null;
        if (isPrimitive(value, "number")) {
            double d = value.getAsDouble();
            if (d == Math.rint(d) && Math.abs(d) <= Integer.MAX_VALUE) return (int) d;
        }
        errors.put(field, "Oczekiwano liczby całkowitej.");
        return null;
    }

    /** A JSON array of strings; each element must be a string. */
    static List<String> stringList(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (absent(value)) return null;
        if (value.isJsonArray()) {
            List<String> out = new ArrayList<>();
            for (JsonElement item : value.getAsJsonArray()) {
                if (!isPrimitive(item, "string")) break;
                out.add(item.getAsString());
            }
            if (out.size() == value.getAsJsonArray().size()) return out;
        }
        errors.put(field, "Oczekiwano listy tekstów.");
        return null;
    }

    /** A JSON array; any other type is recorded as an error. */
    static JsonArray array(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (absent(value)) return null;
        if (value.isJsonArray()) return value.getAsJsonArray();
        errors.put(field, "Oczekiwano tablicy.");
        return null;
    }

    static void failOnTypeErrors(Map<String, String> errors) {
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe typy pól.", errors);
    }

    static boolean isNumber(JsonElement value) {
        return isPrimitive(value, "number");
    }

    private static boolean absent(JsonElement value) {
        return value == null || value.isJsonNull();
    }

    private static boolean isPrimitive(JsonElement value, String kind) {
        if (value == null || !value.isJsonPrimitive()) return false;
        var primitive = value.getAsJsonPrimitive();
        return switch (kind) {
            case "string" -> primitive.isString();
            case "number" -> primitive.isNumber();
            default -> false;
        };
    }
}
