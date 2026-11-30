package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.CurrentUser;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.auth.PasswordUtil;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.AdminUserRepository;
import pk.wieik.scootify.repository.AdminUserRepository.Account;
import pk.wieik.scootify.repository.AdminUserRepository.Filter;
import pk.wieik.scootify.repository.AdminUserRepository.RideRow;
import pk.wieik.scootify.repository.AdminUserRepository.Row;
import pk.wieik.scootify.repository.AdminUserRepository.TransactionTotals;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Admin user management ({@code /api/admin/users}): listing, detail, create, block/role change and delete.
 * Safety rules: nobody changes their own block or role or deletes themselves; the last active administrator cannot
 * be blocked, demoted or deleted; blocking is refused while the user has a running ride.
 */
public class AdminUserService {
    static final int MAX_QUERY = 100;
    static final int DETAIL_RIDES = 10;
    static final int ADMIN_LEVEL = 2;
    static final Map<String, Integer> ROLE_LEVELS = Map.of(
            CurrentUser.KLIENT, 0, CurrentUser.SERWISANT, 1, CurrentUser.ADMINISTRATOR, ADMIN_LEVEL);
    static final String ROLE_VALUES = "Dozwolone wartości: klient, serwisant, administrator.";
    static final String HISTORY_MESSAGE = "Użytkownik ma historię – zablokuj konto zamiast usuwać.";

    /** Raw query parameters (strings straight from the request; any may be null). */
    public record Params(String q, String rola, String zablokowany) {}

    /** {@code User} plus ride statistics (list items and the top of the detail). */
    public record AdminUser(int id, String login, String imieNazwisko, String email, String telefon, String rola,
                            double saldo, boolean zablokowany, String utworzono, int liczbaPrzejazdow,
                            String ostatniPrzejazd) {}

    public record RideItem(int id, String rozpoczecie, String zakonczenie, String status, double koszt,
                           Hulajnoga hulajnoga) {}

    public record Hulajnoga(int id, String kodQr) {}

    public record TransactionSummary(int liczba, double suma, String ostatnia) {}

    /** Detail: the flat user fields, then the last rides and the transaction totals. */
    public record AdminUserDetail(int id, String login, String imieNazwisko, String email, String telefon, String rola,
                                  double saldo, boolean zablokowany, String utworzono, int liczbaPrzejazdow,
                                  String ostatniPrzejazd, List<RideItem> przejazdy, TransactionSummary transakcje) {}

    /** Validated by the servlet for types; semantic rules (lengths, formats, role values) are checked here. */
    public record CreateRequest(String imieNazwisko, String email, String telefon, String haslo, String rola) {}

    /** Partial update; at least one field must be set. */
    public record UpdateRequest(Boolean zablokowany, String rola) {}

    private final AdminUserRepository users;

    public AdminUserService() {
        this(new AdminUserRepository());
    }

    public AdminUserService(AdminUserRepository users) {
        this.users = users;
    }

    public Page<AdminUser> list(CurrentUser actor, Params params, PageRequest page) throws SQLException {
        requireAdmin(actor);
        Filter filter = filter(params);
        return users.read(c -> Page.of(
                users.findPage(c, filter, page.offset(), page.liczba()).stream()
                        .map(AdminUserService::toUser).toList(),
                page, users.count(c, filter)));
    }

    public AdminUserDetail detail(CurrentUser actor, int id) throws SQLException {
        requireAdmin(actor);
        return users.read(c -> {
            AdminUser user = toUser(users.findRow(c, id).orElseThrow(AdminUserService::notFound));
            List<RideItem> rides = users.recentRides(c, id, DETAIL_RIDES).stream()
                    .map(AdminUserService::toRide).toList();
            TransactionTotals totals = users.transactionTotals(c, id);
            return new AdminUserDetail(user.id(), user.login(), user.imieNazwisko(), user.email(), user.telefon(),
                    user.rola(), user.saldo(), user.zablokowany(), user.utworzono(), user.liczbaPrzejazdow(),
                    user.ostatniPrzejazd(), rides,
                    new TransactionSummary(totals.liczba(), Money.round(totals.suma()), totals.ostatnia()));
        });
    }

    /** Creates a konto with the given role (login = e-mail, like registration). 400 invalid, 409 e-mail taken. */
    public AdminUser create(CurrentUser actor, CreateRequest req) throws SQLException {
        requireAdmin(actor);
        if (req == null) throw ApiException.walidacja("Brak treści żądania.");
        Map<String, String> errors = new LinkedHashMap<>();
        putIfError(errors, "imieNazwisko", AuthService.nameError(req.imieNazwisko()));
        putIfError(errors, "email", AuthService.emailError(req.email()));
        putIfError(errors, "telefon", AuthService.phoneError(req.telefon()));
        putIfError(errors, "haslo", AuthService.passwordError(req.haslo()));
        Integer level = req.rola() == null ? null : ROLE_LEVELS.get(req.rola());
        if (req.rola() == null) {
            errors.put("rola", "Podaj rolę.");
        } else if (level == null) {
            errors.put("rola", ROLE_VALUES);
        }
        if (!errors.isEmpty()) throw ApiException.walidacja("Popraw zaznaczone pola.", errors);

        String email = req.email().trim().toLowerCase(Locale.ROOT);
        String name = req.imieNazwisko().trim();
        String phone = req.telefon().trim();
        int uprawnienia = level;
        String hash = PasswordUtil.hashPassword(req.haslo()); // slow: keep it outside the write transaction
        String now = Timestamps.nowText();
        ApiException taken = emailTaken();
        try {
            return users.inTransaction(c -> {
                if (users.emailOrLoginTaken(c, email)) throw taken;
                int id = users.insertUser(c, email, hash, name, phone, uprawnienia, now);
                return toUser(users.findRow(c, id).orElseThrow(AdminUserService::notFound));
            });
        } catch (SQLException e) {
            if (e.getMessage() != null && e.getMessage().contains("UNIQUE")) throw taken; // lost a race
            throw e;
        }
    }

    /**
     * Changes {@code zablokowany} and/or {@code rola} in one transaction. Blocking releases the user's reserved
     * scooters (with history) and is refused while a ride is running.
     */
    public AdminUser update(CurrentUser actor, int id, UpdateRequest req) throws SQLException {
        requireAdmin(actor);
        if (req == null || (req.zablokowany() == null && req.rola() == null)) {
            throw ApiException.walidacja("Podaj co najmniej jedno pole do zmiany.");
        }
        Integer level = null;
        if (req.rola() != null) {
            level = ROLE_LEVELS.get(req.rola());
            if (level == null) throw ApiException.walidacja("Nieprawidłowa rola.", Map.of("rola", ROLE_VALUES));
        }
        final Integer newLevel = level;
        boolean self = actor.id() == id;
        boolean block = Boolean.TRUE.equals(req.zablokowany());
        boolean demote = newLevel != null && newLevel != ADMIN_LEVEL;
        String now = Timestamps.nowText();

        return users.inTransaction(c -> {
            Account target = users.findAccount(c, id).orElseThrow(AdminUserService::notFound);
            if (self && (block || demote)) throw selfOperation();
            if ((block || demote) && target.aktywnyAdministrator() && users.countActiveAdmins(c) <= 1) {
                throw lastAdmin();
            }
            if (block) {
                if (users.countRunningRides(c, id) > 0) {
                    throw ApiException.konflikt("Użytkownik ma trwający przejazd – nie można zablokować konta.");
                }
                users.releaseReservations(c, id, actor.id(), now);
            }
            if (req.zablokowany() != null) users.setBlocked(c, id, req.zablokowany());
            if (newLevel != null) users.setRole(c, id, newLevel);
            return toUser(users.findRow(c, id).orElseThrow(AdminUserService::notFound));
        });
    }

    /** Deletes an account without any history (204); accounts with references get 409 and should be blocked. */
    public void delete(CurrentUser actor, int id) throws SQLException {
        requireAdmin(actor);
        if (actor.id() == id) throw selfOperation();
        users.inTransaction(c -> {
            Account target = users.findAccount(c, id).orElseThrow(AdminUserService::notFound);
            if (target.aktywnyAdministrator() && users.countActiveAdmins(c) <= 1) throw lastAdmin();
            if (users.countReferences(c, id) > 0) throw ApiException.konflikt(HISTORY_MESSAGE);
            users.deleteUser(c, id);
            return null;
        });
    }

    // ---- mapping and validation ----------------------------------------------------------------------------------

    static Filter filter(Params p) {
        Map<String, String> errors = new LinkedHashMap<>();
        String q = blankToNull(p.q());
        if (q != null && q.length() > MAX_QUERY) {
            errors.put("q", "Fraza może mieć co najwyżej " + MAX_QUERY + " znaków.");
        }
        Integer level = null;
        String rola = blankToNull(p.rola());
        if (rola != null) {
            level = ROLE_LEVELS.get(rola);
            if (level == null) errors.put("rola", ROLE_VALUES);
        }
        Boolean blocked = null;
        String zablokowany = blankToNull(p.zablokowany());
        if (zablokowany != null) {
            if ("true".equals(zablokowany)) {
                blocked = true;
            } else if ("false".equals(zablokowany)) {
                blocked = false;
            } else {
                errors.put("zablokowany", "Dozwolone wartości: true, false.");
            }
        }
        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe parametry filtrowania.", errors);
        return new Filter(q, level, blocked);
    }

    static AdminUser toUser(Row row) {
        Account a = row.account();
        return new AdminUser(a.id(), a.login(), a.imieNazwisko(), a.email(), a.telefon(),
                CurrentUser.rolaFor(a.uprawnienia()), a.saldo(), a.zablokowany(), a.utworzono(),
                row.liczbaPrzejazdow(), row.ostatniPrzejazd());
    }

    private static RideItem toRide(RideRow r) {
        return new RideItem(r.id(), r.rozpoczecie(), r.zakonczenie(), r.status(), Money.round(r.koszt()),
                new Hulajnoga(r.hulajnogaId(), r.kodQr()));
    }

    private static void requireAdmin(CurrentUser actor) {
        if (actor == null || !actor.isAdministrator()) throw ApiException.brakUprawnien();
    }

    private static ApiException notFound() {
        return ApiException.nieZnaleziono("Nie znaleziono użytkownika.");
    }

    private static ApiException emailTaken() {
        return ApiException.konflikt("Konto z tym adresem e-mail już istnieje.",
                Map.of("email", "Ten adres e-mail jest już zajęty."));
    }

    private static ApiException selfOperation() {
        return new ApiException(409, "OPERACJA_NA_SOBIE",
                "Nie możesz zablokować, zdegradować ani usunąć własnego konta.", Map.of());
    }

    private static ApiException lastAdmin() {
        return ApiException.konflikt("Nie można zablokować, zdegradować ani usunąć ostatniego aktywnego administratora.");
    }

    private static void putIfError(Map<String, String> errors, String field, String error) {
        if (error != null) errors.put(field, error);
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
