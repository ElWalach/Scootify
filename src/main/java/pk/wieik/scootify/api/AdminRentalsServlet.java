package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.service.AdminRentalsService;
import pk.wieik.scootify.service.AdminRentalsService.Params;

import java.nio.charset.StandardCharsets;

/**
 * {@code GET /api/admin/rentals} (paged JSON) and {@code GET /api/admin/rentals.csv} (export). The ".csv" path
 * needs its own exact mapping because it is not under {@code /api/admin/rentals/*}.
 */
@WebServlet({"/api/admin/rentals", "/api/admin/rentals.csv"})
public class AdminRentalsServlet extends ApiServlet {
    private final AdminRentalsService rentals = new AdminRentalsService();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        CurrentUser user = Sessions.requireUser(req);
        Params params = new Params(req.getParameter("status"), req.getParameter("q"), req.getParameter("od"),
                req.getParameter("do"), req.getParameter("sort"));
        if (req.getServletPath().endsWith(".csv")) {
            byte[] body = rentals.csv(user, params).getBytes(StandardCharsets.UTF_8);
            resp.setStatus(200);
            resp.setContentType("text/csv; charset=UTF-8");
            resp.setHeader("Content-Disposition", "attachment; filename=\"wypozyczenia-" + rentals.today() + ".csv\"");
            resp.setContentLength(body.length);
            resp.getOutputStream().write(body);
        } else {
            Json.write(resp, 200, rentals.rentals(user, params, PageRequest.from(req)));
        }
    }
}
