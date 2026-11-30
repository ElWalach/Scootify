package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.AdminDashboardService;

/** {@code GET /api/admin/dashboard} – KPIs, status distribution and current open reports (administrator). */
@WebServlet("/api/admin/dashboard")
public class AdminDashboardServlet extends ApiServlet {
    private final AdminDashboardService dashboard = new AdminDashboardService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Json.write(resp, 200, dashboard.dashboard(Sessions.requireUser(req)));
    }
}
