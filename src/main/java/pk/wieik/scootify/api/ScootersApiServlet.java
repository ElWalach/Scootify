package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.ScooterRepository.Visibility;
import pk.wieik.scootify.service.ScooterService;

import java.util.List;

/**
 * {@code GET /api/scooters} (public catalog) and {@code GET /api/scooters/{id}}. Dispatches on path segments so that
 * {@code /{id}/reserve}, {@code /{id}/rent} can be added by later tickets.
 */
@WebServlet({"/api/scooters", "/api/scooters/*"})
public class ScootersApiServlet extends ApiServlet {
    private final ScooterService scooters = new ScooterService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        List<String> segments = pathSegments(req);
        Visibility visibility = visibility(req);
        if (segments.isEmpty()) {
            Json.write(resp, 200, scooters.search(ScooterQueryParser.parse(req.getParameterMap()), visibility));
        } else if (segments.size() == 1) {
            Json.write(resp, 200, scooters.get(pathInt(segments, 0), visibility));
        } else {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
    }

    /** The endpoint is public; the session (if any) only widens what the caller may see. */
    static Visibility visibility(HttpServletRequest req) {
        return Sessions.currentUser(req)
                .map(user -> user.isService() ? Visibility.EVERYTHING : Visibility.ofUser(user.id()))
                .orElse(Visibility.PUBLIC);
    }
}
