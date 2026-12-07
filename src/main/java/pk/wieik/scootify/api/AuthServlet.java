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

import java.util.List;

/** {@code /api/auth/register|login|logout|me}. Sessions use the stage-1 attributes read by {@link Sessions}. */
@WebServlet("/api/auth/*")
public class AuthServlet extends ApiServlet {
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
                Sessions.start(req, resp, account, false);
                Json.write(resp, 201, UserDto.from(account));
            }
            case "login" -> {
                LoginRequest login = Json.read(req, LoginRequest.class);
                UserAccount account = auth.login(login);
                Sessions.start(req, resp, account, Boolean.TRUE.equals(login.zapamietaj()));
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
}
