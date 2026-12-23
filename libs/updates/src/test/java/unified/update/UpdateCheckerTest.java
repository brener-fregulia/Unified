package unified.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static unified.update.TestManifests.NOW;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.core.version.UnifiedVersion;
import unified.release.Channel;
import unified.release.Manifest;
import unified.release.Platform;
import unified.release.Product;
import unified.release.TrustedKeys;
import unified.update.UpdateStatus.State;

/** The check: only a verified, current manifest ever produces an offer, and nothing runs that was not asked for. */
class UpdateCheckerTest {
    private static final String NAME = "unified-client-stable.json";
    private static final Installation HERE = new Installation(Product.CLIENT, Platform.FABRIC,
            UnifiedVersion.parse("26.3.0"), "26.3", 25, 0, 0);

    @TempDir
    Path dir;
    private final List<UpdateChecker> open = new ArrayList<>();
    private final List<String> requests = new ArrayList<>();
    private Instant now = NOW;
    private byte[][] answer = TestManifests.signed(newer(5));

    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };

    private static Manifest newer(long sequence) {
        return TestManifests.client(Channel.STABLE, sequence, TestManifests.client("26.3.1", "26.3"));
    }

    @AfterEach
    void close() {
        open.forEach(UpdateChecker::close);
    }

    private UpdateChecker start() {
        UpdateChecker checker = new UpdateChecker(Optional.of(HERE), TestManifests.trusted(), names -> {
            requests.addAll(List.of(names));
            if (answer == null) {
                throw new IOException("offline");
            }
            return answer;
        }, dir, clock, (message, error) -> { });
        open.add(checker);
        return checker;
    }

    private static UpdateStatus check(UpdateChecker checker) throws InterruptedException {
        BlockingQueue<UpdateStatus> results = new LinkedBlockingQueue<>();
        checker.onChecked(results::add);
        checker.checkNow(Channel.STABLE);
        UpdateStatus status = results.poll(10, TimeUnit.SECONDS);
        assertEquals(status, checker.status());
        return status;
    }

    /** Runs {@code action} and waits until the worker is idle again. */
    private static UpdateStatus idle(UpdateChecker checker, Runnable action) throws InterruptedException {
        action.run();
        long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        int quiet = 0;
        UpdateStatus last = checker.status();
        while (quiet < 20 && System.nanoTime() < end) {
            Thread.sleep(5);
            quiet = checker.status().equals(last) && !last.checking() ? quiet + 1 : 0;
            last = checker.status();
        }
        return last;
    }

    @Test
    void nothingHappensUntilAsked() throws Exception {
        UpdateChecker checker = start();
        assertEquals(State.NEVER_CHECKED, checker.status().state());
        assertEquals(State.NEVER_CHECKED, idle(checker, () -> checker.load(Channel.STABLE)).state());
        assertTrue(requests.isEmpty());
        try (var files = Files.list(dir)) {
            assertEquals(0, files.count());
        }
    }

    @Test
    void aVerifiedNewerReleaseIsOfferedWithItsReleasePage() throws Exception {
        UpdateStatus status = check(start());
        assertEquals(State.AVAILABLE, status.state());
        assertEquals("26.3.1", status.latest().orElseThrow());
        assertEquals("https://github.com/brener-fregulia/Unified/releases/tag/client/v26.3.1",
                status.page().orElseThrow().toString());
        assertEquals(NOW, status.lastCheck().orElseThrow());
        assertEquals(List.of(NAME, NAME + ".sig"), requests);
    }

    @Test
    void theInstalledReleaseIsShownAsCurrent() throws Exception {
        answer = TestManifests.signed(TestManifests.client(Channel.STABLE, 1, TestManifests.client("26.3.0", "26.3"),
                TestManifests.client("26.4.7", "26.4")));
        UpdateStatus status = check(start());
        assertEquals(State.CURRENT, status.state());
        assertEquals("26.3.0", status.latest().orElseThrow());
    }

    @Test
    void anUnverifiedAnswerIsUnknownAndNeverOffered() throws Exception {
        byte[][] good = answer;
        byte[] changed = new String(good[0], StandardCharsets.UTF_8).replace("26.3.1", "26.3.2")
                .getBytes(StandardCharsets.UTF_8);
        Manifest expired = new Manifest(Product.CLIENT, Channel.STABLE, 9, NOW.minus(Duration.ofDays(200)),
                NOW.minus(Duration.ofDays(1)), newer(9).releases());
        Manifest beta = TestManifests.client(Channel.BETA, 9, TestManifests.client("26.3.1", "26.3"));
        Manifest future = new Manifest(Product.CLIENT, Channel.STABLE, 9, NOW.plus(Duration.ofDays(3)),
                NOW.plus(Duration.ofDays(100)), newer(9).releases());
        List<byte[][]> bad = new ArrayList<>(List.of(
                new byte[][] {changed, good[1]}, // altered after signing
                new byte[][] {good[0], TestManifests.sign(TestManifests.FOREIGN, good[0])}, // another key
                new byte[][] {good[0], new byte[0]}, // no signature
                new byte[][] {"{}".getBytes(StandardCharsets.UTF_8), good[1]},
                new byte[][] {"{}".getBytes(StandardCharsets.UTF_8),
                    TestManifests.sign(TestManifests.KEY, "{}".getBytes(StandardCharsets.UTF_8))}, // signed, malformed
                TestManifests.signed(expired), TestManifests.signed(beta), TestManifests.signed(future)));
        bad.add(null); // no answer
        for (int i = 0; i < bad.size(); i++) {
            answer = bad.get(i);
            UpdateStatus status = check(start());
            assertEquals(State.UNKNOWN, status.state(), "answer " + i);
            assertTrue(status.latest().isEmpty() && status.page().isEmpty(), "answer " + i);
            assertFalse(Files.exists(dir.resolve(NAME)), "answer " + i + " was stored");
        }
    }

    @Test
    void anOlderSequenceIsRefusedAlsoAfterARestart() throws Exception {
        assertEquals(State.AVAILABLE, check(start()).state());
        answer = TestManifests.signed(newer(4));
        assertEquals(State.UNKNOWN, check(start()).state());
        answer = null;
        assertEquals(State.UNKNOWN, check(start()).state(), "a failed check keeps the highest sequence");
        answer = TestManifests.signed(newer(4));
        assertEquals(State.UNKNOWN, check(start()).state());
        answer = TestManifests.signed(newer(5));
        assertEquals(State.AVAILABLE, check(start()).state(), "the same sequence again is not a rollback");
    }

    @Test
    void theLastResultIsVerifiedAgainWhenRead() throws Exception {
        check(start());
        requests.clear();
        UpdateChecker restarted = start();
        assertEquals(State.AVAILABLE, idle(restarted, () -> restarted.load(Channel.STABLE)).state());
        assertTrue(requests.isEmpty());

        now = NOW.plus(Duration.ofDays(171)); // the manifest has expired
        UpdateChecker later = start();
        assertEquals(State.UNKNOWN, idle(later, () -> later.load(Channel.STABLE)).state());

        now = NOW;
        Files.writeString(dir.resolve(NAME), Files.readString(dir.resolve(NAME)).replace("26.3.1", "26.3.2"));
        UpdateChecker altered = start();
        assertEquals(State.UNKNOWN, idle(altered, () -> altered.load(Channel.STABLE)).state());
    }

    @Test
    void automaticChecksRunOncePerStartAndOncePerDay() throws Exception {
        UpdateChecker first = start();
        idle(first, () -> first.checkIfDue(Channel.STABLE));
        assertEquals(2, requests.size());
        now = NOW.plus(Duration.ofDays(2));
        idle(first, () -> first.checkIfDue(Channel.STABLE));
        assertEquals(2, requests.size(), "once per start");
        now = NOW.plus(Duration.ofHours(23));
        UpdateChecker second = start();
        assertEquals(State.AVAILABLE, idle(second, () -> second.checkIfDue(Channel.STABLE)).state());
        assertEquals(2, requests.size(), "once in 24 hours, the stored result is shown");
        idle(second, () -> second.checkIfDue(Channel.BETA));
        assertEquals(2, requests.size(), "whatever the channel");
        now = NOW.plus(Duration.ofHours(24));
        UpdateChecker third = start();
        idle(third, () -> third.checkIfDue(Channel.STABLE));
        assertEquals(4, requests.size());
        now = NOW.minus(Duration.ofDays(1));
        UpdateChecker clockChanged = start();
        idle(clockChanged, () -> clockChanged.checkIfDue(Channel.STABLE));
        assertEquals(6, requests.size());
    }

    @Test
    void damagedFilesOnlyMeanNoStoredResult() throws Exception {
        check(start());
        Files.writeString(dir.resolve("state.json"), "not json");
        UpdateChecker checker = start();
        assertEquals(State.NEVER_CHECKED, idle(checker, () -> checker.load(Channel.STABLE)).state());
        assertEquals(State.AVAILABLE, check(checker).state());
    }

    @Test
    void aBuildThatCannotVerifyNeverAsks() throws Exception {
        UpdateChecker noKeys = new UpdateChecker(Optional.of(HERE), TrustedKeys.none(), names -> {
            throw new AssertionError("asked");
        }, dir, clock, (message, error) -> { });
        open.add(noKeys);
        noKeys.checkNow(Channel.STABLE);
        noKeys.checkIfDue(Channel.STABLE);
        assertEquals(State.UNSUPPORTED, noKeys.status().state());
        UpdateChecker odd = UpdateChecker.create(Product.CLIENT, Platform.FABRIC, "unknown", "26.3", 0, 0, dir,
                (message, error) -> { });
        open.add(odd);
        assertEquals(State.UNSUPPORTED, odd.status().state());
        assertEquals(Channel.STABLE, odd.defaultChannel());
    }
}
