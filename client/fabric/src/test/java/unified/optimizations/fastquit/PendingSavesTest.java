package unified.optimizations.fastquit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;

/**
 * FastQuit's lifecycle rules (fastquit-v1.md §6) with a stand-in "server thread": completion is the thread's end, a
 * wait never returns early (not even when interrupted), only one shutdown is pending, and a thread never waits on
 * itself. No sleeps decide anything: latches order the steps.
 */
class PendingSavesTest {
    private static Thread saver(CountDownLatch release, AtomicBoolean saved) {
        Thread thread = new Thread(() -> {
            try {
                release.await();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            saved.set(true); // the "save" happens only after release
        }, "test saver");
        thread.start();
        return thread;
    }

    @Test
    void awaitReturnsOnlyAfterTheShutdownThreadEnded() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        AtomicBoolean saved = new AtomicBoolean();
        Thread thread = saver(release, saved);
        PendingSaves.begin(null, thread, "World A");
        assertTrue(PendingSaves.hasPending());
        assertEquals("World A", PendingSaves.pendingLevel());
        Thread waiter = new Thread(() -> PendingSaves.awaitAll(null));
        waiter.start();
        assertFalse(waiter.join(Duration.ofMillis(200)), "still waiting while the save runs");
        waiter.interrupt(); // an interrupt must not end the wait early
        assertFalse(waiter.join(Duration.ofMillis(200)));
        release.countDown();
        assertTrue(waiter.join(Duration.ofSeconds(10)));
        assertTrue(saved.get(), "the wait ended after the save, never before");
        assertFalse(PendingSaves.hasPending());
        assertNull(PendingSaves.pendingLevel());
    }

    @Test
    void aSecondShutdownWaitsForTheFirstSoOnlyOneIsPending() throws Exception {
        CountDownLatch firstRelease = new CountDownLatch(1);
        AtomicBoolean firstSaved = new AtomicBoolean();
        Thread first = saver(firstRelease, firstSaved);
        PendingSaves.begin(null, first, "First");
        CountDownLatch secondRelease = new CountDownLatch(1);
        Thread second = saver(secondRelease, new AtomicBoolean());
        Thread tracker = new Thread(() -> PendingSaves.begin(null, second, "Second"));
        tracker.start();
        assertFalse(tracker.join(Duration.ofMillis(200)), "the second waits for the first");
        firstRelease.countDown();
        assertTrue(tracker.join(Duration.ofSeconds(10)));
        assertTrue(firstSaved.get());
        assertEquals("Second", PendingSaves.pendingLevel());
        secondRelease.countDown();
        PendingSaves.awaitAll(null);
        assertFalse(PendingSaves.hasPending());
    }

    @Test
    void theSavingThreadNeverWaitsOnItself() throws Exception {
        CountDownLatch done = new CountDownLatch(1);
        Thread self = new Thread(() -> {
            PendingSaves.awaitAll(null); // e.g. a storage access made by the stopping server itself
            done.countDown();
        });
        PendingSaves.begin(null, self, "Self");
        self.start();
        assertTrue(done.await(10, TimeUnit.SECONDS), "no self-deadlock");
        self.join();
        PendingSaves.awaitAll(null);
    }

    @Test
    void aFinishedThreadIsNotPending() throws Exception {
        Thread thread = new Thread(() -> { });
        thread.start();
        thread.join();
        int before = PendingSaves.getTrackedCount();
        PendingSaves.begin(null, thread, "Done");
        assertEquals(before + 1, PendingSaves.getTrackedCount());
        assertFalse(PendingSaves.hasPending());
        PendingSaves.awaitAll(null);
    }

    /**
     * REV-001: a wait on another thread (vanilla extracts a downloaded Realms world on its own) must not clear the
     * finished shutdown. Between its check and its write, the render thread could track a newer one, and the write would
     * erase it. So nobody but the tracking thread writes.
     */
    @Test
    void onlyTheTrackingThreadClearsAFinishedShutdown() throws Exception {
        PendingSaves.awaitAll(null); // whatever an earlier test on this thread left
        Thread saved = new Thread(() -> { });
        saved.start();
        saved.join();
        PendingSaves.begin(null, saved, "World A");
        assertTrue(PendingSaves.hasRecord());
        Thread other = new Thread(() -> PendingSaves.awaitAll(null), "Realms download");
        other.start();
        assertTrue(other.join(Duration.ofSeconds(10)));
        assertTrue(PendingSaves.hasRecord(), "a foreign wait leaves the record to its owner");
        PendingSaves.awaitAll(null);
        assertFalse(PendingSaves.hasRecord(), "the owner clears it");
    }
}
