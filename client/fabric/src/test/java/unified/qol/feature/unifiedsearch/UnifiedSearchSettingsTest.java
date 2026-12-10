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
import unified.qol.search.item.ItemSearchResources;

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
    void switchIsLiveAndRetainsTheSharedDataWhileOn() {
        assertFalse(UnifiedSearchFeature.isActive());
        var feature = new UnifiedSearchFeature();
        int users = ItemSearchResources.users();
        long before = ItemSearchResources.generation();
        feature.enable(() -> null);
        feature.enable(() -> null);
        assertTrue(UnifiedSearchFeature.isActive());
        assertEquals(users + 1, ItemSearchResources.users(), "retained once, however often enabled");
        long enabled = ItemSearchResources.generation();
        assertTrue(enabled > before, "enabling starts a new generation");
        feature.disable();
        feature.disable();
        assertFalse(UnifiedSearchFeature.isActive());
        assertEquals(users, ItemSearchResources.users(), "released once: another feature's hold is kept");
        assertTrue(ItemSearchResources.generation() > enabled, "disabling makes prepared data stale");
    }
}
