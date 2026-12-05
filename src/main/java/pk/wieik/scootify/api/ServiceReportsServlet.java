package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.OnSiteReportService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code PATCH /api/service/reports/{id}}: the service team takes a fault report, starts the repair or finishes it.
 * Serwisant or administrator; rules are in {@link OnSiteReportService#update}.
 */
@WebServlet("/api/service/reports/*")
public class ServiceReportsServlet extends ApiServlet {
    private final OnSiteReportService service = new OnSiteReportService();

    @Override
    protected void handlePatch(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        List<String> segments = pathSegments(req);
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        int id = pathInt(segments, 0);

        JsonObject body = JsonBody.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        String status = JsonBody.text(body, "status", errors);
        String note = JsonBody.text(body, "notatka", errors);
        JsonBody.failOnTypeErrors(errors);
        Json.write(resp, 200, service.update(user, id, status, note));
    }
}
