package unified.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import unified.core.version.UnifiedVersion;
import unified.release.Channel;
import unified.release.Manifest;
import unified.release.Platform;
import unified.release.Product;
import unified.release.Release;

/** Which release applies: exact Minecraft release, platform, Java, channel and protocol, never a near match. */
class InstallationTest {
    private static Installation client(Platform platform, String version, String minecraft, int java) {
        return new Installation(Product.CLIENT, platform, UnifiedVersion.parse(version), minecraft, java, 0, 0);
    }

    private static String latest(Installation here, Channel channel, Release... releases) {
        return here.latest(TestManifests.client(channel, 1, releases), channel)
                .map(release -> release.version().toString()).orElse("none");
    }

    @Test
    void theNewestReleaseOfTheSameTargetWins() {
        Release[] all = {TestManifests.client("26.3.1", "26.3"), TestManifests.client("26.3.2", "26.3"),
                TestManifests.client("26.4.9", "26.4")};
        assertEquals("26.3.2", latest(client(Platform.FABRIC, "26.3.0", "26.3", 25), Channel.STABLE, all));
        assertEquals("26.4.9", latest(client(Platform.FABRIC, "26.4.0", "26.4", 25), Channel.STABLE, all));
        assertEquals("none", latest(client(Platform.FABRIC, "1.21.11.0", "1.21.11", 25), Channel.STABLE, all));
    }

    @Test
    void aFileForAnotherLoaderMinecraftOrJavaNeverApplies() {
        Release release = TestManifests.client("26.4.1", "26.4");
        assertEquals("none", latest(client(Platform.NEOFORGE, "26.4.0", "26.4", 25), Channel.STABLE, release));
        assertEquals("none", latest(client(Platform.FABRIC, "26.4.0", "26.4.1", 25), Channel.STABLE, release),
                "the file does not list 26.4.1");
        assertEquals("none", latest(client(Platform.FABRIC, "26.4.0", "26.4", 21), Channel.STABLE, release));
        assertEquals("26.4.1", latest(client(Platform.FABRIC, "26.4.0", "26.4.1", 25), Channel.STABLE,
                TestManifests.client("26.4.1", "26.4", "26.4.1")));
    }

    @Test
    void channelsAndNewness() {
        Installation here = client(Platform.FABRIC, "26.3.1-beta.2", "26.3", 25);
        assertEquals(Channel.BETA, here.ownChannel());
        assertEquals("26.3.1-rc.1", latest(here, Channel.BETA, TestManifests.client("26.3.0", "26.3"),
                TestManifests.client("26.3.1-rc.1", "26.3")));
        assertTrue(here.isNewer(TestManifests.client("26.3.1", "26.3")));
        assertFalse(here.isNewer(TestManifests.client("26.3.1-beta.2", "26.3")), "the installed release");
        assertFalse(here.isNewer(TestManifests.client("26.3.0", "26.3")));
        assertTrue(client(Platform.FABRIC, "26.3.1-SNAPSHOT", "26.3", 25)
                .isNewer(TestManifests.client("26.3.1", "26.3")));
    }

    @Test
    void aServerNeedsItsPlatformAndAnOverlappingProtocol() {
        Release universal = TestManifests.release(Product.SERVER, "26.3.1", 25, 1,
                Map.of(Platform.FABRIC, List.of("26.3"), Platform.PAPER, List.of("26.3")));
        Release later = TestManifests.release(Product.SERVER, "26.3.2", 25, 2,
                Map.of(Platform.FABRIC, List.of("26.3")));
        Manifest manifest = new Manifest(Product.SERVER, Channel.STABLE, 1, TestManifests.NOW,
                TestManifests.NOW.plus(Duration.ofDays(180)), List.of(universal, later));
        for (Platform platform : List.of(Platform.FABRIC, Platform.PAPER)) {
            Installation here = new Installation(Product.SERVER, platform, UnifiedVersion.parse("26.3.0"), "26.3", 25,
                    1, 1);
            assertEquals(universal, here.latest(manifest, Channel.STABLE).orElseThrow(), "protocol 2 does not overlap");
        }
        assertTrue(client(Platform.FABRIC, "26.3.0", "26.3", 25).latest(manifest, Channel.STABLE).isEmpty(),
                "another product's manifest");
    }
}
