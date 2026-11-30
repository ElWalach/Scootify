package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import pk.wieik.scootify.service.PricingCalculator.Breakdown;
import pk.wieik.scootify.service.PricingCalculator.Entitlements;
import pk.wieik.scootify.service.PricingCalculator.Tariff;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PricingCalculatorTest {
    private static final Tariff TARIFF = new Tariff(new BigDecimal("2.99"), new BigDecimal("0.59"));
    private static final Entitlements NO_PACKAGE_SUBSCRIPTION = Entitlements.NONE;

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }

    @ParameterizedTest
    @CsvSource({"0,1", "1,1", "59,1", "60,1", "61,2", "119,2", "120,2", "121,3", "3600,60", "3601,61", "-5,1"})
    void minutesAreStartedMinutesWithMinimumOne(long seconds, int minutes) {
        assertEquals(minutes, PricingCalculator.billableMinutes(seconds));
    }

    @ParameterizedTest
    @CsvSource({
            // seconds, expected razem for the minute plan (unlock 2.99 + minutes * 0.59)
            "30,3.58", "60,3.58", "61,4.17", "600,8.89", "601,9.48", "3600,38.39"})
    void minutePlan(long seconds, String razem) {
        Breakdown b = PricingCalculator.calculate(seconds, TARIFF, NO_PACKAGE_SUBSCRIPTION, false);
        assertEquals(bd(razem), b.razem());
        assertEquals(bd("2.99"), b.odblokowanie());
        assertEquals(0, b.zPakietu());
        assertEquals(bd("0.00"), b.rabat());
    }

    @Test
    void packageCoveringTheWholeRideMakesItFree() {
        Breakdown b = PricingCalculator.calculate(600, TARIFF, new Entitlements(60, false, 0), false);
        assertEquals(10, b.minuty());
        assertEquals(10, b.zPakietu());
        assertEquals(bd("0.00"), b.odblokowanie());
        assertEquals(bd("0.00"), b.razem());
    }

    @Test
    void packageRunningOutMidRideChargesTheRestAtMinuteRateWithoutUnlockFee() {
        Breakdown b = PricingCalculator.calculate(35 * 60, TARIFF, new Entitlements(20, false, 0), false);
        assertEquals(35, b.minuty());
        assertEquals(20, b.zPakietu());
        assertEquals(bd("0.00"), b.odblokowanie());
        assertEquals(bd("8.85"), b.razem()); // 15 * 0.59
    }

    @Test
    void unlimitedPackageCoversAnyRide() {
        Breakdown b = PricingCalculator.calculate(500 * 60, TARIFF, new Entitlements(PricingCalculator.UNLIMITED, false, 0), false);
        assertEquals(500, b.zPakietu());
        assertEquals(bd("0.00"), b.razem());
    }

    @Test
    void subscriptionGivesFreeMinutesThenTenPercentOff() {
        Breakdown b = PricingCalculator.calculate(40 * 60, TARIFF, new Entitlements(0, true, 30), false);
        assertEquals(30, b.zAbonamentu());
        assertEquals(bd("0.00"), b.odblokowanie());
        assertEquals(bd("0.59"), b.rabat()); // 10 * 0.59 = 5.90, 10 % = 0.59
        assertEquals(bd("5.31"), b.razem());
    }

    @Test
    void subscriptionWithinTheFreeAllowanceCostsNothing() {
        Breakdown b = PricingCalculator.calculate(30 * 60, TARIFF, new Entitlements(0, true, 30), false);
        assertEquals(bd("0.00"), b.razem());
        assertEquals(bd("0.00"), b.rabat());
    }

    @Test
    void subscriptionAllowanceAlreadyUsedTodayStillGetsDiscountAndFreeUnlock() {
        Breakdown b = PricingCalculator.calculate(10 * 60, TARIFF, new Entitlements(0, true, 0), false);
        assertEquals(0, b.zAbonamentu());
        assertEquals(bd("0.00"), b.odblokowanie());
        assertEquals(bd("0.59"), b.rabat());
        assertEquals(bd("5.31"), b.razem());
    }

    @Test
    void subscriptionAllowanceIsUsedBeforePackageMinutes() {
        Breakdown b = PricingCalculator.calculate(50 * 60, TARIFF, new Entitlements(15, true, 30), false);
        assertEquals(30, b.zAbonamentu());
        assertEquals(15, b.zPakietu());
        assertEquals(bd("0.30"), b.rabat()); // 5 paid minutes: 2.95, 10 % = 0.295 -> 0.30
        assertEquals(bd("2.65"), b.razem());
    }

    @Test
    void discountIsRoundedHalfUp() {
        Tariff cheap = new Tariff(bd("1.00"), bd("0.45"));
        Breakdown b = PricingCalculator.calculate(60, cheap, new Entitlements(0, true, 0), false);
        assertEquals(bd("0.05"), b.rabat()); // 0.045 -> 0.05
        assertEquals(bd("0.40"), b.razem());
    }

    @Test
    void outOfZoneFeeIsAddedAndNeverDiscounted() {
        Breakdown plain = PricingCalculator.calculate(600, TARIFF, NO_PACKAGE_SUBSCRIPTION, true);
        assertEquals(bd("20.00"), plain.oplataDodatkowa());
        assertEquals(bd("28.89"), plain.razem());
        assertEquals(bd("8.89"), plain.przejazd());

        Breakdown subscriber = PricingCalculator.calculate(600, TARIFF, new Entitlements(0, true, 30), true);
        assertEquals(bd("20.00"), subscriber.razem());
    }

    @Test
    void freeTariffCostsNothingButTheFee() {
        Tariff free = new Tariff(BigDecimal.ZERO, BigDecimal.ZERO);
        assertEquals(bd("0.00"), PricingCalculator.calculate(900, free, NO_PACKAGE_SUBSCRIPTION, false).razem());
        assertEquals(bd("20.00"), PricingCalculator.calculate(900, free, NO_PACKAGE_SUBSCRIPTION, true).razem());
    }
}
