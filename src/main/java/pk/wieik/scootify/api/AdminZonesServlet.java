package pk.wieik.scootify.api;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.AdminZoneService;
import pk.wieik.scootify.service.AdminZoneService.ZoneInput;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /api/admin/zones}: lookup list (also used by the scooter form), create, and {@code /api/admin/zones/{id}}
 * with PUT and DELETE. Rules live in {@link AdminZoneService}; this class only checks the JSON types.
 */
@WebServlet({"/api/admin/zones", "/api/admin/zones/*"})
public class AdminZonesServlet extends ApiServlet {
    private final AdminZoneService service = new AdminZoneService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        Json.write(resp, 200, service.list());
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.metodaNiedozwolona();
        Json.write(resp, 201, service.create(readInput(req)));
    }

    @Override
    protected void handlePut(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        int id = memberId(pathSegments(req));
        Json.write(resp, 200, service.update(id, readInput(req)));
    }

    @Override
    protected void handleDelete(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        service.delete(memberId(pathSegments(req)));
        Json.write(resp, 204, null);
    }

    /** Path must be exactly {@code /{id}}; anything else is 404 (non-numeric ids too). */
    private static int memberId(List<String> segments) {
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        return pathInt(segments, 0);
    }

    private static ZoneInput readInput(HttpServletRequest req) throws Exception {
        JsonObject body = JsonBody.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        String nazwa = JsonBody.text(body, "nazwa", errors);
        String typ = JsonBody.text(body, "typ", errors);
        List<double[]> wielokat = polygon(body, errors);
        JsonBody.failOnTypeErrors(errors);
        return new ZoneInput(nazwa, typ, wielokat);
    }

    /** {@code [[lat, lng], …]}: every point must be an array of exactly two JSON numbers. */
    private static List<double[]> polygon(JsonObject body, Map<String, String> errors) {
        JsonArray points = JsonBody.array(body, "wielokat", errors);
        if (points == null) return null;
        List<double[]> out = new ArrayList<>();
        for (JsonElement point : points) {
            if (!isNumberPair(point)) {
                errors.put("wielokat", "Każdy punkt musi być parą liczb [szerokość, długość].");
                return null;
            }
            JsonArray pair = point.getAsJsonArray();
            out.add(new double[] {pair.get(0).getAsDouble(), pair.get(1).getAsDouble()});
        }
        return out;
    }

    private static boolean isNumberPair(JsonElement point) {
        if (!point.isJsonArray() || point.getAsJsonArray().size() != 2) return false;
        JsonArray pair = point.getAsJsonArray();
        return JsonBody.isNumber(pair.get(0)) && JsonBody.isNumber(pair.get(1));
    }
}
