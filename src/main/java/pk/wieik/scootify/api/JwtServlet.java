package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.auth.JwtService;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.repository.UserRepository.UserAccount;
import pk.wieik.scootify.service.AuthService;
import pk.wieik.scootify.service.AuthService.LoginRequest;

import java.util.List;

/**
 * Course stage 4, part C: {@code /api/jwt/login} issues an HS256 access token, {@code /api/jwt/me} returns the user
 * it belongs to. Bearer tokens are accepted by {@link ApiSecurityFilter} only on course paths; sessions stay on
 * {@code /api/auth}.
 */
@WebServlet("/api/jwt/*")
public class JwtServlet extends ApiServlet {
    private final AuthService auth = new AuthService();
    private final UserRepository users = new UserRepository();

    public record TokenResponse(String accessToken, String tokenType, int expiresIn, UserDto user) {}

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        action(req, "me");
        if (!(req.getAttribute(ApiSecurityFilter.JWT_USER) instanceof CurrentUser jwt)) throw ApiException.niezalogowany();
        UserAccount account = users.findById(jwt.id()).orElseThrow(ApiException::niezalogowany);
        Json.write(resp, 200, UserDto.from(account));
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        action(req, "login");
        UserAccount account = auth.login(Json.read(req, LoginRequest.class));
        String token = JwtService.issue(account.id(), account.uprawnienia());
        Json.write(resp, 200, new TokenResponse(token, "Bearer", JwtService.VALID_SECONDS, UserDto.from(account)));
    }

    /** The single path segment after {@code /api/jwt}; 404 unless it is one of {@code allowed}. */
    private static void action(HttpServletRequest req, String... allowed) {
        List<String> segments = pathSegments(req);
        if (segments.size() != 1) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        String segment = segments.get(0);
        if (List.of(allowed).contains(segment)) return;
        boolean known = List.of("login", "me").contains(segment);
        throw known ? ApiException.metodaNiedozwolona() : ApiException.nieZnaleziono("Nie znaleziono zasobu.");
    }
}
