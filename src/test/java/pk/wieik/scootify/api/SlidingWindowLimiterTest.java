package pk.wieik.scootify.api;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SlidingWindowLimiterTest {
    @Test
    void blocksAfterMaxWithinWindowAndRecoversAfterIt() {
        var limiter = new SlidingWindowLimiter(2, 1000);
        assertTrue(limiter.tryAcquire(0));
        assertTrue(limiter.tryAcquire(500));
        assertFalse(limiter.tryAcquire(999));
        assertFalse(limiter.tryAcquire(999)); // rejected attempts are not recorded
        assertTrue(limiter.tryAcquire(1000)); // first event has left the window
        assertFalse(limiter.tryAcquire(1001));
        assertTrue(limiter.tryAcquire(1500));
    }
}
