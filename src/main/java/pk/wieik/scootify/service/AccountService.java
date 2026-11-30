package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.repository.AccountRepository;
import pk.wieik.scootify.repository.AccountRepository.Profile;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/** Self-service profile and password changes for {@code PATCH /api/me} and {@code POST /api/me/password}. */
public class AccountService {
    public record ProfileRequest(String imieNazwisko, String email, String telefon, Boolean powiadomienia) {}

    public record PasswordRequest(String obecne, String nowe, String nowe2) {}

    private final AccountRepository accounts;
    private final LoginThrottle throttle;

    public AccountService() {
        this(new AccountRepository(), new LoginThrottle());
    }

    public AccountService(AccountRepository accounts, LoginThrottle throttle) {
        this.accounts = accounts;
        this.throttle = throttle;
    }

    /** Applies the provided fields (same rules as registration); 400 invalid or empty, 409 duplicate e-mail. */
    public void updateProfile(int userId, ProfileRequest req) throws SQLException {
        if (req == null || (req.imieNazwisko() == null && req.email() == null && req.telefon() == null
                && req.powiadomienia() == null)) {
            throw ApiException.walidacja("Podaj co najmniej jedno pole do zmiany.");
        }
        Map<String, String> errors = new LinkedHashMap<>();
        if (req.imieNazwisko() != null) putIfError(errors, "imieNazwisko", AuthService.nameError(req.imieNazwisko()));
        if (req.email() != null) putIfError(errors, "email", AuthService.emailError(req.email()));
        if (req.telefon() != null) putIfError(errors, "telefon", AuthService.phoneError(req.telefon()));
        if (!errors.isEmpty()) throw ApiException.walidacja("Popraw zaznaczone pola.", errors);

        Profile current = accounts.findProfile(userId).orElseThrow(ApiException::niezalogowany);
        String email = req.email() == null ? current.email() : req.email().trim().toLowerCase(Locale.ROOT);
        ApiException taken = ApiException.konflikt("Konto z tym adresem e-mail już istnieje.",
                Map.of("email", "Ten adres e-mail jest już zajęty."));
        if (req.email() != null && accounts.emailTakenByOther(userId, email)) throw taken;
        Profile updated = new Profile(
                req.imieNazwisko() == null ? current.imieNazwisko() : req.imieNazwisko().trim(), email,
                req.telefon() == null ? current.telefon() : req.telefon().trim(),
                req.powiadomienia() == null ? current.powiadomienia() : req.powiadomienia());
        try {
            accounts.updateProfile(userId, updated);
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) throw taken; // lost a race
            throw e;
        }
    }

    /** Verifies {@code obecne} and stores the new hash. Wrong current password → 400 on field {@code obecne}. */
    public void changePassword(int userId, PasswordRequest req) throws SQLException {
        if (req == null) throw ApiException.walidacja("Brak treści żądania.");
        Map<String, String> errors = new LinkedHashMap<>();
        if (req.obecne() == null || req.obecne().isEmpty()) errors.put("obecne", "Podaj obecne hasło.");
        putIfError(errors, "nowe", AuthService.passwordError(req.nowe()));
        if (!errors.containsKey("nowe") && req.nowe().equals(req.obecne())) {
            errors.put("nowe", "Nowe hasło musi różnić się od obecnego.");
        }
        if (req.nowe() == null || !req.nowe().equals(req.nowe2())) errors.put("nowe2", "Hasła nie są takie same.");
        if (!errors.isEmpty()) throw ApiException.walidacja("Popraw zaznaczone pola.", errors);

        String key = "pw:" + userId;
        throttle.checkAllowed(key);
        String hash = accounts.findPasswordHash(userId).orElseThrow(ApiException::niezalogowany);
        if (req.obecne().length() > AuthService.MAX_PASSWORD_LENGTH || !PasswordUtil.verifyPassword(req.obecne(), hash)) {
            throttle.recordFailure(key);
            throw ApiException.walidacja("Obecne hasło jest nieprawidłowe.", Map.of("obecne", "Obecne hasło jest nieprawidłowe."));
        }
        throttle.reset(key);
        accounts.updatePasswordHash(userId, PasswordUtil.hashPassword(req.nowe()));
    }

    private static void putIfError(Map<String, String> errors, String field, String error) {
        if (error != null) errors.put(field, error);
    }
}
