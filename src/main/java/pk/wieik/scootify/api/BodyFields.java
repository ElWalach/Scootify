package pk.wieik.scootify.api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.servlet.http.HttpServletRequest;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Strict readers for admin write bodies. An absent field or JSON {@code null} reads as {@code null}; a value of the
 * wrong JSON type is recorded in {@code errors} (sent as 400 WALIDACJA with the field name in {@code pola}).
 * Integers must be JSON numbers without a fraction: {@code "1"} and {@code 1.5} are errors.
 */
public final class BodyFields {
    private BodyFields() {}

    /** The request body, which must be a JSON object. */
    public static JsonObject object(HttpServletRequest req) throws IOException {
        JsonElement value = Json.read(req, JsonElement.class);
        if (value == null || !value.isJsonObject()) throw ApiException.walidacja("Oczekiwano obiektu JSON.");
        return value.getAsJsonObject();
    }

    /** Records an error when the field is present as JSON null (for fields that cannot be cleared). */
    public static void noNull(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (value != null && value.isJsonNull()) errors.put(field, "Podaj wartość – pole nie może być puste.");
    }

    public static String text(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (value == null || value.isJsonNull()) return null;
        if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) return value.getAsString();
        errors.put(field, "Oczekiwano tekstu.");
        return null;
    }

    public static Integer integer(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (value == null || value.isJsonNull()) return null;
        Integer number = asInteger(value);
        if (number == null) errors.put(field, "Oczekiwano liczby całkowitej.");
        return number;
    }

    /** JSON array of integers; absent or null → null. */
    public static List<Integer> integers(JsonObject body, String field, Map<String, String> errors) {
        JsonElement value = body.get(field);
        if (value == null || value.isJsonNull()) return null;
        if (!value.isJsonArray()) {
            errors.put(field, "Oczekiwano listy liczb całkowitych.");
            return null;
        }
        List<Integer> numbers = new ArrayList<>();
        for (JsonElement item : value.getAsJsonArray()) {
            Integer number = asInteger(item);
            if (number == null) {
                errors.put(field, "Oczekiwano listy liczb całkowitych.");
                return null;
            }
            numbers.add(number);
        }
        return numbers;
    }

    public static void failOnTypeErrors(Map<String, String> errors) {
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe typy pól.", errors);
    }

    private static Integer asInteger(JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) return null;
        try {
            return value.getAsBigDecimal().intValueExact();
        } catch (ArithmeticException notAnInteger) {
            return null;
        }
    }
}
