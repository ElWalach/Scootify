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

        JsonObject body = BodyFields.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        // these three cannot be cleared; an explicit null is an error, while an absent field means "no change"
        BodyFields.noNull(body, "przypisanyId", errors);
        BodyFields.noNull(body, "priorytet", errors);
        BodyFields.noNull(body, "status", errors);
        ReportPatch patch = new ReportPatch(
                BodyFields.integer(body, "przypisanyId", errors),
                BodyFields.text(body, "priorytet", errors),
                BodyFields.text(body, "status", errors),
                BodyFields.text(body, "notatka", errors));
        BodyFields.failOnTypeErrors(errors);
        Json.write(resp, 200, workflow.updateReport(admin, id, patch));
    }

    private static CurrentUser requireAdmin(HttpServletRequest req) {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isAdministrator()) throw ApiException.brakUprawnien();
        return user;
    }
}
