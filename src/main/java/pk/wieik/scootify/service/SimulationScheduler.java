package pk.wieik.scootify.service;

import pk.wieik.scootify.db.Tx;
import pk.wieik.scootify.model.Timestamps;
import pk.wieik.scootify.repository.SimulationRepository;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.random.RandomGenerator;

/**
 * Runs {@link SimulationTick} periodically on one daemon thread. Each tick is one short transaction ({@link Tx}), so
 * it never holds the write lock for longer than the snapshot and the few updates. Enabled by
 * {@code -Dscootify.simulation=true} or {@code SCOOTIFY_SIMULATION=true}; the interval comes from
 * {@code -Dscootify.simulation.intervalSeconds} (default 15).
 */
public final class SimulationScheduler {
    public static final String ENABLED_PROPERTY = "scootify.simulation";
    public static final String ENABLED_ENV = "SCOOTIFY_SIMULATION";
    public static final String INTERVAL_PROPERTY = "scootify.simulation.intervalSeconds";
    public static final int DEFAULT_INTERVAL_SECONDS = 15;

    private static final String THREAD_NAME = "scootify-simulation";
    private static final Duration SHUTDOWN_WAIT = Duration.ofSeconds(10);

    private final SimulationRepository repository;
    private final Duration interval;
    private final Clock clock;
    private final RandomGenerator random;
    private ScheduledExecutorService executor; // guarded by this

    public SimulationScheduler(Duration interval, Clock clock, RandomGenerator random) {
        this(new SimulationRepository(), interval, clock, random);
    }

    SimulationScheduler(SimulationRepository repository, Duration interval, Clock clock, RandomGenerator random) {
        if (interval.isZero() || interval.isNegative()) throw new IllegalArgumentException("Interwał musi być dodatni.");
        this.repository = repository;
        this.interval = interval;
        this.clock = clock;
        this.random = random;
    }

    // ---- configuration -----------------------------------------------------------------------------------------

    /** Same rule as the seed flag: the property wins when set, otherwise the env variable; only "true" enables. */
    public static boolean isEnabled(String property, String env) {
        String value = property != null && !property.isBlank() ? property : env;
        return value != null && value.trim().equalsIgnoreCase("true");
    }

    /** Positive whole seconds; blank means the default. Anything else fails start-up instead of guessing. */
    public static Duration interval(String property) {
        if (property == null || property.isBlank()) return Duration.ofSeconds(DEFAULT_INTERVAL_SECONDS);
        try {
            long seconds = Long.parseLong(property.trim());
            if (seconds > 0) return Duration.ofSeconds(seconds);
        } catch (NumberFormatException ignored) {
            // reported below
        }
        throw new IllegalArgumentException(INTERVAL_PROPERTY + " musi być dodatnią liczbą sekund, a jest: " + property);
    }

    public static boolean enabledFromConfig() {
        return isEnabled(System.getProperty(ENABLED_PROPERTY), System.getenv(ENABLED_ENV));
    }

    public static Duration intervalFromConfig() {
        return interval(System.getProperty(INTERVAL_PROPERTY));
    }

    // ---- lifecycle ---------------------------------------------------------------------------------------------

    /** Starts the periodic ticks; the first one after one interval. Calling it again while running changes nothing. */
    public synchronized void start() {
        if (executor != null) return;
        executor = Executors.newSingleThreadScheduledExecutor(task -> {
            Thread thread = new Thread(task, THREAD_NAME);
            thread.setDaemon(true); // must not keep the JVM alive after Tomcat stops
            return thread;
        });
        long millis = interval.toMillis();
        executor.scheduleWithFixedDelay(this::tickQuietly, millis, millis, TimeUnit.MILLISECONDS);
    }

    /** No new ticks; a tick in progress finishes (it is one transaction) and the thread ends. */
    public synchronized void stop() {
        ScheduledExecutorService running = executor;
        if (running == null) return;
        executor = null;
        running.shutdown();
        try {
            if (!running.awaitTermination(SHUTDOWN_WAIT.toMillis(), TimeUnit.MILLISECONDS)) running.shutdownNow();
        } catch (InterruptedException e) {
            running.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    public synchronized boolean isRunning() {
        return executor != null;
    }

    // ---- one tick ----------------------------------------------------------------------------------------------

    /** One tick in one transaction; returns how many changes were applied. */
    public int runTick() throws SQLException {
        String now = Timestamps.format(LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS));
        return Tx.run(c -> {
            List<SimulationTick.Change> changes = SimulationTick.plan(repository.loadFleet(c), now, random);
            for (SimulationTick.Change change : changes) apply(c, change, now);
            return changes.size();
        });
    }

    private void apply(Connection c, SimulationTick.Change change, String now) throws SQLException {
        if (change instanceof SimulationTick.ReleaseExpired r) {
            repository.releaseExpired(c, r.scooterId(), r.reservedUntil(), now);
        } else if (change instanceof SimulationTick.Move m) {
            repository.move(c, m.scooterId(), m.lat(), m.lng(), now);
        } else if (change instanceof SimulationTick.SetOnline s) {
            repository.setOnline(c, s.scooterId(), s.online(), now);
        }
    }

    /** A failing tick must not cancel the schedule, so the error is logged and the next tick runs as usual. */
    private void tickQuietly() {
        try {
            runTick();
        } catch (Exception e) {
            System.err.println("Symulacja floty: nie udało się wykonać kroku: " + e);
            e.printStackTrace();
        }
    }
}
