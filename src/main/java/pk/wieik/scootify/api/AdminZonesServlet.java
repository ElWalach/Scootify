package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.ScooterRepository;

/** {@code GET /api/admin/zones} – zone lookup for forms. Zone CRUD (issue #34) extends this servlet. */
@WebServlet({"/api/admin/zones", "/api/admin/zones/*"})
public class AdminZonesServlet extends ApiServlet {
    private final ScooterRepository scooters = new ScooterRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        Json.write(resp, 200, scooters.findZoneLookups());
    }
}
