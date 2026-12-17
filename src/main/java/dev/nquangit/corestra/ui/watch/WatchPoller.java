package dev.nquangit.corestra.ui.watch;

import java.util.Objects;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;

/**
 * Watch console polling: runs a blocking capture every interval on a scheduler thread. The next run is
 * scheduled only after the previous one returned, so captures never overlap; a failed capture doubles the
 * delay (up to {@link #MAX_BACKOFF_STEPS} doublings, never past {@link #MAX_DELAY_MILLIS} unless the interval
 * itself is longer); {@link #stop()} cancels the pending run and keeps an in-flight run from rescheduling.
 */
public final class WatchPoller implements AutoCloseable {
    /** Most doublings of the delay after consecutive failures. */
    static final int MAX_BACKOFF_STEPS = 4;
    /** Longest backed-off delay (unless the interval is longer). */
    static final long MAX_DELAY_MILLIS = 300_000;

    /** Schedules one run; production uses a {@link ScheduledExecutorService}, tests a manual queue. */
    @FunctionalInterface
    public interface Scheduler {
        /** Runs {@code task} once after {@code delayMillis}; returns a handle that cancels it. */
        Runnable schedule(Runnable task, long delayMillis);

        /** A scheduler over an executor. */
        static Scheduler of(ScheduledExecutorService executor) {
            return (task, delay) -> {
                ScheduledFuture<?> future = executor.schedule(task, delay, TimeUnit.MILLISECONDS);
                return () -> future.cancel(false);
            };
        }
    }

    private final Scheduler scheduler;
    private final LongSupplier clock;
    private final Object lock = new Object();
    private long generation;
    private long interval;
    private int failures;
    private long nextRunAt;
    private Runnable cancelPending;

    /**
     * @param scheduler runs the capture
     * @param clock     millisecond clock (for {@link #nextRunAtMillis()})
     */
    public WatchPoller(Scheduler scheduler, LongSupplier clock) {
        this.scheduler = Objects.requireNonNull(scheduler);
        this.clock = Objects.requireNonNull(clock);
    }

    /**
     * Starts (or restarts) polling. The first run is one interval from now.
     *
     * @param intervalMillis interval (&gt; 0)
     * @param capture        blocking capture; returns false when it failed (backs off)
     */
    public void start(long intervalMillis, BooleanSupplier capture) {
        if (intervalMillis <= 0) throw new IllegalArgumentException("interval must be positive");
        Objects.requireNonNull(capture);
        synchronized (lock) {
            cancelLocked();
            long run = ++generation;
            interval = intervalMillis;
            failures = 0;
            scheduleLocked(run, capture, intervalMillis);
        }
    }

    /** Stops polling; a capture already running finishes but schedules nothing. */
    public void stop() {
        synchronized (lock) {
            cancelLocked();
            generation++;
        }
    }

    /** Whether polling is on. */
    public boolean running() {
        synchronized (lock) {
            return interval > 0;
        }
    }

    /** Consecutive failed captures (0 when the last one succeeded). */
    public int failures() {
        synchronized (lock) {
            return failures;
        }
    }

    /** When the next capture is due, or 0 when stopped. */
    public long nextRunAtMillis() {
        synchronized (lock) {
            return interval > 0 ? nextRunAt : 0;
        }
    }

    @Override
    public void close() {
        stop();
    }

    /** Delay after {@code failures} consecutive failures. */
    static long delay(long interval, int failures) {
        long backedOff = interval << Math.min(failures, MAX_BACKOFF_STEPS);
        return failures == 0 ? interval : Math.max(interval, Math.min(backedOff, MAX_DELAY_MILLIS));
    }

    private void scheduleLocked(long run, BooleanSupplier capture, long delay) {
        nextRunAt = clock.getAsLong() + delay;
        cancelPending = scheduler.schedule(() -> tick(run, capture), delay);
    }

    private void tick(long run, BooleanSupplier capture) {
        synchronized (lock) {
            if (run != generation) return;
            cancelPending = null;
        }
        boolean ok;
        try {
            ok = capture.getAsBoolean();
        } catch (RuntimeException failure) {
            ok = false;
        }
        synchronized (lock) {
            if (run != generation) return;
            failures = ok ? 0 : failures + 1;
            scheduleLocked(run, capture, delay(interval, failures));
        }
    }

    private void cancelLocked() {
        if (cancelPending != null) cancelPending.run();
        cancelPending = null;
        interval = 0;
    }
}
