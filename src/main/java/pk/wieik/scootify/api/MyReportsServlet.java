package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ReportService;

/** {@code GET /api/me/reports} – the caller's own fault reports, newest first (exact mapping on purpose). */
@WebServlet("/api/me/reports")
public class MyReportsServlet extends ApiServlet {
    private final ReportService reports = new ReportService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        Json.write(resp, 200, reports.mine(user, PageRequest.from(req)));
    }
}
