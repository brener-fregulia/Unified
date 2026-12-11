package unified.client.fabric;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import unified.settings.ui.UnifiedSettingsScreen;

/**
 * Optional Mod Menu integration (FR1.1; unified-settings-integration.md §29.2): Mod Menu's Configure button for Unified
 * opens the existing Unified Settings workspace, and Back returns to the Mod Menu screen that opened it.
 *
 * <p>Declared only as the {@code modmenu} entry point in {@code fabric.mod.json}. Fabric Loader instantiates it only
 * when Mod Menu asks for {@code modmenu} entry points, so without Mod Menu this class, and every Mod Menu type it names,
 * is never loaded. Mod Menu is a compile-only dependency: never bundled, never required. This is the only class that
 * names a Mod Menu type ({@code ComponentBoundariesTest}).
 */
public final class UnifiedModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<UnifiedSettingsScreen> getModConfigScreenFactory() {
        // The same workspace as the U key and the Options button: one screen, one configuration infrastructure.
        return UnifiedSettingsScreen::new;
    }
}
