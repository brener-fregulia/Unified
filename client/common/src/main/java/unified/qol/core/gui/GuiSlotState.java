package unified.qol.core.gui;

/** The coordinator's decision for one contribution. */
public enum GuiSlotState {
    /** Preferred height. */
    FULL,
    /** Compact height. */
    COMPACT,
    /** Visible but no room: the feature uses its own fallback (for example an icon) or shows nothing. */
    COLLAPSED,
    /** Not visible: no space reserved. */
    HIDDEN,
}
