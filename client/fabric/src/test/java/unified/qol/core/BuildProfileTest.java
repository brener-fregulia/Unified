package unified.qol.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import unified.qol.Features;

/** Which build may contain which maturity (docs/development/build-profiles.md). */
class BuildProfileTest {
    private static Set<FeatureMaturity> permitted(BuildProfile profile) {
        var permitted = EnumSet.noneOf(FeatureMaturity.class);
        Arrays.stream(FeatureMaturity.values()).filter(profile::permits).forEach(permitted::add);
        return permitted;
    }

    @Test
    void eachProfileAddsOneMaturity() {
        assertEquals(EnumSet.of(FeatureMaturity.STABLE, FeatureMaturity.EXPERIMENTAL),
                permitted(BuildProfile.PRODUCTION));
        assertEquals(EnumSet.complementOf(EnumSet.of(FeatureMaturity.INTERNAL)), permitted(BuildProfile.PREVIEW));
        assertEquals(EnumSet.allOf(FeatureMaturity.class), permitted(BuildProfile.DEVELOPMENT));
    }

    @Test
    void onlyThePreviewMarkerMakesAPreviewBuild() {
        assertEquals(BuildProfile.PREVIEW, BuildProfile.parse("preview\n"));
        for (String text : List.of("production\n", "", "development", "Preview build", "preview\nx")) {
            assertEquals(BuildProfile.PRODUCTION, BuildProfile.parse(text), text);
        }
        assertNotNull(BuildProfile.class.getResource(BuildProfile.RESOURCE), "the marker is packaged");
        assertEquals(BuildProfile.PRODUCTION, BuildProfile.current(false), "this source set is the production build");
        assertEquals(BuildProfile.DEVELOPMENT, BuildProfile.current(true));
    }

    private static TestFeature feature(String id, FeatureMaturity maturity) {
        TestFeature feature = TestFeature.live(id);
        feature.maturity = maturity;
        return feature;
    }

    @Test
    void aFeatureWhoseMaturityDoesNotBelongStopsTheStart() {
        var preview = feature("sample_preview", FeatureMaturity.PREVIEW);
        var internal = feature("sample_internal", FeatureMaturity.INTERNAL);
        int production = Features.createRegistry().features().size();
        assertThrows(IllegalStateException.class,
                () -> Features.createRegistry(BuildProfile.PRODUCTION, List.of(preview)));
        assertEquals(production + 1, Features.createRegistry(BuildProfile.PREVIEW, List.of(preview)).features().size());
        assertThrows(IllegalStateException.class,
                () -> Features.createRegistry(BuildProfile.PREVIEW, List.of(internal)));
        assertEquals(production + 2,
                Features.createRegistry(BuildProfile.DEVELOPMENT, List.of(preview, internal)).features().size());
    }

    @Test
    void aPreviewFeatureFollowsTheExperimentalPreference() {
        assertTrue(FeatureMaturity.PREVIEW.gated() && FeatureMaturity.EXPERIMENTAL.gated());
        assertFalse(FeatureMaturity.STABLE.gated() || FeatureMaturity.INTERNAL.gated());
    }
}
