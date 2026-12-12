package unified.client.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import net.fabricmc.loader.api.SemanticVersion;
import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.VersionParsingException;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.junit.jupiter.api.Test;
import unified.core.version.UnifiedVersion;

/**
 * MV1: how Fabric Loader (the pinned version) reads Unified versions in fabric.mod.json, compared with the approved
 * rules (docs/development/versioning.md). Records the loader's actual behavior; no Unified decision may rely on the
 * loader's ordering across Minecraft targets.
 */
class FabricVersionOrderTest {
    private static Version fabric(String text) throws VersionParsingException {
        return Version.parse(text);
    }

    @Test
    void parsesEveryFormAsASemanticVersion() throws VersionParsingException {
        for (String v : List.of("26.4.0", "26.4.0-alpha.1", "1.21.11.0", "26.1.1.0", "26.3.0-alpha.1-SNAPSHOT")) {
            SemanticVersion semantic = assertInstanceOf(SemanticVersion.class, fabric(v), v);
            assertEquals(v, semantic.getFriendlyString(), v);
        }
        assertEquals(4, ((SemanticVersion) fabric("1.21.11.0")).getVersionComponentCount());
    }

    @Test
    void agreesWithinOneTargetForPublishableVersions() throws VersionParsingException {
        List<String> ordered = List.of("26.4.0-alpha.1", "26.4.0-alpha.2", "26.4.0-alpha.10", "26.4.0-beta.1",
                "26.4.0-rc.1", "26.4.0", "26.4.1-alpha.1", "26.4.1", "26.4.10");
        for (int i = 0; i + 1 < ordered.size(); i++) {
            String a = ordered.get(i);
            String b = ordered.get(i + 1);
            assertTrue(UnifiedVersion.parse(a).compareWithinTarget(UnifiedVersion.parse(b)) < 0);
            assertTrue(fabric(a).compareTo(fabric(b)) < 0, a + " < " + b + " for Fabric");
        }
    }

    /** Difference: SemVer puts the alphanumeric "1-SNAPSHOT" after "1"; Unified sorts X-SNAPSHOT before X. */
    @Test
    void ordersSnapshotsDifferentlyWhichOnlyAffectsDevelopmentBuilds() throws VersionParsingException {
        assertTrue(fabric("26.3.0-alpha.1-SNAPSHOT").compareTo(fabric("26.3.0-alpha.1")) > 0);
        assertTrue(UnifiedVersion.parse("26.3.0-alpha.1-SNAPSHOT")
                .compareWithinTarget(UnifiedVersion.parse("26.3.0-alpha.1")) < 0);
    }

    /** Across targets Fabric compares components, which is meaningless for Unified: never rely on it. */
    @Test
    void ordersAcrossTargetsByComponentsWithoutMeaning() throws VersionParsingException {
        // Unified 1.21.11.0 (Minecraft 1.21.11) vs 1.21.11 (Minecraft 1.21, revision 11): Fabric pads with zeros.
        assertEquals(0, fabric("1.21.11.0").compareTo(fabric("1.21.11")));
        assertTrue(fabric("1.21.11.0").compareTo(fabric("1.21.2.5")) > 0);
    }

    /** Exact Minecraft releases in "depends": one predicate per release; a list matches any of them. */
    @Test
    void exactReleasePredicatesMatchOnlyThatRelease() throws VersionParsingException {
        VersionPredicate exact = VersionPredicate.parse("1.21.11");
        assertTrue(exact.test(fabric("1.21.11")));
        assertTrue(!exact.test(fabric("1.21.1")) && !exact.test(fabric("1.21.11.1")));
        VersionPredicate patch = VersionPredicate.parse("26.1.1");
        assertTrue(patch.test(fabric("26.1.1")) && !patch.test(fabric("26.1")) && !patch.test(fabric("26.1.2")));
    }
}
