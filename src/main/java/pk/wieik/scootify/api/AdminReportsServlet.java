package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ReportWorkflowService;
import pk.wieik.scootify.service.ReportWorkflowService.ReportPatch;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code PATCH /api/admin/reports/{id}}: assignment, priority and status changes of a fault report. Rules are in
 * {@link ReportWorkflowService#updateReport}. Administrator only ({@link ApiSecurityFilter} and this servlet).
 */
@WebServlet("/api/admin/reports/*")
public class AdminReportsServlet extends ApiServlet {
    private final ReportWorkflowService workflow = new ReportWorkflowService();

    @Override
    protected void handlePatch(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        List<String> segments = pathSegments(req);
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        int id = pathInt(segments, 0);

        JsonObject body = JsonBody.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        // these three cannot be cleared; an explicit null is an error, while an absent field means "no change"
        JsonBody.noNull(body, "przypisanyId", errors);
        JsonBody.noNull(body, "priorytet", errors);
        JsonBody.noNull(body, "status", errors);
        ReportPatch patch = new ReportPatch(
                JsonBody.integer(body, "przypisanyId", errors),
                JsonBody.text(body, "priorytet", errors),
                JsonBody.text(body, "status", errors),
                JsonBody.text(body, "notatka", errors));
        JsonBody.failOnTypeErrors(errors);
        Json.write(resp, 200, workflow.updateReport(admin, id, patch));
    }

    private static CurrentUser requireAdmin(HttpServletRequest req) {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isAdministrator()) throw ApiException.brakUprawnien();
        return user;
    }
}
