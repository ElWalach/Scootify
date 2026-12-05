package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ServiceTaskService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code GET /api/service/tasks} (prioritized list) and {@code POST /api/service/tasks/{id}/start|complete}.
 * Serwisant or administrator; {@link ApiSecurityFilter} guards the path and the service checks the role again.
 */
@WebServlet({"/api/service/tasks", "/api/service/tasks/*"})
public class ServiceTasksServlet extends ApiServlet {
    private final ServiceTaskService service = new ServiceTaskService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        Json.write(resp, 200, service.list(user, req.getParameter("status"), req.getParameter("typ"),
                req.getParameter("moje"), req.getParameter("lat"), req.getParameter("lng"), PageRequest.from(req)));
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) throw ApiException.metodaNiedozwolona();
        if (segments.size() != 2) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        int id = pathInt(segments, 0);
        switch (segments.get(1)) {
            case "start" -> Json.write(resp, 200, service.start(user, id));
            case "complete" -> {
                JsonObject body = JsonBody.object(req);
                Map<String, String> errors = new LinkedHashMap<>();
                String note = JsonBody.text(body, "notatka", errors);
                JsonBody.failOnTypeErrors(errors);
                Json.write(resp, 200, service.complete(user, id, note));
            }
            default -> throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }
}
