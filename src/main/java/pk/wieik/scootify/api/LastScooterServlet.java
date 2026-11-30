package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ReportService;

/** {@code GET /api/me/last-scooter} – scooter of the caller's latest ride, or 204 (exact mapping on purpose). */
@WebServlet("/api/me/last-scooter")
public class LastScooterServlet extends ApiServlet {
    private final ReportService reports = new ReportService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        var scooter = reports.lastScooter(user);
        if (scooter.isPresent()) {
            Json.write(resp, 200, scooter.get());
        } else {
            resp.setStatus(HttpServletResponse.SC_NO_CONTENT);
        }
    }
}
