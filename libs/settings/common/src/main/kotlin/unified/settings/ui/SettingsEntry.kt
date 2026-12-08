package unified.settings.ui

import com.mojang.blaze3d.platform.InputConstants
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.Font
import net.minecraft.client.gui.components.AbstractWidget
import net.minecraft.client.gui.components.Button
import net.minecraft.client.gui.screens.Screen
import net.minecraft.network.chat.CommonComponents
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.resources.Identifier

/**
 * The library's entry points into the workspace, shared by the loader adapters (Fabric `UnifiedSettingsClient`,
 * NeoForge `UnifiedSettingsNeoForge`): the one key mapping and the one Options button. The adapters only wire these
 * to their loader's registration and screen events; behavior and identifiers live here so both loaders match.
 */
object SettingsEntry {
    const val MOD_ID: String = "unified_settings"
    const val KEY_OPEN: String = "key.unified_settings.open"
    const val OPTIONS_BUTTON: String = "unified_settings.options_button"

    /** The key category's id; the adapter registers the category with its loader. */
    @JvmStatic
    fun categoryId(): Identifier = Identifier.fromNamespaceAndPath(MOD_ID, "unified")

    /** The shared key mapping (default physical U) in [category]; the adapter registers it with its loader. */
    @JvmStatic
    fun createOpenKey(category: KeyMapping.Category): KeyMapping =
        KeyMapping(KEY_OPEN, InputConstants.Type.KEYBOARD, InputConstants.KEY_U, category)

    /** The registered key mapping, once an adapter has registered it; for QoL's key migration and tests. */
    @JvmStatic
    @Volatile
    var openKey: KeyMapping? = null

    /** Client tick: each press of [key] outside any screen opens the workspace. Client thread only. */
    @JvmStatic
    fun onClientTick(minecraft: Minecraft, key: KeyMapping) {
        while (key.consumeClick()) {
            if (minecraft.gui.screen() == null) {
                minecraft.gui.setScreen(UnifiedSettingsScreen(null))
            }
        }
    }

    /**
     * The title screen also opens the workspace with the key, as Unified: QoL's former key did. Returns whether
     * [matches] (the key event matched the unbound-checked key) opened it. Client thread only.
     */
    @JvmStatic
    fun onTitleScreenKey(minecraft: Minecraft, screen: Screen, key: KeyMapping, matches: Boolean): Boolean {
        if (key.isUnbound || !matches) return false
        minecraft.gui.setScreen(UnifiedSettingsScreen(screen))
        return true
    }

    /**
     * The single "Unified Settings…" button for the Options [screen], where it overlaps none of [widgets], or null
     * when no spot fits. The adapter first removes an earlier copy (found with [isOptionsButton]) and adds the result.
     */
    @JvmStatic
    fun optionsButton(screen: Screen, width: Int, height: Int, widgets: List<AbstractWidget>, font: Font): Button? {
        val label = Component.translatable(OPTIONS_BUTTON)
        val buttonWidth = maxOf(90, font.width(label) + 20)
        val done = widgets.firstOrNull { it is Button && it.message == CommonComponents.GUI_DONE }
        val spot = ButtonPlacement.choose(width, height, done?.let(::rect), null, widgets.map(::rect), buttonWidth,
            20) ?: return null
        return Button.builder(label) { Minecraft.getInstance().gui.setScreen(UnifiedSettingsScreen(screen)) }
            .bounds(spot.x, spot.y, spot.width, spot.height).build()
    }

    private fun rect(widget: AbstractWidget) = Rect(widget.x, widget.y, widget.width, widget.height)

    /** Whether [widget] is the library's Options button. */
    @JvmStatic
    fun isOptionsButton(widget: Any?): Boolean = widget is Button &&
        (widget.message.contents as? TranslatableContents)?.key == OPTIONS_BUTTON
}
