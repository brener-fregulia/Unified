package unified.settings.ui

/** Translation keys of the shared workspace. Every constant exists in en_us and pt_br. */
object WorkspaceKeys {
    const val TITLE: String = "unified_settings.title"
    const val SEARCH_HINT: String = "unified_settings.search"
    const val EMPTY: String = "unified_settings.no_modules"
    const val NO_MATCHES: String = "unified_settings.no_matches"
    const val NAV_DRAWER: String = "unified_settings.nav.drawer"
    const val NAV_EXPANDED: String = "unified_settings.nav.expanded"
    const val NAV_COLLAPSED: String = "unified_settings.nav.collapsed"
    const val NAV_SELECTED: String = "unified_settings.nav.selected"
    const val NOTE_NO_FEATURES: String = "unified_settings.nav.no_features"
    const val NOTE_FAILED: String = "unified_settings.nav.failed"
    const val BACK: String = "unified_settings.back"
    const val RETRY_SAVE: String = "unified_settings.retry_save"
    const val UNDO_CHANGE: String = "unified_settings.undo_change"
    const val NO_SETTINGS: String = "unified_settings.no_settings"
    const val PROVIDER_FAILED: String = "unified_settings.provider_failed"
    const val PANEL_FAILED: String = "unified_settings.panel_failed"
    const val SWITCH_ON: String = "unified_settings.switch.on"
    const val SWITCH_OFF: String = "unified_settings.switch.off"
    const val SWITCH_NARRATION: String = "unified_settings.switch.narration"
    const val HOME: String = "unified_settings.home"
    const val HOME_HEADING: String = "unified_settings.home.heading"
    const val HOME_INTRO: String = "unified_settings.home.intro"
    const val HOME_MODULES: String = "unified_settings.home.modules"
    const val HOME_OPEN: String = "unified_settings.home.open"
    const val HOME_OPEN_NARRATION: String = "unified_settings.home.open.narration"
    const val HOME_PREFERENCES: String = "unified_settings.home.preferences"
    const val OPENING: String = "unified_settings.opening_behavior"
    const val OPENING_HINT: String = "unified_settings.opening_behavior.hint"
    const val OPENING_HOME: String = "unified_settings.opening_behavior.home"
    const val OPENING_LAST: String = "unified_settings.opening_behavior.last_feature"
    const val PREFERENCES_SAVE_FAILED: String = "unified_settings.preferences.save_failed"

    /** A module's description, under the Mod Menu key convention every Unified mod already provides. */
    @JvmStatic
    fun moduleDescription(moduleId: String): String = "modmenu.descriptionTranslation.$moduleId"
}
