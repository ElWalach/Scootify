package pk.wieik.scootify.api;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import pk.wieik.scootify.repository.UserStatusRepository;

import java.io.IOException;
import java.sql.SQLException;
import java.util.Optional;
import java.util.Set;

/** CSRF header check, role guard by path prefix, blocked-user check and {@code Cache-Control: no-store}. */
@WebFilter("/api/*")
public class ApiSecurityFilter implements Filter {
    static final String CSRF_HEADER = "X-Requested-With";
    static final String CSRF_VALUE = "XMLHttpRequest";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");
    /** Blocked users may still log out. */
    private static final String LOGOUT_PATH = "/api/auth/logout";

    private final UserStatusRepository users = new UserStatusRepository();

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        resp.setHeader("Cache-Control", "no-store");
        try {
            check(req);
        } catch (ApiException e) {
            Json.writeError(resp, e);
            return;
        } catch (SQLException e) {
            req.getServletContext().log("Błąd bazy w ApiSecurityFilter", e);
            Json.writeError(resp, ApiException.bladSerwera());
            return;
        }
        chain.doFilter(request, response);
    }

    private void check(HttpServletRequest req) throws SQLException {
        if (!SAFE_METHODS.contains(req.getMethod()) && !CSRF_VALUE.equals(req.getHeader(CSRF_HEADER))) {
            throw ApiException.brakUprawnien("Brak nagłówka " + CSRF_HEADER + ": " + CSRF_VALUE + ".");
        }

        // Decoded + normalised by the container (unlike getRequestURI), so prefix checks can't be dodged.
        String path = req.getServletPath() + (req.getPathInfo() == null ? "" : req.getPathInfo());
        Optional<CurrentUser> user = Sessions.currentUser(req);
        Optional<UserStatusRepository.State> account = Optional.empty();
        if (user.isPresent() && !LOGOUT_PATH.equals(path)) {
            account = users.state(user.get().id());
            if (account.isEmpty()) { // account deleted since login
                HttpSession session = req.getSession(false);
                if (session != null) session.invalidate();
                throw ApiException.niezalogowany();
            }
            user = refreshRole(req, user.get(), account.get().uprawnienia());
        }

        if (isUnder(path, "/api/me") || isUnder(path, "/api/rides")) {
            if (user.isEmpty()) throw ApiException.niezalogowany();
        } else if (isUnder(path, "/api/service")) {
            if (user.isEmpty()) throw ApiException.niezalogowany();
            if (!user.get().isService()) throw ApiException.brakUprawnien();
        } else if (isUnder(path, "/api/admin")) {
            if (user.isEmpty()) throw ApiException.niezalogowany();
            if (!user.get().isAdministrator()) throw ApiException.brakUprawnien();
        }

        if (account.isPresent() && account.get().zablokowany()) {
            throw ApiException.brakUprawnien("Twoje konto zostało zablokowane.");
        }
    }

    /**
     * The role is cached in the session at login. When an administrator changes it, the session value is updated
     * here so the change applies on the user's next request (no re-login needed).
     */
    private static Optional<CurrentUser> refreshRole(HttpServletRequest req, CurrentUser user, int uprawnienia) {
        if (user.rola().equals(CurrentUser.rolaFor(uprawnienia))) return Optional.of(user);
        HttpSession session = req.getSession(false);
        if (session != null) session.setAttribute("uprawnienia", uprawnienia);
        return Sessions.currentUser(req);
    }

    private static boolean isUnder(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }
}
