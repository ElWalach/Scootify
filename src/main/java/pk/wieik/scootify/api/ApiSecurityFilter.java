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
import pk.wieik.scootify.auth.JwtService;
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
    /** Request attribute holding the {@link CurrentUser} authenticated by a Bearer token. */
    static final String JWT_USER = "jwtUser";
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

        // Bearer is accepted only on these course paths; the rest of the API stays session-based.
        // Public GET /api/hulajnogi ignores tokens, as in node-api.
        boolean bearerPath = path.equals("/api/jwt/me")
                || (!SAFE_METHODS.contains(req.getMethod()) && isUnder(path, "/api/hulajnogi"));
        String authorization = req.getHeader("Authorization");
        if (bearerPath && authorization != null && authorization.startsWith("Bearer ")) {
            authenticateBearer(req, authorization.substring(7));
            return;
        }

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
     * Checks a Bearer token and stores the user in {@link #JWT_USER}. The role and blocked flag come from the
     * database, not the token, so changes apply at the next request.
     */
    private void authenticateBearer(HttpServletRequest req, String token) throws SQLException {
        if (token.isEmpty() || token.chars().anyMatch(Character::isWhitespace)) throw ApiException.nieprawidlowyToken();
        int id;
        try {
            id = JwtService.verify(token);
        } catch (JwtService.InvalidTokenException e) {
            throw ApiException.nieprawidlowyToken();
        } catch (IllegalStateException e) { // only JWT_SECRET_B64 missing/invalid: a server fault, not the client's
            req.getServletContext().log("Brak lub niepoprawny JWT_SECRET_B64", e);
            throw ApiException.bladSerwera();
        }
        UserStatusRepository.State state = users.state(id).orElseThrow(ApiException::niezalogowany);
        if (state.zablokowany()) throw ApiException.brakUprawnien("Twoje konto zostało zablokowane.");
        String rola = CurrentUser.rolaFor(state.uprawnienia());
        if (rola == null) throw ApiException.niezalogowany();
        req.setAttribute(JWT_USER, new CurrentUser(id, state.login(), rola));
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
