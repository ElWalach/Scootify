package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.ScooterRepository;

/** {@code GET /api/admin/models} – scooter models for the fleet form. */
@WebServlet("/api/admin/models")
public class AdminModelsServlet extends ApiServlet {
    private final ScooterRepository scooters = new ScooterRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        Json.write(resp, 200, scooters.findModels());
    }
}
