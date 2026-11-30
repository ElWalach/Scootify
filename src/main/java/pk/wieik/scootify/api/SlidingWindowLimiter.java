package pk.wieik.scootify.api;

import java.io.Serializable;
import java.util.ArrayDeque;
import java.util.Deque;

/** Allows at most {@code max} events per sliding {@code windowMillis}; kept in the HttpSession (no table). */
public final class SlidingWindowLimiter implements Serializable {
    private static final long serialVersionUID = 1L;

    private final int max;
    private final long windowMillis;
    private final Deque<Long> events = new ArrayDeque<>();

    public SlidingWindowLimiter(int max, long windowMillis) {
        this.max = max;
        this.windowMillis = windowMillis;
    }

    /** Records an event at {@code nowMillis} and returns true, or returns false (recording nothing) if over the limit. */
    public synchronized boolean tryAcquire(long nowMillis) {
        while (!events.isEmpty() && nowMillis - events.peekFirst() >= windowMillis) {
            events.removeFirst();
        }
        if (events.size() >= max) return false;
        events.addLast(nowMillis);
        return true;
    }
}
