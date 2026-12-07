package pk.wieik.scootify.api;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** JSON in/out for the REST API (Gson, nulls serialised, records supported). */
public final class Json {
    static final int MAX_BODY_BYTES = 1_048_576;
    private static final Gson GSON = new GsonBuilder().serializeNulls().create();

    private Json() {}

    public static Gson gson() {
        return GSON;
    }

    public static String toJson(Object value) {
        return GSON.toJson(value);
    }

    /** Parses a JSON document; malformed input → 400 WALIDACJA. */
    public static <T> T parse(String body, Class<T> type) {
        if (body == null || body.isBlank()) {
            throw ApiException.walidacja("Brak treści żądania.");
        }
        try {
            T value = GSON.fromJson(body, type);
            if (value == null) throw ApiException.walidacja("Brak treści żądania.");
            return value;
        } catch (JsonParseException e) {
            throw ApiException.walidacja("Nieprawidłowy format JSON.");
        }
    }

    /** Reads the request body as JSON (requires {@code Content-Type: application/json}). */
    public static <T> T read(HttpServletRequest req, Class<T> type) throws IOException {
        String contentType = req.getContentType();
        if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("application/json")) {
            throw ApiException.nieobslugiwanyTyp();
        }
        try (InputStream in = req.getInputStream()) {
            byte[] bytes = in.readNBytes(MAX_BODY_BYTES + 1);
            if (bytes.length > MAX_BODY_BYTES) throw ApiException.zaDuzeZadanie();
            return parse(new String(bytes, StandardCharsets.UTF_8), type);
        }
    }

    /** Writes {@code body} as UTF-8 JSON with the given status; a null body sends the status only. */
    public static void write(HttpServletResponse resp, int status, Object body) throws IOException {
        resp.setStatus(status);
        if (body == null) return;
        byte[] bytes = GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
        resp.setContentType("application/json");
        resp.setCharacterEncoding("UTF-8");
        resp.setContentLength(bytes.length);
        OutputStream out = resp.getOutputStream();
        out.write(bytes);
    }

    /** 201 with {@code Location}: the request URL without trailing slashes, then {@code /id}. */
    public static void created(HttpServletRequest req, HttpServletResponse resp, Object id, Object body)
            throws IOException {
        String base = req.getRequestURL().toString().replaceAll("/+$", "");
        resp.setHeader("Location", base + "/" + id);
        write(resp, 201, body);
    }

    public record ErrorBody(Blad blad) {}

    public record Blad(String kod, String komunikat, java.util.Map<String, String> pola) {}

    /** Writes the standard error envelope for {@code e}. */
    public static void writeError(HttpServletResponse resp, ApiException e) throws IOException {
        write(resp, e.status(), new ErrorBody(new Blad(e.kod(), e.komunikat(), e.pola())));
    }
}
