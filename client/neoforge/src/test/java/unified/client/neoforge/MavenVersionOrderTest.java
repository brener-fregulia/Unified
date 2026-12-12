package unified.client.neoforge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.apache.maven.artifact.versioning.ComparableVersion;
import org.apache.maven.artifact.versioning.DefaultArtifactVersion;
import org.apache.maven.artifact.versioning.InvalidVersionSpecificationException;
import org.apache.maven.artifact.versioning.VersionRange;
import org.junit.jupiter.api.Test;
import unified.core.version.UnifiedVersion;

/**
 * MV1: how FML (NeoForge, and Forge, which uses the same Maven artifact versioning) orders Unified versions and
 * matches mods.toml version ranges, compared with the approved rules (docs/development/versioning.md). Records the
 * library's actual behavior; no Unified decision may rely on its ordering across Minecraft targets.
 */
class MavenVersionOrderTest {
    private static int maven(String a, String b) {
        return new ComparableVersion(a).compareTo(new ComparableVersion(b));
    }

    @Test
    void agreesWithinOneTargetIncludingSnapshots() {
        List<String> ordered = List.of("26.4.0-alpha.1-SNAPSHOT", "26.4.0-alpha.1", "26.4.0-alpha.2",
                "26.4.0-alpha.10", "26.4.0-beta.1", "26.4.0-rc.1", "26.4.0", "26.4.1-alpha.1", "26.4.1", "26.4.10");
        for (int i = 0; i + 1 < ordered.size(); i++) {
            String a = ordered.get(i);
            String b = ordered.get(i + 1);
            assertTrue(UnifiedVersion.parse(a).compareWithinTarget(UnifiedVersion.parse(b)) < 0);
            assertTrue(maven(a, b) < 0, a + " < " + b + " for Maven");
        }
    }

    /** Trailing zeros are insignificant to Maven: 1.21.11.0 (Minecraft 1.21.11) equals 1.21.11 (Minecraft 1.21 r11). */
    @Test
    void equatesDifferentTargetsWhenOnlyATrailingZeroDiffers() {
        assertEquals(0, maven("1.21.11.0", "1.21.11"));
        assertEquals(0, maven("26.1.0", "26.1"));
        assertFalse(UnifiedVersion.parse("1.21.11.0").sameTarget(UnifiedVersion.parse("1.21.11")));
    }

    /** Exact Minecraft releases in mods.toml: "[1.21.11]" pins one release; a union lists several, nothing between. */
    @Test
    void exactRangesMatchOnlyTheListedReleases() throws InvalidVersionSpecificationException {
        VersionRange exact = VersionRange.createFromVersionSpec("[1.21.11]");
        assertTrue(exact.containsVersion(new DefaultArtifactVersion("1.21.11")));
        assertFalse(exact.containsVersion(new DefaultArtifactVersion("1.21.1")));
        VersionRange patches = VersionRange.createFromVersionSpec("[26.1],[26.1.2]");
        assertTrue(patches.containsVersion(new DefaultArtifactVersion("26.1")));
        assertTrue(patches.containsVersion(new DefaultArtifactVersion("26.1.2")));
        assertFalse(patches.containsVersion(new DefaultArtifactVersion("26.1.1")));
        // The trailing-zero rule also applies to ranges: [26.1] accepts "26.1.0", which Mojang never publishes.
        assertTrue(patches.containsVersion(new DefaultArtifactVersion("26.1.0")));
    }
}
