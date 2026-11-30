package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.repository.UserRepository.UserAccount;
import pk.wieik.scootify.service.AuthService;
import pk.wieik.scootify.service.AuthService.LoginRequest;
import pk.wieik.scootify.service.AuthService.RegisterRequest;

import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** {@code /api/auth/register|login|logout|me}. Sessions use the stage-1 attributes read by {@link Sessions}. */
@WebServlet("/api/auth/*")
public class AuthServlet extends ApiServlet {
    static final int DEFAULT_INACTIVITY_SECONDS = 20 * 60;
    static final int REMEMBER_ME_SECONDS = 14 * 24 * 60 * 60;

    private static final DateTimeFormatter EXPIRES =
            DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US);

    private final AuthService auth = new AuthService();
    private final UserRepository users = new UserRepository();

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        action(req, "me");
        UserAccount account = users.findById(Sessions.requireUser(req).id()).orElseThrow(ApiException::niezalogowany);
        Json.write(resp, 200, UserDto.from(account));
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        switch (action(req, "register", "login", "logout")) {
            case "register" -> {
                UserAccount account = auth.register(Json.read(req, RegisterRequest.class));
                startSession(req, resp, account, false);
                Json.write(resp, 201, UserDto.from(account));
            }
            case "login" -> {
                LoginRequest login = Json.read(req, LoginRequest.class);
                UserAccount account = auth.login(login);
                startSession(req, resp, account, Boolean.TRUE.equals(login.zapamietaj()));
                Json.write(resp, 200, UserDto.from(account));
            }
            default -> { // logout is idempotent
                HttpSession session = req.getSession(false);
                if (session != null) session.invalidate();
                Json.write(resp, 204, null);
            }
        }
    }

    /** The single path segment after {@code /api/auth}; 404 unless it is one of {@code allowed}. */
    private static String action(HttpServletRequest req, String... allowed) {
        List<String> segments = pathSegments(req);
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        String segment = segments.get(0);
        if (List.of(allowed).contains(segment)) return segment;
        boolean known = List.of("register", "login", "logout", "me").contains(segment);
        throw known ? ApiException.metodaNiedozwolona() : ApiException.nieZnaleziono("Nie znaleziono zasobu.");
    }

    /** Replaces any existing session (new session id, no stale attributes) and logs {@code account} in. */
    private static void startSession(HttpServletRequest req, HttpServletResponse resp, UserAccount account,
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
