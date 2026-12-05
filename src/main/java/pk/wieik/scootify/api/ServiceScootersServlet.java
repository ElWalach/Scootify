package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.OnSiteService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * On-site actions on a scooter, serwisant or administrator only ({@link ApiSecurityFilter} guards the path and the
 * service checks the role again):
 * <ul>
 *   <li>{@code GET /api/service/scooters/by-code/{kodQr}} – scooter with open tasks and reports;</li>
 *   <li>{@code POST /api/service/scooters/{id}/battery-swap}, {@code …/pickup};</li>
 *   <li>{@code POST …/tests} and {@code GET …/tests} – simulated diagnostics.</li>
 * </ul>
 */
@WebServlet("/api/service/scooters/*")
public class ServiceScootersServlet extends ApiServlet {
    private final OnSiteService service = new OnSiteService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.size() == 2 && "by-code".equals(segments.get(0))) {
            Json.write(resp, 200, service.byCode(user, segments.get(1)));
        } else if (segments.size() == 2 && "tests".equals(segments.get(1))) {
            int id = pathInt(segments, 0);
            Json.write(resp, 200, service.testHistory(user, id, PageRequest.from(req)));
        } else {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) throw ApiException.metodaNiedozwolona();
        if (segments.size() != 2) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        int id = pathInt(segments, 0);
        switch (segments.get(1)) {
            case "battery-swap" -> Json.write(resp, 200, service.batterySwap(user, id));
            case "pickup" -> Json.write(resp, 200, service.pickup(user, id));
            case "tests" -> {
                JsonObject body = JsonBody.object(req);
                Map<String, String> errors = new LinkedHashMap<>();
                String test = JsonBody.text(body, "test", errors);
                JsonBody.failOnTypeErrors(errors);
                Json.write(resp, 200, service.runTest(user, id, test));
            }
            default -> throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }
}
