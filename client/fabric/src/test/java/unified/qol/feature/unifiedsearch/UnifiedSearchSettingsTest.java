package unified.qol.feature.unifiedsearch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureMaturity;

class UnifiedSearchSettingsTest {
    @AfterEach
    void deactivate() {
        new UnifiedSearchFeature().disable();
    }

    /** Q-USR1, Q-USR9, Q-USR11 [Approved 2026-12-10]. */
    @Test
    void descriptorMatchesTheApprovedScope() {
        var d = UnifiedSearchSettings.DESCRIPTOR;
        assertEquals("unified_search", d.id());
        assertEquals(FeatureCategory.INVENTORY, d.category());
        assertTrue(d.defaultEnabled(), "default ON");
        assertEquals(ApplyMode.LIVE, d.toggleMode());
        assertEquals(List.of(), d.settings(), "the enable switch only");
        assertEquals(List.of(), d.conflicts(), "JEI is not a conflict");
        // Default ON needs the STABLE gate (EXPERIMENTAL runs only behind the global experimental switch);
        // homologation after the PO's QA is recorded in the documentation, not in this enum.
        assertEquals(FeatureMaturity.STABLE, new UnifiedSearchFeature().maturity());
    }

    @Test
    void switchIsLiveAndInvalidatesPreparedData() {
        assertFalse(UnifiedSearchFeature.isActive());
        var feature = new UnifiedSearchFeature();
        long before = UnifiedSearchResources.generation();
        feature.enable(() -> null);
        assertTrue(UnifiedSearchFeature.isActive());
        long enabled = UnifiedSearchResources.generation();
        assertTrue(enabled > before, "enabling starts a new resource generation");
        feature.disable();
        assertFalse(UnifiedSearchFeature.isActive());
        assertTrue(UnifiedSearchResources.generation() > enabled, "disabling makes every snapshot stale");
    }
}
