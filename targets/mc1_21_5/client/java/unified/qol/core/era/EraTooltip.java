package unified.qol.core.era;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * The one tooltip drawn over a finished screen; the last one asked for wins. 1.21.5 draws a tooltip at once, under what
 * comes later and cut off by a scrolling list, so {@code LateTooltipMixin} draws Unified's when the screen is done.
 */
public final class EraTooltip {
    private static Runnable next;

    private EraTooltip() {
    }

    public static void set(GuiGraphics g, Font font, Component text, int x, int y) {
        next = () -> g.renderTooltip(font, text, x, y);
    }

    public static void set(GuiGraphics g, Font font, ItemStack stack, int x, int y) {
        next = () -> g.renderTooltip(font, stack, x, y);
    }

    public static void set(GuiGraphics g, Font font, List<Component> lines, Optional<TooltipComponent> image, int x,
            int y) {
        next = () -> g.renderTooltip(font, lines, image, x, y);
    }

    public static void lines(GuiGraphics g, Font font, List<Component> lines, int x, int y) {
        next = () -> g.renderComponentTooltip(font, lines, x, y);
    }

    /** No tooltip, not even one of Unified's already asked for. */
    public static void none(GuiGraphics g, int x, int y) {
        next = null;
    }

    public static void draw(GuiGraphics g) {
        Runnable tooltip = next;
        next = null;
        if (tooltip != null) {
            g.pose().pushPose();
            EraPose.nextLayer(g);
            EraPose.nextLayer(g); // over a layer inside the screen too
            tooltip.run();
            g.pose().popPose();
        }
    }
}
