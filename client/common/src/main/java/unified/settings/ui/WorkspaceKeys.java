package unified.settings.ui;

/** Translation keys of the shared workspace. Every constant exists in en_us and pt_br. */
public final class WorkspaceKeys {
    public static final String TITLE = "unified_settings.title";
    public static final String SEARCH_HINT = "unified_settings.search";
    public static final String EMPTY = "unified_settings.no_modules";
    public static final String NO_MATCHES = "unified_settings.no_matches";
    public static final String NAV_DRAWER = "unified_settings.nav.drawer";
    public static final String NAV_EXPANDED = "unified_settings.nav.expanded";
    public static final String NAV_COLLAPSED = "unified_settings.nav.collapsed";
    public static final String NAV_SELECTED = "unified_settings.nav.selected";
    public static final String NOTE_NO_FEATURES = "unified_settings.nav.no_features";
    public static final String NOTE_FAILED = "unified_settings.nav.failed";
    public static final String BACK = "unified_settings.back";
    public static final String RETRY_SAVE = "unified_settings.retry_save";
    public static final String UNDO_CHANGE = "unified_settings.undo_change";
    public static final String NO_SETTINGS = "unified_settings.no_settings";
    public static final String PROVIDER_FAILED = "unified_settings.provider_failed";
    public static final String PANEL_FAILED = "unified_settings.panel_failed";
    public static final String SWITCH_ON = "unified_settings.switch.on";
    public static final String SWITCH_OFF = "unified_settings.switch.off";
    public static final String SWITCH_NARRATION = "unified_settings.switch.narration";
    public static final String HOME = "unified_settings.home";
    public static final String HOME_HEADING = "unified_settings.home.heading";
    public static final String HOME_INTRO = "unified_settings.home.intro";
    public static final String HOME_MODULES = "unified_settings.home.modules";
    public static final String HOME_OPEN = "unified_settings.home.open";
    public static final String HOME_OPEN_NARRATION = "unified_settings.home.open.narration";
    public static final String HOME_PREFERENCES = "unified_settings.home.preferences";
    public static final String OPENING = "unified_settings.opening_behavior";
    public static final String OPENING_HINT = "unified_settings.opening_behavior.hint";
    public static final String OPENING_HOME = "unified_settings.opening_behavior.home";
    public static final String OPENING_LAST = "unified_settings.opening_behavior.last_feature";
    public static final String EXPERIMENTAL = "unified_settings.experimental";
    public static final String EXPERIMENTAL_HINT = "unified_settings.experimental.hint";
    public static final String EXPERIMENTAL_NO = "unified_settings.experimental.no";
    public static final String EXPERIMENTAL_YES = "unified_settings.experimental.yes";
    public static final String NAV_EXPERIMENTAL = "unified_settings.nav.experimental";
    public static final String PREFERENCES_SAVE_FAILED = "unified_settings.preferences.save_failed";
    public static final String DOCS_FEATURE = "unified_settings.docs.feature";
    public static final String DOCS_FEATURE_HINT = "unified_settings.docs.feature.hint";
    public static final String DOCS_FEATURE_NARRATION = "unified_settings.docs.feature.narration";
    public static final String HOME_DOCUMENTATION = "unified_settings.home.documentation";
    public static final String CHANGELOG = "unified_settings.docs.changelog";
    public static final String CHANGELOG_HINT = "unified_settings.docs.changelog.hint";
    public static final String CHANGELOG_NARRATION = "unified_settings.docs.changelog.narration";
    public static final String MODULE_TAB_NARRATION = "unified_settings.module_tab.narration";
    public static final String UPDATES = "unified_settings.home.updates";
    public static final String UPDATES_INSTALLED = "unified_settings.updates.installed";
    public static final String UPDATES_HINT = "unified_settings.updates.hint";
    public static final String UPDATES_CHECK = "unified_settings.updates.check";
    public static final String UPDATES_CHECKING = "unified_settings.updates.checking";
    public static final String UPDATES_OPEN = "unified_settings.updates.open";
    public static final String UPDATES_OPEN_NARRATION = "unified_settings.updates.open.narration";
    public static final String UPDATES_LAST = "unified_settings.updates.last_check";
    public static final String UPDATES_AUTO = "unified_settings.updates.automatic";
    public static final String UPDATES_AUTO_HINT = "unified_settings.updates.automatic.hint";
    public static final String UPDATES_AUTO_OFF = "unified_settings.updates.automatic.off";
    public static final String UPDATES_AUTO_ON = "unified_settings.updates.automatic.on";
    public static final String UPDATES_CHANNEL = "unified_settings.updates.channel";
    public static final String UPDATES_CHANNEL_HINT = "unified_settings.updates.channel.hint";
    public static final String NAV_HOME_UPDATE = "unified_settings.nav.home_update";

    private WorkspaceKeys() {
    }

    /** A module's description, under the Mod Menu key convention every Unified mod already provides. */
    public static String moduleDescription(String moduleId) {
        return "modmenu.descriptionTranslation." + moduleId;
    }

    /** The text of an update state (UPD2); {@code id} is the state's lower-case name. */
    public static String updateState(String id) {
        return "unified_settings.updates.state." + id;
    }

    /** The name of a release channel. */
    public static String updateChannel(String id) {
        return "unified_settings.updates.channel." + id;
    }
}
