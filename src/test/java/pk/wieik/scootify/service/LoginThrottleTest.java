package pk.wieik.scootify.service;

import org.junit.jupiter.api.Test;
import pk.wieik.scootify.api.ApiException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginThrottleTest {
    private static class MutableClock extends Clock {
        long now = 1_000_000;

        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return Instant.ofEpochMilli(now); }
    }

    private final MutableClock clock = new MutableClock();
    private final LoginThrottle throttle = new LoginThrottle(5, Duration.ofMinutes(10), clock);

    @Test
    void locksAfterFiveFailuresAndReleasesAfterWindow() {
        for (int i = 0; i < 4; i++) {
            throttle.checkAllowed("u:1");
            throttle.recordFailure("u:1");
        }
        assertDoesNotThrow(() -> throttle.checkAllowed("u:1"));
        throttle.recordFailure("u:1");

        ApiException e = assertThrows(ApiException.class, () -> throttle.checkAllowed("u:1"));
        assertEquals(429, e.status());
        assertEquals("ZA_DUZO_ZAPYTAN", e.kod());
        assertDoesNotThrow(() -> throttle.checkAllowed("u:2"), "other keys are unaffected");

        clock.now += Duration.ofMinutes(10).toMillis() + 1;
        assertDoesNotThrow(() -> throttle.checkAllowed("u:1"));
    }

    @Test
    void failuresOutsideWindowDontCount() {
        for (int i = 0; i < 4; i++) throttle.recordFailure("k");
        clock.now += Duration.ofMinutes(11).toMillis();
        throttle.recordFailure("k");
        assertDoesNotThrow(() -> throttle.checkAllowed("k"));
    }

    @Test
    void resetClearsFailures() {
        for (int i = 0; i < 5; i++) throttle.recordFailure("k");
        throttle.reset("k");
        assertDoesNotThrow(() -> throttle.checkAllowed("k"));
    }
}
