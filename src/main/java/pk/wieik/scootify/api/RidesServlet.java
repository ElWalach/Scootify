package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.Ride;
import pk.wieik.scootify.service.RideService;
import pk.wieik.scootify.service.RideService.EndRequest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * {@code GET /api/rides/active} and {@code POST /api/rides/{id}/pause|resume|end} – the caller's own ride.
 * {@code ApiSecurityFilter} already requires a session; the service checks that the ride belongs to the caller.
 */
@WebServlet({"/api/rides", "/api/rides/*"})
public class RidesServlet extends ApiServlet {
    private static final int MAX_END_BODY_BYTES = 4096;

    private final RideService rides = new RideService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        List<String> segments = pathSegments(req);
        if (segments.size() != 1 || !segments.get(0).equals("active")) {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
        CurrentUser user = Sessions.requireUser(req);
        Optional<Ride> ride = rides.active(user.id());
        if (ride.isPresent()) Json.write(resp, 200, ride.get());
        else Json.write(resp, 204, null);
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        List<String> segments = pathSegments(req);
        int rideId = pathInt(segments, 0);
        if (segments.size() != 2) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        String action = segments.get(1);
        if (!List.of("pause", "resume", "end").contains(action)) {
            throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        }
        CurrentUser user = Sessions.requireUser(req);
        switch (action) {
            case "pause" -> Json.write(resp, 200, rides.pause(user.id(), rideId));
            case "resume" -> Json.write(resp, 200, rides.resume(user.id(), rideId));
            default -> Json.write(resp, 200, rides.end(user.id(), rideId, endRequest(req)));
        }
    }

    /** The body is optional: none (or blank) means "end where the simulation says". */
    private static EndRequest endRequest(HttpServletRequest req) throws IOException {
        byte[] bytes = req.getInputStream().readNBytes(MAX_END_BODY_BYTES + 1);
        if (bytes.length > MAX_END_BODY_BYTES) throw ApiException.walidacja("Treść żądania jest zbyt duża.");
        String body = new String(bytes, StandardCharsets.UTF_8);
        return body.isBlank() ? new EndRequest(null, null) : Json.parse(body, EndRequest.class);
    }
}
