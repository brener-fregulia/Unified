package unified.settings.api

import net.minecraft.client.gui.screens.Screen

/**
 * What one Unified Client component (QoL, Optimizations) contributes to the Settings system
 * (docs/architecture/unified-settings-integration.md §6, §19). The client bootstrap registers each component's provider
 * explicitly (R1); there is no loader discovery and no separately versioned contract any more. Members with defaults
 * keep their defaults, so a component implements only what it uses.
 *
 * Implementable from Java: properties are getters (`getModuleId()`), and members with defaults are real default
 * methods.
 */
interface UnifiedSettingsProvider {
    /** The component id, e.g. `qol_unified` (the former mod id, still stored by Settings as `last_module`). */
    val moduleId: String

    /** Translation key of the module's display name, owned by the module, e.g. "Unified: QoL". */
    val nameKey: String

    /** Position among modules; see [ModuleOrder]. Lower comes first. */
    val order: Int

    /** Top-level navigation the module offers, for the shared screen. Empty when it has nothing to configure. */
    fun categories(): List<SettingsCategory> = emptyList()

    /**
     * The module's own settings screen, opened over [parent]; null when it has nothing to configure yet. Since 1.1 the
     * shared workspace uses [workspace] instead; this stays for 1.0 providers and is no longer called for a module
     * that offers a workspace.
     */
    fun openSettings(parent: Screen?): Screen?

    /**
     * Since 1.1: the module's part of a new shared workspace session, or null when it has no configurable features
     * (it is then listed with "no configurable features yet"). Called once per opened workspace screen.
     */
    fun workspace(): SettingsWorkspace? = null

    /** Optional abilities for later contract versions, e.g. [Capabilities.SEARCH]. Unknown names are ignored. */
    fun capabilities(): Set<String> = emptySet()
}

/** A category a module shows in navigation. */
data class SettingsCategory(val id: String, val nameKey: String, val featureCount: Int)

/** The approved module order (Q-US5). */
object ModuleOrder {
    const val QOL: Int = 10
    const val OPTIMIZATIONS: Int = 20
    const val GRAPHICS: Int = 30
}

/** Capability names reserved for later contract versions; none is required in 1.0. */
object Capabilities {
    const val SEARCH: String = "search"
    const val EMBEDDED_PANEL: String = "embedded_panel"
}
