package unified.core.version;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import unified.core.version.UnifiedVersion.Stage;

class UnifiedVersionTest {
    private static final MinecraftReleases CATALOG = MinecraftReleases.bundled();

    @Test
    void lastComponentIsAlwaysTheRevision() {
        assertParts("26.4.0", "26.4", 0, Stage.RELEASE, 0, false);
        assertParts("26.4.1", "26.4", 1, Stage.RELEASE, 0, false);
        assertParts("26.4.0-alpha.1", "26.4", 0, Stage.ALPHA, 1, false);
        assertParts("1.21.11.0", "1.21.11", 0, Stage.RELEASE, 0, false);
        // Patch releases: the policy's table.
        assertParts("26.1.1.0", "26.1.1", 0, Stage.RELEASE, 0, false);
        assertParts("26.1.1", "26.1", 1, Stage.RELEASE, 0, false);
        assertParts("1.21.1", "1.21", 1, Stage.RELEASE, 0, false);
        assertParts("26.3.0-alpha.1-SNAPSHOT", "26.3", 0, Stage.ALPHA, 1, true);
        assertParts("26.4.12-rc.10", "26.4", 12, Stage.RC, 10, false);
    }

    @Test
    void anythingOutsideTheGrammarIsRejected() {
        for (String bad : List.of("26.4", "26", "", "26.4.0+build.5", "26.4.00", "026.4.0", "26.4.0-pre.1",
                "26.4.0-alpha", "26.4.0-alpha.0", "26.4.0-ALPHA.1", "26.5-pre1.0", "25w14a.0", "26.4.0-SNAPSHOT-alpha.1",
                "v26.4.0", "26.4.0 ", "26..4.0", "26.4.99999999999")) {
            assertThrows(IllegalArgumentException.class, () -> UnifiedVersion.parse(bad), bad);
        }
    }

    @Test
    void theMinecraftPartMustBeAnExactCatalogRelease() {
        assertEquals("26.1.1", UnifiedVersion.parse("26.1.1.0", CATALOG).minecraft());
        // Never padded: 26.1 is not 26.1.0, so "26.1.0.0" names an unknown release.
        assertThrows(IllegalArgumentException.class, () -> UnifiedVersion.parse("26.1.0.0", CATALOG));
        assertThrows(IllegalArgumentException.class, () -> UnifiedVersion.parse("26.9.0", CATALOG));
        assertThrows(IllegalArgumentException.class, () -> UnifiedVersion.parse("1.19.4.0", CATALOG));
    }

    @Test
    void roundTripsExactly() {
        for (String text : List.of("26.4.0", "26.4.0-beta.3", "1.21.11.0", "26.3.0-alpha.1-SNAPSHOT", "26.1.2.7-rc.2")) {
            assertEquals(text, UnifiedVersion.parse(text).toString());
        }
    }

    @Test
    void ordersWithinOneTarget() {
        List<String> expected = List.of("26.4.0-alpha.1-SNAPSHOT", "26.4.0-alpha.1", "26.4.0-alpha.2",
                "26.4.0-alpha.10", "26.4.0-beta.1", "26.4.0-rc.1", "26.4.0-SNAPSHOT", "26.4.0", "26.4.1-alpha.1",
                "26.4.1", "26.4.10");
        List<UnifiedVersion> shuffled = new ArrayList<>(expected.stream().map(UnifiedVersion::parse).toList());
        Collections.shuffle(shuffled, new java.util.Random(7));
        shuffled.sort(UnifiedVersion::compareWithinTarget);
        assertEquals(expected, shuffled.stream().map(UnifiedVersion::toString).toList());
    }

    @Test
    void differentTargetsAreNeverOrderedOrCompatible() {
        UnifiedVersion legacy = UnifiedVersion.parse("1.21.11.0");
        UnifiedVersion line = UnifiedVersion.parse("1.21.11"); // Minecraft 1.21, revision 11
        assertFalse(legacy.sameTarget(line));
        assertThrows(IllegalArgumentException.class, () -> legacy.compareWithinTarget(line));
        assertThrows(IllegalArgumentException.class,
                () -> UnifiedVersion.parse("26.4.0").compareWithinTarget(UnifiedVersion.parse("26.3.5")));
    }

    @Test
    void displayNamesBothVersionsSeparately() {
        assertEquals("Unified 26.1.1 for Minecraft 26.1", UnifiedVersion.parse("26.1.1").display());
        assertEquals("Unified 26.1.1.0 for Minecraft 26.1.1", UnifiedVersion.parse("26.1.1.0").display());
    }

    @Test
    void snapshotsAreNeverPublishable() {
        assertFalse(UnifiedVersion.parse("26.3.0-alpha.1-SNAPSHOT").publishable());
        assertTrue(UnifiedVersion.parse("26.3.0-alpha.1").publishable());
    }

    @Test
    void displayOrderUsesChronologyAcrossTargets() {
        List<UnifiedVersion> versions = new ArrayList<>(List.of("26.4.0", "1.21.11.3", "26.1.1.0", "26.1.4", "1.21.2.0",
                "26.4.0-rc.1").stream().map(v -> UnifiedVersion.parse(v, CATALOG)).toList());
        versions.sort(CATALOG.displayOrder());
        // 1.21.2 before 1.21.11 (chronology, not string or numeric order), 26.1 before its patch 26.1.1.
        assertEquals(List.of("1.21.2.0", "1.21.11.3", "26.1.4", "26.1.1.0", "26.4.0-rc.1", "26.4.0"),
                versions.stream().map(UnifiedVersion::toString).toList());
    }

    @Test
    void sharedArtifactsKeepTheirBuildTargetAndListEveryValidatedRelease() {
        UnifiedVersion artifact = UnifiedVersion.parse("26.1.1.0", CATALOG);
        assertEquals(List.of("26.1.1", "26.1", "26.1.2"),
                CATALOG.validatedReleases(artifact, List.of("26.1.2", "26.1", "26.1.1", "26.1.2")));
        assertThrows(IllegalArgumentException.class, () -> CATALOG.validatedReleases(artifact, List.of("26.9")));
    }

    @Test
    void catalogIsChronologicalAndCoversTheReleaseRange() {
        List<String> releases = CATALOG.releases();
        assertEquals("1.20", releases.getFirst());
        assertTrue(releases.containsAll(List.of("1.21", "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4")));
        assertTrue(CATALOG.chronology().compare("1.21.10", "1.21.11") < 0);
        assertTrue(CATALOG.chronology().compare("1.21.11", "26.1") < 0);
    }

    /** Every product version in the repository follows the scheme and names a catalog release. */
    @Test
    void everyProductVersionInTheRepositoryParses() throws IOException {
        Path root = Path.of(System.getProperty("unified.rootDir"));
        for (String module : List.of("client", "mods/server", "plugins/paper")) {
            Properties p = new Properties();
            try (var in = Files.newBufferedReader(root.resolve(module).resolve("gradle.properties"))) {
                p.load(in);
            }
            UnifiedVersion v = UnifiedVersion.parse(p.getProperty("mod_version"), CATALOG);
            assertEquals(p.getProperty("mod_version"), v.toString(), module);
        }
    }

    private static void assertParts(String text, String minecraft, int revision, Stage stage, int number,
            boolean snapshot) {
        assertEquals(new UnifiedVersion(minecraft, revision, stage, number, snapshot), UnifiedVersion.parse(text), text);
    }
}
