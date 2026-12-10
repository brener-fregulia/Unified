package unified.qol.feature.unifiedsearch;

import java.util.List;
import unified.qol.core.ApplyMode;
import unified.qol.core.FeatureCategory;
import unified.qol.core.FeatureDescriptor;

/**
 * Unified Search descriptor (unified-search-v1.md §10; Q-USR1, Q-USR9, Q-USR11 [Approved 2026-12-10]): category
 * search (US2.2), on by default, one LIVE switch and no other setting.
 */
public final class UnifiedSearchSettings {
    public static final String ID = "unified_search";

    public static final FeatureDescriptor DESCRIPTOR = new FeatureDescriptor(ID, FeatureCategory.SEARCH, true,
            ApplyMode.LIVE, List.of(), List.of());

    private UnifiedSearchSettings() {
    }
}
