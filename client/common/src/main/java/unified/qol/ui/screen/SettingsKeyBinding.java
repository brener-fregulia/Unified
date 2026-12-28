package unified.qol.ui.screen;

import unified.client.KeyCategory;
import unified.qol.QolUnifiedClient;

/**
 * The "Unified: QoL" key-mapping category of the feature keys (Zoom, Keyboard Map). The settings workspace opens with
 * the shared "Open Unified Settings" key of Unified Settings; QoL's former settings key is migrated by
 * {@link LegacyKeyMigration}.
 */
public final class SettingsKeyBinding {
    private SettingsKeyBinding() {
    }

    private static KeyCategory category;

    /** The "Unified: QoL" key-mapping category, shared by every Unified: QoL key mapping. */
    public static KeyCategory category() {
        if (category == null) {
            category = KeyCategory.of(QolUnifiedClient.MOD_ID, "main");
        }
        return category;
    }
}
