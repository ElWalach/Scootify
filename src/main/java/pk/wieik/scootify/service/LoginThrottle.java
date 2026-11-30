package pk.wieik.scootify.service;

import pk.wieik.scootify.api.ApiException;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory brute-force guard: after {@code maxFailures} failed attempts for one key within {@code window} further
 * attempts are rejected with 429 until the oldest failure leaves the window. State is per JVM and lost on restart.
 */
public class LoginThrottle {
    private static final int SWEEP_THRESHOLD = 1000;

    private final int maxFailures;
    private final long windowMillis;
    private final Clock clock;
    private final ConcurrentHashMap<String, List<Long>> failures = new ConcurrentHashMap<>();

    public LoginThrottle() {
        this(5, Duration.ofMinutes(10), Clock.systemUTC());
    }

    public LoginThrottle(int maxFailures, Duration window, Clock clock) {
        this.maxFailures = maxFailures;
        this.windowMillis = window.toMillis();
        this.clock = clock;
    }

    /** Throws 429 ZA_DUZO_ZAPYTAN if {@code key} is currently locked out. */
    public void checkAllowed(String key) {
        List<Long> recent = failures.get(key);
        if (recent != null && prune(recent).size() >= maxFailures) throw ApiException.zaDuzoZapytan("Zbyt wiele nieudanych prób logowania. Spróbuj ponownie za kilka minut.");
    }

    public void recordFailure(String key) {
        if (failures.size() > SWEEP_THRESHOLD) {
            failures.entrySet().removeIf(e -> prune(e.getValue()).isEmpty());
        }
        failures.compute(key, (k, old) -> {
            List<Long> recent = new ArrayList<>(old == null ? List.of() : prune(old));
            recent.add(clock.millis());
            return List.copyOf(recent);
        });
    }

    public void reset(String key) {
        failures.remove(key);
    }

    private List<Long> prune(List<Long> timestamps) {
        long cutoff = clock.millis() - windowMillis;
        return timestamps.stream().filter(t -> t > cutoff).toList();
    }
}
