package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.ScooterRepository.Visibility;
import pk.wieik.scootify.service.RentalService;
import pk.wieik.scootify.service.ScooterService;

import java.util.List;

/**
 * {@code GET /api/scooters} (public catalog), {@code GET /api/scooters/{id}} and the client actions
 * {@code POST|DELETE /api/scooters/{id}/reserve}, {@code POST /api/scooters/{id}/rent}. Dispatches on path segments.
 */
@WebServlet({"/api/scooters", "/api/scooters/*"})
public class ScootersApiServlet extends ApiServlet {
    private final ScooterService scooters = new ScooterService();
    private final RentalService rentals = new RentalService();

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

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        List<String> segments = pathSegments(req);
        String action = action(segments);
        int scooterId = pathInt(segments, 0);
        CurrentUser user = requireClient(req);
        switch (action) {
            case "reserve" -> Json.write(resp, 200, rentals.reserve(user.id(), scooterId));
            case "rent" -> Json.write(resp, 201, rentals.rent(user.id(), scooterId));
            default -> throw ApiException.metodaNiedozwolona();
        }
    }

    @Override
    protected void handleDelete(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        List<String> segments = pathSegments(req);
        String action = action(segments);
        int scooterId = pathInt(segments, 0);
        CurrentUser user = requireClient(req);
        if (!action.equals("reserve")) throw ApiException.metodaNiedozwolona();
        rentals.cancelReservation(user.id(), scooterId);
        Json.write(resp, 204, null);
    }

    /** {@code /{id}/reserve} or {@code /{id}/rent} → the action; the read-only paths are 405, the rest 404. */
    private static String action(List<String> segments) {
        if (segments.size() < 2) throw ApiException.metodaNiedozwolona();
        if (segments.size() != 2 || !(segments.get(1).equals("reserve") || segments.get(1).equals("rent"))) {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
        return segments.get(1);
    }

    /** Reserving and renting are for clients only: anonymous → 401, serwisant/administrator → 403. */
    private static CurrentUser requireClient(HttpServletRequest req) {
        CurrentUser user = Sessions.requireUser(req);
        if (!CurrentUser.KLIENT.equals(user.rola())) {
            throw ApiException.brakUprawnien("Wypożyczać hulajnogi mogą tylko klienci.");
        }
        return user;
    }

    /** The endpoint is public; the session (if any) only widens what the caller may see. */
    static Visibility visibility(HttpServletRequest req) {
        return Sessions.currentUser(req)
                .map(user -> user.isService() ? Visibility.EVERYTHING : Visibility.ofUser(user.id()))
                .orElse(Visibility.PUBLIC);
    }
}
