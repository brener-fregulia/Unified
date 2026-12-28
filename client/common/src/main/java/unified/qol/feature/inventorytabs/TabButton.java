package unified.qol.feature.inventorytabs;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import unified.qol.core.era.EraTooltip;

/**
 * One tab (inventory-tabs-v1.md §8, SA3.1): an item icon on a frame in the container's grey, lighter and joined to the
 * container when selected. A Shulker Box tab draws the box as vanilla draws the stack (color, Shulker Preview's
 * content icon and both capacity bars come from the shared item decorations), a turquoise edge when Inventory
 * Search matches something inside, and the box's full item tooltip on hover. Drawn with fills, so no texture is
 * copied. Focusable; Enter or Space activates it as a click does. Previous and Next are tabs with a "‹" or "›" label
 * and no item; inactive at either end.
 */
public final class TabButton extends AbstractButton {
    private static final int FACE = 0xFFC6C6C6;
    private static final int FACE_IDLE = 0xFF8B8B8B;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF555555;
    private static final int EDGE = 0xFF000000;
    private static final int FOCUS = 0xFFFFFFFF;
    private static final int BUSY = 0x80000000;
    private static final int MATCH = 0xFF2FD3C5;

    private final Consumer<TabButton> action;
    ItemStack icon = ItemStack.EMPTY;
    String label = "";
    /** Read on every frame from the one presentation state (SA3.2): never a cached copy that can go stale. */
    java.util.function.BooleanSupplier selection = () -> false;

    public boolean isSelected() {
        return selection.getAsBoolean();
    }

    /** Whether the selected look joins the container (no row in between). */
    public boolean isJoined() {
        return joined;
    }

    public boolean isBusy() {
        return busy;
    }

    /** The box's parent menu slot; {@link #PARENT} for the parent's tab, -2 for a page button. */
    public int slot() {
        return slot;
    }

    /** Whether Inventory Search matches something inside this tab's box. */
    public boolean isMatched() {
        return matched;
    }

    public Component narration() {
        return narration;
    }

    static final int PARENT = -1;
    boolean busy;
    boolean matched;
    int slot = -2;
    /** The row touches the container (no other row between them): the selected tab joins it. */
    boolean joined = true;
    Component narration = Component.empty();

    TabButton(Component message, Consumer<TabButton> action) {
        super(0, 0, TabLayout.TAB, TabLayout.TAB, message);
        this.action = action;
    }

    @Override
    public void onPress(InputWithModifiers input) {
        action.accept(this);
    }

    @Override
    protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int x = getX();
        int y = getY();
        int w = getWidth();
        int h = getHeight();
        boolean selected = isSelected();
        // A mouse click leaves the widget focused; only keyboard navigation shows that focus (SA3.2).
        boolean keyboardFocus = isFocused() && net.minecraft.client.Minecraft.getInstance().getLastInputType()
                .isKeyboard();
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, selected ? FACE : FACE_IDLE);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, LIGHT);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, SHADOW);
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, SHADOW);
        if (!icon.isEmpty()) {
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.item(icon, x + (w - 16) / 2, y + (h - 16) / 2);
            if (slot >= 0) g.itemDecorations(font, icon, x + (w - 16) / 2, y + (h - 16) / 2);
        } else if (!label.isEmpty()) {
            var font = net.minecraft.client.Minecraft.getInstance().font;
            g.text(font, label, x + (w - font.width(label)) / 2, y + (h - font.lineHeight) / 2 + 1,
                    active ? 0xFF404040 : 0xFFA0A0A0, false);
        }
        if (selected && joined) {
            // Joined to the container like a creative tab: the face runs over the gap and the container's border.
            // Not when Inventory Search's row is in between: the lighter face alone marks the selected tab (Q-GUI4).
            int j = TabLayout.GAP + 2;
            g.fill(x + 1, y + h - 2, x + w - 1, y + h + j, FACE);
        }
        if (busy) {
            g.fill(x + 1, y + 1, x + w - 1, y + h - 1, BUSY);
        }
        if ((isHovered() || keyboardFocus) && !selected && active) {
            g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0x30FFFFFF);
        }
        if (matched) {
            g.outline(x + 1, y + 1, w - 2, h - 2, MATCH);
        }
        if (keyboardFocus) {
            g.outline(x - 1, y - 1, w + 2, h + 2, FOCUS);
        }
        if (slot >= 0 && isHovered()) {
            // The box's full item tooltip: Enhanced Item Tooltip, Shulker Preview and Inventory Search's label.
            var mc = net.minecraft.client.Minecraft.getInstance();
            EraTooltip.set(g, mc.font, icon, (int) mc.mouseHandler.getScaledXPos(mc.getWindow()),
                    (int) mc.mouseHandler.getScaledYPos(mc.getWindow()));
        }
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, narration);
        if (active) {
            output.add(NarratedElementType.USAGE, Component.translatable("narration.button.usage.focused"));
        }
    }
}
