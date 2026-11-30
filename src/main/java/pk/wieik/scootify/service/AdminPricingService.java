package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;
import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.repository.PricingRepository;
import pk.wieik.scootify.repository.PricingRepository.AdminEntry;
import pk.wieik.scootify.repository.PricingRepository.Values;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Admin price list ({@code /api/admin/pricing}). Validates every field, enforces the rules that span entries
 * (one featured entry, last active minute tariff, type change after a purchase) inside one transaction.
 */
public class AdminPricingService {
    /** Body of POST and PUT; absent optional fields take their defaults (see api.md). */
    public record PricingInput(String nazwa, String typ, Double cena, Double oplataOdblokowanie, Integer minuty,
                               Integer waznoscDni, String opis, List<String> cechy, Boolean wyrozniony,
                               Boolean aktywny, Integer kolejnosc) {}

    static final String MINUTOWY = "minutowy";
    static final String PAKIET = "pakiet";
    static final String ABONAMENT = "abonament";
    static final Set<String> TYPES = Set.of(MINUTOWY, PAKIET, ABONAMENT);
    static final int MAX_NAME = 80;
    static final int MAX_DESCRIPTION = 500;
    static final int MAX_FEATURES = 10;
    static final int MAX_FEATURE = 120;
    static final double MAX_MONEY = 10_000;
    static final int MAX_MINUTES = 100_000;
    static final int MAX_VALIDITY_DAYS = 3_650;
    static final int MAX_ORDER = 1_000;

    private final PricingRepository pricing;

    public AdminPricingService() {
        this(new PricingRepository());
    }

    public AdminPricingService(PricingRepository pricing) {
        this.pricing = pricing;
    }

    public List<AdminEntry> list() throws SQLException {
        return pricing.findAllAdmin();
    }

    public AdminEntry create(PricingInput in) throws SQLException {
        Values v = validate(in);
        return Tx.run(c -> {
            if (v.wyrozniony()) pricing.clearFeatured(c, 0);
            int id = pricing.insert(c, v);
            return pricing.findAdmin(c, id).orElseThrow();
        });
    }

    public AdminEntry update(int id, PricingInput in) throws SQLException {
        Values v = validate(in);
        return Tx.run(c -> {
            AdminEntry current = find(c, id);
            if (!current.typ().equals(v.typ()) && pricing.wasBought(c, id)) {
                String msg = "Nie można zmienić typu – ten element cennika został już kupiony.";
                throw ApiException.konflikt(msg, Map.of("typ", msg));
            }
            checkLastActiveMinuteTariff(c, current, v.typ(), v.aktywny());
            if (v.wyrozniony()) pricing.clearFeatured(c, id);
            pricing.update(c, id, v);
            return pricing.findAdmin(c, id).orElseThrow();
        });
    }

    /** PATCH {@code {aktywny}}: switches an entry on or off. */
    public AdminEntry setActive(int id, boolean aktywny) throws SQLException {
        return Tx.run(c -> {
            AdminEntry current = find(c, id);
            if (current.aktywny() == aktywny) return current;
            checkLastActiveMinuteTariff(c, current, current.typ(), aktywny);
            pricing.setActive(c, id, aktywny);
            return pricing.findAdmin(c, id).orElseThrow();
        });
    }

    /**
     * Without an active {@code minutowy} entry rides would be free, so the last one cannot be deactivated or turned
     * into another type. Called inside the transaction, before the change is written.
     */
    private void checkLastActiveMinuteTariff(Connection c, AdminEntry current, String newTyp, boolean newAktywny)
            throws SQLException {
        boolean wasActiveMinute = current.typ().equals(MINUTOWY) && current.aktywny();
        boolean staysActiveMinute = newTyp.equals(MINUTOWY) && newAktywny;
        if (wasActiveMinute && !staysActiveMinute && pricing.activeMinuteTariffsExcept(c, current.id()) == 0) {
            String field = newAktywny ? "typ" : "aktywny";
            String msg = "To ostatnia aktywna taryfa minutowa – bez niej przejazdy byłyby bezpłatne.";
            throw ApiException.konflikt(msg, Map.of(field, msg));
        }
    }

    private AdminEntry find(Connection c, int id) throws SQLException {
        return pricing.findAdmin(c, id).orElseThrow(() -> ApiException.nieZnaleziono("Nie znaleziono elementu cennika."));
    }

    // ---- validation ------------------------------------------------------------------------------------------

    /** Field-level rules for POST and PUT; nothing touches the database here. */
    static Values validate(PricingInput in) {
        Map<String, String> errors = new LinkedHashMap<>();

        String nazwa = trimToNull(in.nazwa());
        if (nazwa == null) {
            errors.put("nazwa", "Nazwa jest wymagana.");
        } else if (nazwa.length() > MAX_NAME) {
            errors.put("nazwa", "Maksymalnie " + MAX_NAME + " znaków.");
        }

        String typ = in.typ();
        if (typ == null) {
            errors.put("typ", "Typ jest wymagany.");
        } else if (!TYPES.contains(typ)) {
            errors.put("typ", "Dozwolone wartości: " + String.join(", ", TYPES) + ".");
        }

        if (in.cena() == null) errors.put("cena", "Cena jest wymagana.");
        checkMoney(errors, "cena", in.cena());
        double oplata = in.oplataOdblokowanie() == null ? 0 : in.oplataOdblokowanie();
        checkMoney(errors, "oplataOdblokowanie", in.oplataOdblokowanie());

        Integer minuty = in.minuty();
        Integer waznosc = in.waznoscDni();
        if (typ != null && TYPES.contains(typ)) {
            if (typ.equals(PAKIET)) {
                positive(errors, "minuty", minuty, MAX_MINUTES, "Dla pakietu podaj liczbę minut od 1 do "
                        + MAX_MINUTES + ".");
            } else {
                notApplicable(errors, "minuty", minuty);
            }
            if (typ.equals(MINUTOWY)) {
                notApplicable(errors, "waznoscDni", waznosc);
            } else {
                positive(errors, "waznoscDni", waznosc, MAX_VALIDITY_DAYS, "Podaj ważność od 1 do "
                        + MAX_VALIDITY_DAYS + " dni.");
            }
        }

        String opis = trimToNull(in.opis());
        if (opis != null && opis.length() > MAX_DESCRIPTION) {
            errors.put("opis", "Maksymalnie " + MAX_DESCRIPTION + " znaków.");
        }

        List<String> cechy = new ArrayList<>();
        if (in.cechy() != null) {
            if (in.cechy().size() > MAX_FEATURES) {
                errors.put("cechy", "Maksymalnie " + MAX_FEATURES + " cech.");
            }
            for (String feature : in.cechy()) {
                String f = trimToNull(feature);
                if (f == null) {
                    errors.put("cechy", "Każda cecha musi mieć treść.");
                    break;
                }
                if (f.length() > MAX_FEATURE) {
                    errors.put("cechy", "Cecha może mieć maksymalnie " + MAX_FEATURE + " znaków.");
                    break;
                }
                cechy.add(f);
            }
        }

        Integer kolejnosc = in.kolejnosc() == null ? 0 : in.kolejnosc();
        if (kolejnosc < 0 || kolejnosc > MAX_ORDER) {
            errors.put("kolejnosc", "Kolejność musi być liczbą od 0 do " + MAX_ORDER + ".");
        }

        if (!errors.isEmpty()) throw ApiException.walidacja("Nieprawidłowe dane elementu cennika.", errors);
        return new Values(nazwa, typ, in.cena(), oplata, minuty, waznosc, opis, List.copyOf(cechy),
                in.wyrozniony() != null && in.wyrozniony(), in.aktywny() == null || in.aktywny(), kolejnosc);
    }

    /** Finite, not negative, at most {@link #MAX_MONEY} and at most two decimal places. */
    private static void checkMoney(Map<String, String> errors, String field, Double value) {
        if (value == null || errors.containsKey(field)) return;
        if (!Double.isFinite(value) || value < 0 || value > MAX_MONEY) {
            errors.put(field, "Kwota musi być liczbą od 0 do " + (long) MAX_MONEY + ".");
        } else if (BigDecimal.valueOf(value).stripTrailingZeros().scale() > 2) {
            errors.put(field, "Kwota może mieć najwyżej 2 miejsca po przecinku.");
        }
    }

    private static void positive(Map<String, String> errors, String field, Integer value, int max, String message) {
        if (value == null) {
            errors.put(field, message);
        } else if (value < 1 || value > max) {
            errors.put(field, message);
        }
    }

    private static void notApplicable(Map<String, String> errors, String field, Integer value) {
        if (value != null) errors.put(field, "Pole nie dotyczy tego typu – pozostaw je puste.");
    }

    private static String trimToNull(String s) {
        if (s == null) return null;
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
