package pk.wieik.scootify.service;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money helpers: PLN amounts are computed as {@link BigDecimal} and rounded HALF_UP to 2 decimals. */
final class Money {
    private Money() {}

    /** Rounds a REAL read from SQLite to a 2-decimal amount (HALF_UP). */
    static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}
