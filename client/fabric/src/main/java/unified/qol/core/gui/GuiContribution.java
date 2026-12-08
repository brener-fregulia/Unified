package unified.qol.core.gui;

import java.util.regex.Pattern;

/**
 * What a feature declares (modular-inventory-gui-v1.md §2.1). Smaller {@code order} is drawn higher (farther from the
 * container); {@code priority} decides who keeps space when not everything fits (lower gives up first).
 * {@code inset} narrows the row's span by that many pixels on each side of the container (for example Search keeps to
 * the slot columns, 7 px in); 0 is the full width.
 *
 * @throws IllegalArgumentException for an id that is not a stable lowercase id or inconsistent sizes
 */
public record GuiContribution(String id, int order, int priority, int preferredHeight, int compactHeight,
        int preferredWidth, int minWidth, GuiAlign align, boolean visible, int inset) {
    private static final Pattern ID = Pattern.compile("[a-z0-9_]+(\\.[a-z0-9_]+)*");

    public GuiContribution {
        require(ID.matcher(id).matches(), "contribution id must be a stable lowercase id: " + id);
        require(compactHeight >= 1 && compactHeight <= preferredHeight, id + ": 0 < compactHeight <= preferredHeight");
        require(minWidth >= 1 && minWidth <= preferredWidth, id + ": 0 < minWidth <= preferredWidth");
        require(inset >= 0, id + ": inset >= 0");
    }

    /** Start-aligned, visible, full width. */
    public GuiContribution(String id, int order, int priority, int preferredHeight, int compactHeight,
            int preferredWidth, int minWidth) {
        this(id, order, priority, preferredHeight, compactHeight, preferredWidth, minWidth, GuiAlign.START, true, 0);
    }

    /** Visible, full width. */
    public GuiContribution(String id, int order, int priority, int preferredHeight, int compactHeight,
            int preferredWidth, int minWidth, GuiAlign align) {
        this(id, order, priority, preferredHeight, compactHeight, preferredWidth, minWidth, align, true, 0);
    }

    /** Full width. */
    public GuiContribution(String id, int order, int priority, int preferredHeight, int compactHeight,
            int preferredWidth, int minWidth, GuiAlign align, boolean visible) {
        this(id, order, priority, preferredHeight, compactHeight, preferredWidth, minWidth, align, visible, 0);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }
}
