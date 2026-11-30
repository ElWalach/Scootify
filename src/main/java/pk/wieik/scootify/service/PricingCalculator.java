package pk.wieik.scootify.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure price of a ride. Minutes are started minutes ({@code ceil(seconds / 60)}, at least 1). A subscription covers
 * its daily allowance first, then package minutes cover the rest, and what remains is paid at the minute rate (with
 * the subscription's 10 % off). The unlock fee is waived while the user holds a package or a subscription. All amounts
 * are PLN rounded HALF_UP to 2 decimals. The out-of-zone fee is added on top and is never discounted.
 */
public final class PricingCalculator {
    public static final int SUBSCRIPTION_FREE_MINUTES_PER_DAY = 30;
    public static final BigDecimal SUBSCRIPTION_DISCOUNT = new BigDecimal("0.10");
    public static final BigDecimal OUT_OF_ZONE_FEE = new BigDecimal("20.00");
    /** {@link Entitlements#packageMinutes()} for a package without a minute limit. */
    public static final int UNLIMITED = Integer.MAX_VALUE;

    private PricingCalculator() {}

    /** The active {@code minutowy} price-list entry. */
    public record Tariff(BigDecimal odblokowanie, BigDecimal stawka) {}

    /**
     * What the user has bought: {@code packageMinutes} left over all valid packages, and, for a subscriber, the part
     * of today's free allowance not used yet.
     */
    public record Entitlements(int packageMinutes, boolean subscription, int subscriptionFreeLeft) {
        public static final Entitlements NONE = new Entitlements(0, false, 0);
    }

    /** {@code zAbonamentu} + {@code zPakietu} are the minutes that cost nothing; the rest is {@code minuty - …}. */
    public record Breakdown(BigDecimal odblokowanie, int minuty, BigDecimal stawka, int zAbonamentu, int zPakietu,
                            BigDecimal rabat, BigDecimal oplataDodatkowa, BigDecimal razem) {
        /** Everything except the out-of-zone fee (what the {@code przejazd} transaction books). */
        public BigDecimal przejazd() {
            return razem.subtract(oplataDodatkowa);
        }
    }

    public static int billableMinutes(long seconds) {
        return (int) Math.max(1, (Math.max(0, seconds) + 59) / 60);
    }

    public static Breakdown calculate(long seconds, Tariff tariff, Entitlements held, boolean outOfZone) {
        int minutes = billableMinutes(seconds);
        int fromSubscription = held.subscription() ? Math.min(minutes, Math.max(0, held.subscriptionFreeLeft())) : 0;
        int fromPackage = Math.min(minutes - fromSubscription, Math.max(0, held.packageMinutes()));
        int paid = minutes - fromSubscription - fromPackage;

        BigDecimal rate = money(tariff.stawka());
        BigDecimal gross = rate.multiply(BigDecimal.valueOf(paid)).setScale(2, RoundingMode.HALF_UP);
        BigDecimal discount = held.subscription() ? gross.multiply(SUBSCRIPTION_DISCOUNT).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO.setScale(2);
        boolean unlockWaived = held.subscription() || held.packageMinutes() > 0;
        BigDecimal unlock = unlockWaived ? BigDecimal.ZERO.setScale(2) : money(tariff.odblokowanie());
        BigDecimal penalty = outOfZone ? OUT_OF_ZONE_FEE : BigDecimal.ZERO.setScale(2);
        BigDecimal total = unlock.add(gross).subtract(discount).add(penalty);
        return new Breakdown(unlock, minutes, rate, fromSubscription, fromPackage, discount, penalty, total);
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
