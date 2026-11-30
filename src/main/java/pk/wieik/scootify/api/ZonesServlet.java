package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.ZoneRepository;

import java.util.Map;

/** {@code GET /api/zones[?typ=…]} – public zones with polygons. */
@WebServlet("/api/zones")
public class ZonesServlet extends ApiServlet {
    private final ZoneRepository zones = new ZoneRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        String typ = req.getParameter("typ");
        if (typ != null && typ.isBlank()) typ = null;
        if (typ != null && !ZoneRepository.TYPES.contains(typ)) {
            throw ApiException.walidacja("Nieprawidłowy parametr „typ”.",
                    Map.of("typ", "Dozwolone wartości: obszar, parkowanie, popyt."));
        }
        Json.write(resp, 200, zones.find(typ));
    }
}
