package pk.wieik.scootify.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import java.util.Optional;

/** Reads the session attributes set at login (stage 1): {@code userId}, {@code login}, {@code uprawnienia}. */
public final class Sessions {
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
}
