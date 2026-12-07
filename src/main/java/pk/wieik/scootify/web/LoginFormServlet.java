package pk.wieik.scootify.web;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.Json;
import pk.wieik.scootify.api.Sessions;
import pk.wieik.scootify.repository.UserRepository.UserAccount;
import pk.wieik.scootify.service.AuthService;
import pk.wieik.scootify.service.AuthService.LoginRequest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.util.Locale;

/**
 * {@code POST /logowanie}: classic form login (not JSON). Success starts a session and redirects to {@code /app};
 * failure redirects back to {@code /logowanie?blad=1}. {@code GET} hands over to the React login page.
 */
@WebServlet("/logowanie")
public class LoginFormServlet extends HttpServlet {
    private final AuthService auth = new AuthService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws ServletException, IOException {
        req.getRequestDispatcher(SpaFallbackFilter.INDEX).forward(req, resp);
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String contentType = req.getContentType();
        if (contentType == null
                || !contentType.toLowerCase(Locale.ROOT).startsWith("application/x-www-form-urlencoded")) {
            plain(resp, 415, "Oczekiwano formularza application/x-www-form-urlencoded.");
            return;
        }
        if (!sameOrigin(req)) {
            plain(resp, 403, "Żądanie z innej domeny zostało odrzucone.");
            return;
        }
        String context = req.getContextPath();
        try {
            UserAccount account = auth.login(new LoginRequest(req.getParameter("login"), req.getParameter("haslo"),
                    false));
            Sessions.start(req, resp, account, false);
            redirect(resp, context + "/app");
        } catch (ApiException e) {
            redirect(resp, context + "/logowanie?blad=1");
        } catch (SQLException e) {
            req.getServletContext().log("Błąd bazy w POST /logowanie", e);
            Json.writeError(resp, ApiException.bladSerwera());
        }
    }

    /** Origin (or, without one, Referer) must belong to this server; a request with neither header is allowed. */
    static boolean sameOrigin(HttpServletRequest req) {
        String self = selfOrigin(req);
        String origin = req.getHeader("Origin");
        if (origin != null) return origin.equals(self);
        String referer = req.getHeader("Referer");
        return referer == null || referer.equals(self) || referer.startsWith(self + "/");
    }

    private static String selfOrigin(HttpServletRequest req) {
        String scheme = req.getScheme();
        int port = req.getServerPort();
        boolean defaultPort = ("http".equals(scheme) && port == 80) || ("https".equals(scheme) && port == 443);
        return scheme + "://" + req.getServerName() + (defaultPort ? "" : ":" + port);
    }

    private static void redirect(HttpServletResponse resp, String location) {
        resp.setStatus(HttpServletResponse.SC_SEE_OTHER);
        resp.setHeader("Location", location);
    }

    private static void plain(HttpServletResponse resp, int status, String text) throws IOException {
        resp.setStatus(status);
        resp.setContentType("text/plain");
        resp.setCharacterEncoding(StandardCharsets.UTF_8.name());
        resp.getWriter().write(text);
    }
}
