package pk.wieik.scootify.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import pk.wieik.scootify.repository.UserRepository.UserAccount;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

/** Reads the session attributes set at login (stage 1): {@code userId}, {@code login}, {@code uprawnienia}. */
public final class Sessions {
    static final int DEFAULT_INACTIVITY_SECONDS = 20 * 60;
    static final int REMEMBER_ME_SECONDS = 14 * 24 * 60 * 60;

    private static final DateTimeFormatter EXPIRES =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);

    private Sessions() {}

    public static Optional<CurrentUser> currentUser(HttpServletRequest req) {
        HttpSession session = req.getSession(false);
        if (session == null) return Optional.empty();
        try {
            Object id = session.getAttribute("userId");
            Object login = session.getAttribute("login");
            Object uprawnienia = session.getAttribute("uprawnienia");
            if (!(id instanceof Integer userId) || !(login instanceof String name)
                    || !(uprawnienia instanceof Integer level)) {
                return Optional.empty();
            }
            String rola = CurrentUser.rolaFor(level);
            return rola == null ? Optional.empty() : Optional.of(new CurrentUser(userId, name, rola));
        } catch (IllegalStateException invalidated) {
            return Optional.empty();
        }
    }

    /** Current user or 401 NIEZALOGOWANY. */
    public static CurrentUser requireUser(HttpServletRequest req) {
        return currentUser(req).orElseThrow(ApiException::niezalogowany);
    }

    /** Replaces any existing session (new session id, no stale attributes) and logs {@code account} in. */
    public static void start(HttpServletRequest req, HttpServletResponse resp, UserAccount account,
                             boolean rememberMe) {
        HttpSession previous = req.getSession(false);
        if (previous != null) previous.invalidate();
        HttpSession session = req.getSession(true);
        session.setAttribute("userId", account.id());
        session.setAttribute("login", account.login());
        session.setAttribute("uprawnienia", account.uprawnienia());
        session.setMaxInactiveInterval(rememberMe ? REMEMBER_ME_SECONDS : DEFAULT_INACTIVITY_SECONDS);
        if (rememberMe) {
            // Tomcat's own cookie is a browser-session cookie; a later Set-Cookie with the same name and path
            // makes it persistent so the 14-day server-side timeout survives a browser restart. Expires rather
            // than Max-Age: equivalent for browsers, and the JDK test client mangles Max-Age cookies.
            String path = req.getContextPath().isEmpty() ? "/" : req.getContextPath();
            String cookieName = req.getServletContext().getSessionCookieConfig().getName();
            resp.addHeader("Set-Cookie", (cookieName == null ? "JSESSIONID" : cookieName) + "="
                    + session.getId() + "; Expires="
                    + EXPIRES.format(ZonedDateTime.now(ZoneOffset.UTC).plusSeconds(REMEMBER_ME_SECONDS)) + "; Path=" + path + "; HttpOnly"
                    + "; SameSite=Lax" + (req.isSecure() ? "; Secure" : ""));
        }
    }
}
