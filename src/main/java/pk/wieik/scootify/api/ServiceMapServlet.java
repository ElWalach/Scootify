package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.ServiceTaskService;

/** {@code GET /api/service/map}: scooters needing intervention (with {@code powod}) and all zones. Serwisant or administrator. */
@WebServlet("/api/service/map")
public class ServiceMapServlet extends ApiServlet {
    private final ServiceTaskService service = new ServiceTaskService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Json.write(resp, 200, service.map(Sessions.requireUser(req)));
    }
}
