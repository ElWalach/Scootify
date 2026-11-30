package pk.wieik.scootify.api;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Base class for REST servlets. Subclasses override only the handlers they support (unsupported → 405);
 * {@link ApiException} becomes the error envelope, any other exception a generic 500 {@code BLAD_SERWERA}.
 */
public abstract class ApiServlet extends HttpServlet {

    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        throw ApiException.metodaNiedozwolona();
    }

    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        throw ApiException.metodaNiedozwolona();
    }

    protected void handlePut(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        throw ApiException.metodaNiedozwolona();
    }

    protected void handlePatch(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        throw ApiException.metodaNiedozwolona();
    }

    protected void handleDelete(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        throw ApiException.metodaNiedozwolona();
    }

    @Override
    protected void service(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        try {
            switch (req.getMethod()) {
                case "GET", "HEAD" -> handleGet(req, resp);
                case "POST" -> handlePost(req, resp);
                case "PUT" -> handlePut(req, resp);
                case "PATCH" -> handlePatch(req, resp);
                case "DELETE" -> handleDelete(req, resp);
                case "OPTIONS" -> resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
                default -> throw ApiException.metodaNiedozwolona();
            }
        } catch (ApiException e) {
            fail(resp, e);
        } catch (Exception e) {
            log("Nieobsłużony wyjątek w " + req.getMethod() + " " + req.getRequestURI(), e);
            fail(resp, ApiException.bladSerwera());
        }
    }

    private static void fail(HttpServletResponse resp, ApiException e) throws IOException {
        if (resp.isCommitted()) return;
        resp.resetBuffer(); // keeps headers such as Cache-Control
        Json.writeError(resp, e);
    }

    // ---- request helpers -------------------------------------------------------------------------------------

    /** Non-empty segments of {@code getPathInfo()}: {@code "/123/rent"} → {@code ["123", "rent"]}. */
    protected static List<String> pathSegments(HttpServletRequest req) {
        List<String> segments = new ArrayList<>();
        String info = req.getPathInfo();
        if (info != null) {
            for (String part : info.split("/")) {
                if (!part.isEmpty()) segments.add(part);
            }
        }
        return segments;
    }

    /** Positive integer path segment at {@code index}; missing or non-numeric → 404 NIE_ZNALEZIONO. */
    protected static int pathInt(List<String> segments, int index) {
        if (index >= segments.size()) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        try {
            int value = Integer.parseInt(segments.get(index));
            if (value < 1) throw new NumberFormatException();
            return value;
        } catch (NumberFormatException e) {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }

    /** Optional integer query parameter in [min, max]; absent/blank → {@code defaultValue}; invalid → 400. */
    protected static int intParam(HttpServletRequest req, String name, int min, int max, int defaultValue) {
        return parseInt(name, req.getParameter(name), min, max, defaultValue);
    }

    /** Required integer query parameter in [min, max]; absent or invalid → 400 WALIDACJA. */
    protected static int requiredIntParam(HttpServletRequest req, String name, int min, int max) {
        String raw = req.getParameter(name);
        if (raw == null || raw.isBlank()) {
            throw ApiException.walidacja("Brak wymaganego parametru.", Map.of(name, "Parametr jest wymagany."));
        }
        return parseInt(name, raw, min, max, 0);
    }

    static int parseInt(String name, String raw, int min, int max, int defaultValue) {
        if (raw == null || raw.isBlank()) return defaultValue;
        try {
            int value = Integer.parseInt(raw.trim());
            if (value >= min && value <= max) return value;
        } catch (NumberFormatException ignored) {
            // falls through to the validation error
        }
        String range = max == Integer.MAX_VALUE ? "co najmniej " + min : "od " + min + " do " + max;
        throw ApiException.walidacja("Nieprawidłowy parametr „" + name + "”.",
                Map.of(name, "Wartość musi być liczbą całkowitą " + range + "."));
    }
}
