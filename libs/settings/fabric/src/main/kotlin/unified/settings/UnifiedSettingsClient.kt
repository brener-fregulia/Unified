package unified.settings

import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents
import net.fabricmc.fabric.api.client.screen.v1.Screens
import net.minecraft.client.KeyMapping
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.TitleScreen
import net.minecraft.client.gui.screens.options.OptionsScreen
import unified.settings.ui.SettingsEntry

/**
 * Unified Settings (Library) entrypoint for Fabric. Fabric loads exactly one copy however many Unified mods nest it
 * (§18), so the key mapping and the Options button below exist once. Initialization only registers them; providers
 * are read when the screen first opens. The behavior itself is shared with NeoForge in [SettingsEntry].
 */
class UnifiedSettingsClient : ClientModInitializer {
    override fun onInitializeClient() {
        val category = KeyMapping.Category.register(SettingsEntry.categoryId())
        val key = KeyMappingHelper.registerKeyMapping(SettingsEntry.createOpenKey(category))
        SettingsEntry.openKey = key
        ClientTickEvents.END_CLIENT_TICK.register { minecraft -> SettingsEntry.onClientTick(minecraft, key) }
        ScreenEvents.AFTER_INIT.register { _, screen, width, height ->
            if (screen is OptionsScreen) {
                addOptionsButton(screen, width, height)
            }
            if (screen is TitleScreen) {
                ScreenKeyboardEvents.afterKeyPress(screen).register { s, event ->
                    SettingsEntry.onTitleScreenKey(Screens.getMinecraft(s), s, key, key.matches(event))
                }
            }
        }
    }

    /** Adds the single "Unified Settings…" button where it overlaps nothing; replaces it after a resize (found by key). */
    private fun addOptionsButton(screen: Screen, width: Int, height: Int) {
        val widgets = Screens.getWidgets(screen)
        widgets.removeIf(SettingsEntry::isOptionsButton)
        SettingsEntry.optionsButton(screen, width, height, widgets, Screens.getFont(screen))?.let(widgets::add)
    }

    companion object {
        const val MOD_ID: String = SettingsEntry.MOD_ID
        const val KEY_OPEN: String = SettingsEntry.KEY_OPEN
        const val OPTIONS_BUTTON: String = SettingsEntry.OPTIONS_BUTTON

        /** The shared key mapping; for QoL's key migration and development game tests. */
        @JvmStatic
        val openKey: KeyMapping?
            get() = SettingsEntry.openKey

        /** Whether [widget] is the library's Options button; for development game tests. */
        @JvmStatic
        fun isOptionsButton(widget: Any?): Boolean = SettingsEntry.isOptionsButton(widget)
    }
}
