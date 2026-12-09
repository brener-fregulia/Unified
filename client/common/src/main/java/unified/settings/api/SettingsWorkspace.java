package unified.settings.api;

import java.util.List;

/**
 * One module's part of the shared settings workspace for one settings session (contract 1.1,
 * docs/architecture/unified-settings-integration.md §20). The library owns the frame: title, search, the module /
 * category / feature sidebar, the drawer, the footer with Back (and Retry / Undo after a failed save), and the layout.
 * The module owns everything inside a feature's panel: its switch, description, comparison, tools and setting rows,
 * plus its configuration values, validation, persistence and applying them. The library never reads or writes a
 * module's configuration.
 *
 * <p>Created by {@link UnifiedSettingsProvider#workspace()} once per opened workspace screen and kept while that screen
 * lives, including while a module's tool screen is shown over it. Every call is made on the client thread; a call that
 * throws is logged with the module id and isolates that module only. Members with a default need no override.
 */
public interface SettingsWorkspace {
    /** The module's features, in display order. Categories appear in the order their first feature does. */
    List<WorkspaceFeature> features();

    /** Called once, before the first {@link #features()} call, with the screen's services for this module. */
    default void attach(WorkspaceHost host) {
    }

    /** The screen is being (re)built, e.g. after returning from a tool screen. Commit pending tool edits here. */
    default void opened() {
    }

    /**
     * Adds the panel of {@code featureId} (one of this module's features) to the screen inside {@code area}: the sticky
     * header at {@link PanelArea#getY()} and the scrolling content below it.
     */
    void panel(String featureId, PanelArea area);

    /** The screen is about to rebuild its widgets: remember scroll positions or similar view state. */
    default void beforeRebuild() {
    }

    /**
     * Since contract 1.2: whether {@code featureId} is classified experimental by its module (§23). The sidebar marks
     * it; the module itself locks its switch and keeps it from running while {@link ExperimentalFeatures#enabled()} is
     * false.
     */
    default boolean experimental(String featureId) {
        return false;
    }

    /** Whether {@code featureId} has input that is not a valid value yet; the sidebar flags it. */
    default boolean flagged(String featureId) {
        return false;
    }

    /** The last change of this module could not be saved: the footer offers Retry and Undo. */
    default boolean saveFailed() {
        return false;
    }

    /** Footer Retry after a failed save. */
    default void retrySave() {
    }

    /** Footer Undo after a failed save: drop the change and show what is stored. */
    default void undoChange() {
    }

    /** The workspace screen is closing (Back or Escape). Drop anything unsaved. */
    default void closed() {
    }
}
