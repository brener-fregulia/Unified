package unified.settings.ui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The sidebar tree (moved from Unified: QoL, settings-ux-v1.md §4.1, §9.1): optional module rows, category rows with
 * an arrow and feature count, indented feature rows with a selection marker, and indented setting rows while
 * searching. Every row is a 20 px button, so mouse, Enter/Space, Tab and narration work like vanilla; Left/Right
 * collapse and expand a module or category.
 */
public final class NavList extends ContainerObjectSelectionList<NavList.Entry> {
    public static final int ROW = 20;
    private static final int INDENT = 8;
    private static final int SELECTED_BG = 0x50FFFFFF;
    private static final int HOVER_BG = 0x28FFFFFF;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int FEATURE = 0xFFE0E0E0;
    private static final int CATEGORY = 0xFFFFD866;
    private static final int MUTED = 0xFFA8A8A8;
    private static final int FLAG = 0xFFFF7070;

    /** What a row does when used; {@code expand} is null for Enter/click, true/false for Right/Left. */
    @FunctionalInterface
    public interface Action {
        void run(WorkspaceNavigation.Row row, @Nullable Boolean expand);
    }

    public NavList(Minecraft minecraft, int width, int height, int y) {
        super(minecraft, width, height, y, ROW);
    }

    public void setRows(Font font, List<WorkspaceNavigation.Row> rows, Function<WorkspaceNavigation.Row, Component> label,
            Action action) {
        clearEntries();
        for (WorkspaceNavigation.Row row : rows) {
            Component text = label.apply(row);
            RowButton button = new RowButton(font, row, text, action);
            // Narrow sidebars truncate names; the full name stays available on hover.
            button.setTooltip(Tooltip.create(text));
            if (row.kind() == WorkspaceNavigation.Kind.NOTE) {
                button.active = false;
            }
            addEntry(new Entry(button));
        }
    }

    /** Keeps the selected feature in view after the tree changed (expand, search, return from a tool). */
    public void revealSelected() {
        for (Entry entry : children()) {
            if (entry.button().getRow().selected()) {
                scrollToEntry(entry);
                return;
            }
        }
    }

    /** The row buttons; for development game tests. */
    public List<RowButton> buttons() {
        List<RowButton> buttons = new ArrayList<>(children().size());
        for (Entry entry : children()) {
            buttons.add(entry.button());
        }
        return buttons;
    }

    @Override
    public int getRowWidth() {
        return getWidth() - 8;
    }

    @Override
    protected int scrollBarX() {
        return getRight() - 6;
    }

    public static final class Entry extends ContainerObjectSelectionList.Entry<Entry> {
        private final RowButton button;
        private final List<RowButton> children;

        public Entry(RowButton button) {
            this.button = button;
            this.children = List.of(button);
        }

        public RowButton button() {
            return button;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor g, int mouseX, int mouseY, boolean hovered, float delta) {
            button.setX(getContentX());
            button.setY(getContentY());
            button.setWidth(getContentWidth());
            button.extractRenderState(g, mouseX, mouseY, delta);
        }

        @Override
        public List<? extends GuiEventListener> children() {
            return children;
        }

        @Override
        public List<? extends NarratableEntry> narratables() {
            return children;
        }
    }

    /** One sidebar row. Its message is the plain translated name, so screens and tests can find it by key. */
    public static final class RowButton extends AbstractButton {
        private final Font font;
        private final WorkspaceNavigation.Row row;
        private final Action action;

        public RowButton(Font font, WorkspaceNavigation.Row row, Component label, Action action) {
            super(0, 0, 100, ROW - 2, label);
            this.font = font;
            this.row = row;
            this.action = action;
        }

        public WorkspaceNavigation.Row getRow() {
            return row;
        }

        @Override
        public void onPress(InputWithModifiers input) {
            action.run(row, null);
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            boolean expandable = row.kind() == WorkspaceNavigation.Kind.CATEGORY
                    || row.kind() == WorkspaceNavigation.Kind.MODULE;
            if (expandable && (event.key() == InputConstants.KEY_RIGHT || event.key() == InputConstants.KEY_LEFT)) {
                action.run(row, event.key() == InputConstants.KEY_RIGHT);
                return true;
            }
            return super.keyPressed(event);
        }

        @Override
        protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
            int x = getX();
            int y = getY();
            int w = getWidth();
            int h = getHeight();
            if (row.selected()) {
                g.fill(x, y, x + w, y + h, SELECTED_BG);
                g.fill(x, y, x + 2, y + h, CATEGORY); // accent bar on the selected feature
            } else if ((isHovered() || isFocused()) && active) {
                g.fill(x, y, x + w, y + h, HOVER_BG);
            }
            if (isFocused()) {
                g.outline(x, y, w, h, TEXT);
            }
            int ty = y + (h - font.lineHeight) / 2 + 1;
            int indent = row.depth() * INDENT;
            switch (row.kind()) {
                case HOME -> {
                    g.text(font, "⌂", x + 4, ty, TEXT, true);
                    g.text(font, fit(getMessage().getString(), w - 17), x + 14, ty, TEXT, true);
                }
                case MODULE, CATEGORY -> {
                    boolean module = row.kind() == WorkspaceNavigation.Kind.MODULE;
                    int color = module ? TEXT : CATEGORY;
                    String arrow = row.expanded() ? "▼" : "▶";
                    String count = Integer.toString(row.count());
                    int countWidth = font.width(count);
                    g.text(font, arrow, x + 4 + indent, ty, color, true);
                    int textX = x + 14 + indent;
                    boolean showCount = !module && w - (textX - x) - countWidth - 6 > 30;
                    int textWidth = w - (textX - x) - (showCount ? countWidth + 8 : 3);
                    g.text(font, fit(getMessage().getString(), textWidth), textX, ty, color, true);
                    if (showCount) {
                        g.text(font, count, x + w - countWidth - 4, ty, MUTED, true);
                    }
                }
                case FEATURE -> {
                    // Indented under the category name; the accent bar and background mark the selection.
                    int textX = x + 18 + indent;
                    String flag = row.flagged() ? " !" : "";
                    int flagWidth = font.width(flag);
                    String name = fit(getMessage().getString(), w - (textX - x) - flagWidth - 3);
                    g.text(font, name, textX, ty, row.selected() ? TEXT : FEATURE, true);
                    if (row.flagged()) {
                        g.text(font, flag, textX + font.width(name), ty, FLAG, true);
                    }
                }
                case SETTING -> {
                    int textX = x + 26 + indent;
                    g.text(font, fit("· " + getMessage().getString(), w - (textX - x) - 3), textX, ty, MUTED, true);
                }
                case NOTE -> {
                    int textX = x + 14 + indent;
                    g.text(font, fit(getMessage().getString(), w - (textX - x) - 3), textX, ty, MUTED, true);
                }
            }
        }

        private String fit(String text, int width) {
            if (font.width(text) <= width) {
                return text;
            }
            return font.plainSubstrByWidth(text, Math.max(0, width - font.width("..."))) + "...";
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            Component state = switch (row.kind()) {
                case MODULE, CATEGORY -> Component.translatable(
                        row.expanded() ? WorkspaceKeys.NAV_EXPANDED : WorkspaceKeys.NAV_COLLAPSED, row.count());
                case FEATURE, HOME -> row.selected() ? Component.translatable(WorkspaceKeys.NAV_SELECTED)
                        : Component.empty();
                default -> Component.empty();
            };
            output.add(NarratedElementType.TITLE, Component.empty().append(getMessage()).append(" ").append(state));
            if (active) {
                output.add(NarratedElementType.USAGE, Component.translatable("narration.button.usage.focused"));
            }
        }
    }
}
