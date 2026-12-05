package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ServiceTaskService;

/** {@code GET /api/service/summary}: today's progress, open counts per kind and the shift. Serwisant or administrator. */
@WebServlet("/api/service/summary")
public class ServiceSummaryServlet extends ApiServlet {
    private final ServiceTaskService service = new ServiceTaskService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Json.write(resp, 200, service.summary(Sessions.requireUser(req)));
    }
}
