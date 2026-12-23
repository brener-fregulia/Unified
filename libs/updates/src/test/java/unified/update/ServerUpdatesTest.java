package unified.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import unified.core.version.UnifiedVersion;
import unified.release.Channel;
import unified.release.Manifest;
import unified.release.Platform;
import unified.release.Product;
import unified.release.TrustedKeys;

/** A server companion's check: nothing exists while the key is off, and the result is one log line. */
class ServerUpdatesTest {
    @TempDir
    Path dir;
    private final BlockingQueue<String> log = new LinkedBlockingQueue<>();
    private final List<UpdateChecker> created = new ArrayList<>();

    private ServerUpdates updates(TrustedKeys keys, ManifestSource source) {
        return new ServerUpdates(() -> {
            UpdateChecker checker = new UpdateChecker(Optional.of(new Installation(Product.SERVER, Platform.PAPER,
                    UnifiedVersion.parse("26.3.0"), "26.3", 25, 1, 1)), keys, source, dir,
                    Clock.fixed(TestManifests.NOW, ZoneOffset.UTC), (message, error) -> { });
            created.add(checker);
            return checker;
        }, log::add);
    }

    @Test
    void offMeansNothingExists() {
        ServerUpdates updates = updates(TestManifests.trusted(), names -> {
            throw new AssertionError("asked");
        });
        updates.configure(false);
        assertNull(updates.status());
        assertTrue(created.isEmpty() && log.isEmpty());
    }

    @Test
    void theResultIsLoggedAndShownUntilTurnedOff() throws Exception {
        Manifest manifest = new Manifest(Product.SERVER, Channel.STABLE, 1, TestManifests.NOW,
                TestManifests.NOW.plus(Duration.ofDays(180)), List.of(TestManifests.release(Product.SERVER, "26.3.1",
                25, 1, Map.of(Platform.PAPER, List.of("26.3")))));
        ServerUpdates updates = updates(TestManifests.trusted(), names -> TestManifests.signed(manifest));
        updates.configure(true);
        updates.configure(true);
        assertEquals("Update check: 26.3.1 is available: "
                + "https://github.com/brener-fregulia/Unified/releases/tag/server/v26.3.1; last check "
                + TestManifests.NOW, log.poll(10, TimeUnit.SECONDS));
        assertTrue(updates.status().startsWith("26.3.1 is available"));
        assertEquals(1, created.size());
        updates.configure(false);
        assertNull(updates.status());
        updates.close();
        updates.configure(true);
        assertEquals(1, created.size(), "nothing starts while the server stops");
    }

    @Test
    void aBuildWithoutKeysSaysSoAndNeverAsks() {
        ServerUpdates updates = updates(TrustedKeys.none(), names -> {
            throw new IOException("asked");
        });
        updates.configure(true);
        assertEquals("Update check: this build cannot verify releases", log.poll());
        assertTrue(log.isEmpty());
        updates.close();
    }
}
