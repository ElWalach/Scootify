package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.repository.UserRepository;
import pk.wieik.scootify.repository.UserRepository.Credentials;
import pk.wieik.scootify.repository.UserRepository.UserAccount;

import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/** Registration and login rules for {@code /api/auth/*}. */
public class AuthService {
    public record RegisterRequest(String imieNazwisko, String email, String telefon, String haslo, String haslo2,
                                  Boolean akceptacjaRegulaminu, Boolean zgodaMarketing) {}

    public record LoginRequest(String login, String haslo, Boolean zapamietaj) {}

    static final int MIN_PASSWORD_LENGTH = 12; // stage-1 rule
    static final int MAX_PASSWORD_LENGTH = 128;
    static final int MAX_EMAIL_LENGTH = 120;
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern PHONE = Pattern.compile("^\\+?[0-9 ]{9,15}$");
    private static final ZoneId ZONE = ZoneId.of("Europe/Warsaw");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final UserRepository users;
    private final LoginThrottle throttle;
    private final Clock clock;

    public AuthService() {
        this(new UserRepository(), new LoginThrottle(), Clock.system(ZONE));
    }

    public AuthService(UserRepository users, LoginThrottle throttle, Clock clock) {
        this.users = users;
        this.throttle = throttle;
        this.clock = clock;
    }

    /** Creates a klient (login = e-mail, saldo 0). 400 on invalid fields, 409 if the e-mail is taken. */
    public UserAccount register(RegisterRequest req) throws SQLException {
        if (req == null) throw ApiException.walidacja("Brak treści żądania.");
        Map<String, String> errors = validate(req);
        if (!errors.isEmpty()) throw ApiException.walidacja("Popraw zaznaczone pola.", errors);

        String email = req.email().trim().toLowerCase(Locale.ROOT);
        ApiException taken = ApiException.konflikt("Konto z tym adresem e-mail już istnieje.",
                Map.of("email", "Ten adres e-mail jest już zajęty."));
        if (users.emailOrLoginTaken(email)) throw taken;
        String timestamp = TIMESTAMP.format(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
        try {
            int id = users.insertClient(email, PasswordUtil.hashPassword(req.haslo()), req.imieNazwisko().trim(),
                    req.telefon().trim(), Boolean.TRUE.equals(req.zgodaMarketing()), timestamp);
            return users.findById(id).orElseThrow(() -> new IllegalStateException("Nowy użytkownik zniknął"));
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) throw taken; // lost a race
            throw e;
        }
    }

    /** Verifies credentials (login or e-mail). 401 wrong data, 403 blocked, 429 too many failures. */
    public UserAccount login(LoginRequest req) throws SQLException {
        if (req == null) throw ApiException.walidacja("Brak treści żądania.");
        Map<String, String> errors = new LinkedHashMap<>();
        if (req.login() == null || req.login().isBlank()) errors.put("login", "Podaj login lub e-mail.");
        if (req.haslo() == null || req.haslo().isEmpty()) errors.put("haslo", "Podaj hasło.");
        if (!errors.isEmpty()) throw ApiException.walidacja("Uzupełnij login i hasło.", errors);

        String typed = req.login().trim();
        if (typed.length() > 254 || req.haslo().length() > MAX_PASSWORD_LENGTH) throw ApiException.nieprawidloweDane();
        Optional<Credentials> found = users.findCredentials(typed);
        // Key by account when it exists so that alternating login / e-mail doesn't dodge the limit.
        String key = found.map(c -> "u:" + c.account().id()).orElse("l:" + typed.toLowerCase(Locale.ROOT));
        throttle.checkAllowed(key);

        if (found.isEmpty() || !PasswordUtil.verifyPassword(req.haslo(), found.get().hash())) {
            throttle.recordFailure(key);
            throw ApiException.nieprawidloweDane();
        }
        throttle.reset(key);
        if (found.get().account().zablokowany()) throw ApiException.kontoZablokowane();
        return found.get().account();
    }

    /** Field errors for a registration request, keyed by JSON field name (empty = valid). */
    static Map<String, String> validate(RegisterRequest req) {
        Map<String, String> errors = new LinkedHashMap<>();
        putIfError(errors, "imieNazwisko", nameError(req.imieNazwisko()));
        putIfError(errors, "email", emailError(req.email()));
        putIfError(errors, "telefon", phoneError(req.telefon()));
        putIfError(errors, "haslo", passwordError(req.haslo()));
        if (!(req.haslo() == null ? "" : req.haslo()).equals(req.haslo2())) {
            errors.put("haslo2", "Hasła nie są takie same.");
        }
        if (!Boolean.TRUE.equals(req.akceptacjaRegulaminu())) {
            errors.put("akceptacjaRegulaminu", "Musisz zaakceptować regulamin.");
        }
        return errors;
    }

    // Per-field rules shared with profile editing (AccountService); null = valid.

    static String nameError(String value) {
        String name = value == null ? "" : value.trim();
        return name.length() < 3 || name.length() > 80 ? "Imię i nazwisko musi mieć od 3 do 80 znaków." : null;
    }

    static String emailError(String value) {
        String email = value == null ? "" : value.trim();
        if (!EMAIL.matcher(email).matches()) return "Podaj poprawny adres e-mail.";
        if (email.length() > MAX_EMAIL_LENGTH) {
            return "Adres e-mail może mieć maksymalnie " + MAX_EMAIL_LENGTH + " znaków.";
        }
        return null;
    }

    static String phoneError(String value) {
        String phone = value == null ? "" : value.trim();
        return PHONE.matcher(phone).matches() ? null
                : "Podaj poprawny numer telefonu (9–15 cyfr, opcjonalnie z „+”).";
    }

    static String passwordError(String value) {
        String password = value == null ? "" : value;
        if (password.length() < MIN_PASSWORD_LENGTH) {
            return "Hasło musi mieć co najmniej " + MIN_PASSWORD_LENGTH + " znaków.";
        }
        if (password.length() > MAX_PASSWORD_LENGTH) {
            return "Hasło może mieć maksymalnie " + MAX_PASSWORD_LENGTH + " znaków.";
        }
        return null;
    }

    private static void putIfError(Map<String, String> errors, String field, String error) {
        if (error != null) errors.put(field, error);
    }
}
