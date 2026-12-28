package unified.qol.core.era;

import java.util.List;
import java.util.Optional;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/** The one tooltip drawn over a finished screen; the last one asked for wins (version adapter). */
public final class EraTooltip {
    private EraTooltip() {
    }

    public static void set(GuiGraphicsExtractor g, Font font, Component text, int x, int y) {
        g.setTooltipForNextFrame(font, text, x, y);
    }

    public static void set(GuiGraphicsExtractor g, Font font, ItemStack stack, int x, int y) {
        g.setTooltipForNextFrame(font, stack, x, y);
    }

    public static void set(GuiGraphicsExtractor g, Font font, List<Component> lines, Optional<TooltipComponent> image,
            int x, int y) {
        g.setTooltipForNextFrame(font, lines, image, x, y);
    }

    public static void lines(GuiGraphicsExtractor g, Font font, List<Component> lines, int x, int y) {
        g.setComponentTooltipForNextFrame(font, lines, x, y);
    }

    /** No tooltip, not even one already asked for. */
    public static void none(GuiGraphicsExtractor g, int x, int y) {
        g.setTooltipForNextFrame(List.of(), x, y);
    }
}
