package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.PricingRepository;

/** {@code GET /api/pricing} – public price list (active entries only). */
@WebServlet("/api/pricing")
public class PricingServlet extends ApiServlet {
    private final PricingRepository pricing = new PricingRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        Json.write(resp, 200, pricing.findActive());
    }
}
