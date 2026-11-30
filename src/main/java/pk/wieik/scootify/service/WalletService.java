package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.api.Page;
import pk.wieik.scootify.api.PageRequest;
import pk.wieik.scootify.repository.WalletRepository;
import pk.wieik.scootify.repository.WalletRepository.ActivePackage;
import pk.wieik.scootify.repository.WalletRepository.PricingItem;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Map;

/** Wallet rules for {@code /api/me/wallet*} and {@code /api/me/transactions}; the payment gateway is simulated. */
public class WalletService {
    public record TopUpRequest(BigDecimal kwota) {}

    public record PackageRequest(Integer cennikId) {}

    public record PackageView(String nazwa, Integer pozostaleMinuty, String waznyDo) {}

    public record PaymentMethod(String typ, String ostatnie4) {}

    public record Wallet(double saldo, PackageView aktywnyPakiet, PaymentMethod metodaPlatnosci) {}

    public record Balance(double saldo) {}

    public record PurchaseResult(double saldo, PackageView aktywnyPakiet) {}

    public record TransactionItem(int id, String typ, double kwota, String opis, String utworzono) {}

    static final BigDecimal MIN_TOPUP = new BigDecimal("5");
    static final BigDecimal MAX_TOPUP = new BigDecimal("500");
    /** Fictional card shown in the wallet; there is no payment gateway. */
    static final PaymentMethod CARD = new PaymentMethod("karta", "4242");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ISO_LOCAL_DATE_TIME;

    private final WalletRepository wallet;
    private final Clock clock;

    public WalletService() {
        this(new WalletRepository(), Clock.system(ZoneId.of("Europe/Warsaw")));
    }

    public WalletService(WalletRepository wallet, Clock clock) {
        this.wallet = wallet;
        this.clock = clock;
    }

    public Wallet wallet(int userId) throws SQLException {
        double saldo = wallet.balance(userId).orElseThrow(ApiException::niezalogowany);
        return new Wallet(Money.round(saldo), activePackage(userId), CARD);
    }

    /** Adds 5.00–500.00 PLN (at most 2 decimals) to the balance. */
    public Balance topUp(int userId, TopUpRequest req) throws SQLException {
        BigDecimal amount = req == null ? null : req.kwota();
        if (amount == null) throw invalidAmount("Podaj kwotę doładowania.");
        if (amount.stripTrailingZeros().scale() > 2) throw invalidAmount("Kwota może mieć co najwyżej 2 miejsca po przecinku.");
        if (amount.compareTo(MIN_TOPUP) < 0 || amount.compareTo(MAX_TOPUP) > 0) {
            throw invalidAmount("Kwota doładowania musi mieścić się w przedziale od 5 do 500 zł.");
        }
        double saldo = wallet.topUp(userId, amount.setScale(2, RoundingMode.HALF_UP),
                "Doładowanie kartą •••• " + CARD.ostatnie4(), now());
        return new Balance(Money.round(saldo));
    }

    /** Buys a {@code pakiet}/{@code abonament} from the balance: 404 unknown, 400 wrong type, 409 BRAK_SRODKOW. */
    public PurchaseResult buyPackage(int userId, PackageRequest req) throws SQLException {
        if (req == null || req.cennikId() == null) {
            throw ApiException.walidacja("Wybierz pakiet.", Map.of("cennikId", "Pakiet jest wymagany."));
        }
        PricingItem item = wallet.findPricing(req.cennikId()).filter(PricingItem::aktywny)
                .orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono pakietu."));
        if (!item.typ().equals("pakiet") && !item.typ().equals("abonament")) {
            throw ApiException.walidacja("Ten element cennika nie jest pakietem.",
                    Map.of("cennikId", "Można kupić tylko pakiet lub abonament."));
        }
        LocalDateTime now = LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
        String validUntil = item.waznoscDni() == null ? null : TIMESTAMP.format(now.plusDays(item.waznoscDni()));
        double saldo = wallet.buyPackage(userId, item, TIMESTAMP.format(now), validUntil)
                .orElseThrow(() -> new ApiException(409, "BRAK_SRODKOW",
                        "Brak wystarczających środków. Doładuj portfel i spróbuj ponownie.", Map.of()));
        return new PurchaseResult(Money.round(saldo), activePackage(userId));
    }

    public Page<TransactionItem> transactions(int userId, PageRequest page) throws SQLException {
        var items = wallet.transactions(userId, page.offset(), page.liczba()).stream()
                .map(t -> new TransactionItem(t.id(), t.typ(), Money.round(t.kwota()), t.opis(), t.utworzono()))
                .toList();
        return Page.of(items, page, wallet.countTransactions(userId));
    }

    private PackageView activePackage(int userId) throws SQLException {
        ActivePackage p = wallet.activePackage(userId, now()).orElse(null);
        return p == null ? null : new PackageView(p.nazwa(), p.pozostaleMinuty(), p.waznyDo());
    }

    private String now() {
        return TIMESTAMP.format(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
    }

    private static ApiException invalidAmount(String message) {
        return ApiException.walidacja(message, Map.of("kwota", message));
    }
}
