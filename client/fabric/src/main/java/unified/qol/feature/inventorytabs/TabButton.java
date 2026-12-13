package unified.qol.feature.inventorytabs;

import java.util.function.Consumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/**
 * One tab (inventory-tabs-v1.md §8): an item icon on a frame in the container's grey, lighter and joined to the
 * container when selected. Drawn with fills, so no texture is copied. Focusable; Enter or Space activates it as a
 * click does. Previous and Next are tabs with a "‹" or "›" label and no item; inactive at either end.
 */
public final class TabButton extends AbstractButton {
    private static final int FACE = 0xFFC6C6C6;
    private static final int FACE_IDLE = 0xFF8B8B8B;
    private static final int LIGHT = 0xFFFFFFFF;
    private static final int SHADOW = 0xFF555555;
    private static final int EDGE = 0xFF000000;
    private static final int FOCUS = 0xFFFFFFFF;
    private static final int BUSY = 0x80000000;

    private final Consumer<TabButton> action;
    ItemStack icon = ItemStack.EMPTY;
    String label = "";
    boolean selected;

    public boolean isSelected() {
        return selected;
    }

    /** Whether the selected look joins the container (no row in between). */
    public boolean isJoined() {
        return joined;
    }

    public boolean isBusy() {
        return busy;
    }

    /** The tab's container, or null for the page button. */
    public TabTarget target() {
        return target;
    }

    public Component narration() {
        return narration;
    }

    boolean busy;
    TabTarget target;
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
        g.fill(x, y, x + w, y + h, EDGE);
        g.fill(x + 1, y + 1, x + w - 1, y + h - 1, selected ? FACE : FACE_IDLE);
        g.fill(x + 1, y + 1, x + w - 1, y + 2, LIGHT);
        g.fill(x + 1, y + 1, x + 2, y + h - 1, LIGHT);
        g.fill(x + 1, y + h - 2, x + w - 1, y + h - 1, SHADOW);
        g.fill(x + w - 2, y + 1, x + w - 1, y + h - 1, SHADOW);
        if (!icon.isEmpty()) {
            g.item(icon, x + (w - 16) / 2, y + (h - 16) / 2);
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
        if ((isHovered() || isFocused()) && !selected && active) {
            g.fill(x + 2, y + 2, x + w - 2, y + h - 2, 0x30FFFFFF);
        }
        if (isFocused()) {
            g.outline(x - 1, y - 1, w + 2, h + 2, FOCUS);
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
