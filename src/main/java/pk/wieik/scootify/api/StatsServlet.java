package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.StatsRepository;

/** {@code GET /api/stats} – public fleet numbers for the home hero. */
@WebServlet("/api/stats")
public class StatsServlet extends ApiServlet {
    /** Constant rating shown in the hero (there is no ratings feature). */
    static final double OCENA = 4.8;

    public record Stats(int pojazdy, int dostepne, double ocena) {}

    private final StatsRepository stats = new StatsRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        StatsRepository.FleetCounts counts = stats.fleetCounts();
        Json.write(resp, 200, new Stats(counts.pojazdy(), counts.dostepne(), OCENA));
    }
}
