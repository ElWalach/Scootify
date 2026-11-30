package pk.wieik.scootify.api;

import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pk.wieik.scootify.repository.AccountRepository;
import pk.wieik.scootify.repository.AccountRepository.Profile;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.repository.UserRepository.UserAccount;
import pk.wieik.scootify.service.AccountService;
import pk.wieik.scootify.service.AccountService.PasswordRequest;
import pk.wieik.scootify.service.AccountService.ProfileRequest;
import pk.wieik.scootify.service.RideHistoryService;
import pk.wieik.scootify.service.WalletService;
import pk.wieik.scootify.service.WalletService.PackageRequest;
import pk.wieik.scootify.service.WalletService.TopUpRequest;

import java.util.List;

/**
 * The logged-in user's own account: rides, wallet, transactions, profile, password. {@code /api/me/reports} and
 * {@code /api/me/last-scooter} are exact-path servlets of their own and win over this wildcard mapping.
 */
@WebServlet("/api/me/*")
public class MeServlet extends ApiServlet {
    private final RideHistoryService rides = new RideHistoryService();
    private final WalletService wallet = new WalletService();
    private final AccountService account = new AccountService();
    private final UserRepository users = new UserRepository();
    private final AccountRepository profiles = new AccountRepository();

    /** The {@code User} object plus {@code powiadomienia}. */
    public record ProfileDto(int id, String login, String imieNazwisko, String email, String telefon, String rola,
                             double saldo, boolean zablokowany, String utworzono, boolean powiadomienia) {}

    @Override
    protected void handleGet(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        int userId = Sessions.requireUser(req).id();
        switch (route(req)) {
            case "" -> Json.write(resp, 200, profile(userId));
            case "rides" -> Json.write(resp, 200, rides.history(userId, req.getParameter("okres"), PageRequest.from(req)));
            case "wallet" -> Json.write(resp, 200, wallet.wallet(userId));
            case "transactions" -> Json.write(resp, 200, wallet.transactions(userId, PageRequest.from(req)));
            default -> throw ApiException.metodaNiedozwolona();
        }
    }

    @Override
    protected void handlePost(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        int userId = Sessions.requireUser(req).id();
        switch (route(req)) {
            case "wallet/topup" -> Json.write(resp, 200, wallet.topUp(userId, Json.read(req, TopUpRequest.class)));
            case "wallet/packages" ->
                    Json.write(resp, 201, wallet.buyPackage(userId, Json.read(req, PackageRequest.class)));
            case "password" -> {
                account.changePassword(userId, Json.read(req, PasswordRequest.class));
                req.changeSessionId(); // rotate the session id after a credential change
                Json.write(resp, 204, null);
            }
            default -> throw ApiException.metodaNiedozwolona();
        }
    }

    @Override
    protected void handlePatch(HttpServletRequest req, HttpServletResponse resp) throws Exception {
        int userId = Sessions.requireUser(req).id();
        if (!route(req).isEmpty()) throw ApiException.metodaNiedozwolona();
        account.updateProfile(userId, Json.read(req, ProfileRequest.class));
        Json.write(resp, 200, profile(userId));
    }

    /** {@code GET /api/me} and the answer of {@code PATCH /api/me}: the {@code User} object plus {@code powiadomienia}. */
    private ProfileDto profile(int userId) throws Exception {
        UserAccount a = users.findById(userId).orElseThrow(ApiException::niezalogowany);
        Profile p = profiles.findProfile(userId).orElseThrow(ApiException::niezalogowany);
        return new ProfileDto(a.id(), a.login(), a.imieNazwisko(), a.email(), a.telefon(),
                CurrentUser.rolaFor(a.uprawnienia()), a.saldo(), a.zablokowany(), a.utworzono(), p.powiadomienia());
    }

    private static final List<String> KNOWN = List.of("", "rides", "wallet", "wallet/topup", "wallet/packages",
            "transactions", "password");

    /** Normalised sub-path ({@code ""} for {@code /api/me}); 404 for unknown paths. */
    private static String route(HttpServletRequest req) {
        String path = String.join("/", pathSegments(req));
        if (!KNOWN.contains(path)) throw ApiException.nieZnaleziono("Nie znaleziono zasobu.");
        return path;
    }
}
