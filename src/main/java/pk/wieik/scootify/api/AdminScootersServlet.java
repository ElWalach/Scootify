package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.ScooterQuery;
import pk.wieik.scootify.service.AdminScooterService;
import pk.wieik.scootify.service.AdminScooterService.AdminScooter;
import pk.wieik.scootify.service.AdminScooterService.ScooterInput;
import pk.wieik.scootify.service.AdminScooterService.StatusInput;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /api/admin/scooters}: list, create, get, update, delete, {@code PATCH …/{id}/status} and
 * {@code GET …/{id}/history}. {@link ApiSecurityFilter} already restricts {@code /api/admin/**} to administrators;
 * the handlers re-check the role (architecture §2).
 */
@WebServlet({"/api/admin/scooters", "/api/admin/scooters/*"})
public class AdminScootersServlet extends ApiServlet {
    private final AdminScooterService service = new AdminScooterService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        requireAdmin(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) {
            Map<String, String[]> params = new HashMap<>(req.getParameterMap());
            String text = params.remove("q") == null ? null : trimmed(req.getParameter("q"));
            if (text != null && text.length() > ScooterQueryParser.MAX_CODE_PREFIX) {
                throw ApiException.walidacja("Nieprawidłowe parametry zapytania.",
                        Map.of("q", "Maksymalnie " + ScooterQueryParser.MAX_CODE_PREFIX + " znaków."));
            }
            ScooterQuery query = ScooterQueryParser.parse(params);
            Json.write(resp, 200, service.search(query, text));
        } else if (segments.size() == 1) {
            Json.write(resp, 200, service.get(pathInt(segments, 0)));
        } else if (segments.size() == 2 && segments.get(1).equals("history")) {
            Json.write(resp, 200, service.history(pathInt(segments, 0), PageRequest.from(req)));
        } else {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.metodaNiedozwolona();
        AdminScooter created = service.create(Json.read(req, ScooterInput.class), admin.id());
        Json.created(req, resp, created.id(), created);
    }

    @Override
    protected void handlePut(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        requireAdmin(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) throw ApiException.metodaNiedozwolona();
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        int id = pathInt(segments, 0);
        Json.write(resp, 200, service.update(id, Json.read(req, ScooterInput.class)));
    }

    @Override
    protected void handleDelete(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        requireAdmin(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) throw ApiException.metodaNiedozwolona();
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        service.delete(pathInt(segments, 0));
        Json.write(resp, 204, null);
    }

    @Override
    protected void handlePatch(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser admin = requireAdmin(req);
        List<String> segments = pathSegments(req);
        if (segments.isEmpty()) throw ApiException.metodaNiedozwolona();
        if (segments.size() != 2 || !segments.get(1).equals("status")) {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
        int id = pathInt(segments, 0);
        Json.write(resp, 200, service.changeStatus(id, Json.read(req, StatusInput.class), admin.id()));
    }

    static CurrentUser requireAdmin(HttpServletRequest req) {
        CurrentUser user = Sessions.requireUser(req);
        if (!user.isAdministrator()) throw ApiException.brakUprawnien();
        return user;
    }

    private static String trimmed(String value) {
        if (value == null) return null;
        String t = value.trim();
        return t.isEmpty() ? null : t;
    }
}
