package dev.nquangit.corestra.ui.watch;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WatchPollerTest {
    /** Manual scheduler: tasks run only when the test says so. */
    private static final class ManualScheduler implements WatchPoller.Scheduler {
        record Job(Runnable task, long delay, boolean[] cancelled) { }
        final List<Job> jobs = new ArrayList<>();

        @Override
        public Runnable schedule(Runnable task, long delayMillis) {
            Job job = new Job(task, delayMillis, new boolean[1]);
            jobs.add(job);
            return () -> job.cancelled[0] = true;
        }

        Job runNext() {
            Job job = jobs.removeFirst();
            if (!job.cancelled[0]) job.task.run();
            return job;
        }

        long pending() {
            return jobs.stream().filter(job -> !job.cancelled[0]).count();
        }
    }

    private final ManualScheduler scheduler = new ManualScheduler();
    private final AtomicLong clock = new AtomicLong(1_000);
    private final WatchPoller poller = new WatchPoller(scheduler, clock::get);

    @Test
    void runsOneCaptureAtATimeAndReschedulesAfterItReturns() {
        AtomicInteger runs = new AtomicInteger();
        poller.start(5_000, () -> {
            runs.incrementAndGet();
            assertEquals(0, scheduler.pending(), "no next run is queued while a capture is running");
            return true;
        });
        assertEquals(6_000, poller.nextRunAtMillis());
        assertEquals(5_000, scheduler.jobs.getFirst().delay());
        scheduler.runNext();
        scheduler.runNext();
        assertEquals(2, runs.get());
        assertEquals(1, scheduler.pending());
    }

    @Test
    void failuresBackOffAndASuccessResets() {
        List<Boolean> outcomes = new ArrayList<>(List.of(false, false, true));
        poller.start(5_000, () -> outcomes.removeFirst());
        scheduler.runNext();
        assertEquals(10_000, scheduler.jobs.getFirst().delay());
        assertEquals(1, poller.failures());
        scheduler.runNext();
        assertEquals(20_000, scheduler.jobs.getFirst().delay());
        scheduler.runNext();
        assertEquals(5_000, scheduler.jobs.getFirst().delay());
        assertEquals(0, poller.failures());
    }

    @Test
    void backoffIsCapped() {
        assertEquals(80_000, WatchPoller.delay(5_000, 4));
        assertEquals(80_000, WatchPoller.delay(5_000, 40));
        assertEquals(WatchPoller.MAX_DELAY_MILLIS, WatchPoller.delay(60_000, 4));
        assertEquals(600_000, WatchPoller.delay(600_000, 3), "an interval longer than the cap is kept");
    }

    @Test
    void stopCancelsThePendingRunAndAnInFlightRunDoesNotReschedule() {
        AtomicInteger runs = new AtomicInteger();
        poller.start(5_000, () -> {
            runs.incrementAndGet();
            poller.stop(); // e.g. watch switched while capturing
            return true;
        });
        scheduler.runNext();
        assertEquals(1, runs.get());
        assertEquals(0, scheduler.pending());
        assertFalse(poller.running());
        assertEquals(0, poller.nextRunAtMillis());

        poller.start(30_000, () -> { runs.incrementAndGet(); return true; });
        assertTrue(poller.running());
        poller.stop();
        assertEquals(0, scheduler.pending());
        scheduler.runNext();
        assertEquals(1, runs.get());
    }

    @Test
    void restartReplacesTheOldSchedule() {
        AtomicInteger first = new AtomicInteger(), second = new AtomicInteger();
        poller.start(5_000, () -> { first.incrementAndGet(); return true; });
        poller.start(60_000, () -> { second.incrementAndGet(); return true; });
        while (!scheduler.jobs.isEmpty()) {
            if (scheduler.runNext().delay() == 60_000 && second.get() >= 2) break;
        }
        assertEquals(0, first.get());
        assertTrue(second.get() >= 1);
    }

    @Test
    void aThrowingCaptureCountsAsAFailure() {
        poller.start(5_000, () -> { throw new IllegalStateException("boom"); });
        scheduler.runNext();
        assertEquals(1, poller.failures());
        assertEquals(10_000, scheduler.jobs.getFirst().delay());
    }
}
