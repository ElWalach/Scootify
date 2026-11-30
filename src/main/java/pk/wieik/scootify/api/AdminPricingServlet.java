package pk.wieik.scootify.api;

import com.google.gson.JsonObject;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.AdminPricingService;
import pk.wieik.scootify.service.AdminPricingService.PricingInput;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code /api/admin/pricing}: list (incl. inactive), create, {@code PUT /{id}} (full update) and
 * {@code PATCH /{id}} ({@code {aktywny}}). No DELETE. Rules live in {@link AdminPricingService}; this class only
 * checks the JSON types.
 */
@WebServlet({"/api/admin/pricing", "/api/admin/pricing/*"})
public class AdminPricingServlet extends ApiServlet {
    private final AdminPricingService service = new AdminPricingService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        Json.write(resp, 200, service.list());
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        if (!pathSegments(req).isEmpty()) throw ApiException.metodaNiedozwolona();
        Json.write(resp, 201, service.create(readInput(req)));
    }

    @Override
    protected void handlePut(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        int id = memberId(pathSegments(req));
        Json.write(resp, 200, service.update(id, readInput(req)));
    }

    @Override
    protected void handlePatch(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        AdminScootersServlet.requireAdmin(req);
        int id = memberId(pathSegments(req));
        JsonObject body = JsonBody.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        Boolean aktywny = JsonBody.bool(body, "aktywny", errors);
        if (aktywny == null && errors.isEmpty()) errors.put("aktywny", "Pole jest wymagane.");
        JsonBody.failOnTypeErrors(errors);
        Json.write(resp, 200, service.setActive(id, aktywny));
    }

    /** Path must be exactly {@code /{id}}; anything else is 404 (non-numeric ids too). */
    private static int memberId(List<String> segments) {
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        return pathInt(segments, 0);
    }

    private static PricingInput readInput(HttpServletRequest req) throws Exception {
        JsonObject body = JsonBody.object(req);
        Map<String, String> errors = new LinkedHashMap<>();
        PricingInput in = new PricingInput(
                JsonBody.text(body, "nazwa", errors),
                JsonBody.text(body, "typ", errors),
                JsonBody.number(body, "cena", errors),
                JsonBody.number(body, "oplataOdblokowanie", errors),
                JsonBody.integer(body, "minuty", errors),
                JsonBody.integer(body, "waznoscDni", errors),
                JsonBody.text(body, "opis", errors),
                JsonBody.stringList(body, "cechy", errors),
                JsonBody.bool(body, "wyrozniony", errors),
                JsonBody.bool(body, "aktywny", errors),
                JsonBody.integer(body, "kolejnosc", errors));
        JsonBody.failOnTypeErrors(errors);
        return in;
    }
}
