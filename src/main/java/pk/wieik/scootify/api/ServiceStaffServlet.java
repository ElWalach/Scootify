package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ReportWorkflowService;

/**
 * {@code GET /api/admin/service-staff}: active serwisanci (blocked accounts excluded) with their open task counts,
 * for the assignment dropdown. Paged like every list. Administrator only.
 */
@WebServlet("/api/admin/service-staff")
public class ServiceStaffServlet extends ApiServlet {
    private final ReportWorkflowService workflow = new ReportWorkflowService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isAdministrator()) throw ApiException.brakUprawnien();
        Json.write(resp, 200, workflow.staff(user, PageRequest.from(req)));
    }
}
