package unified.client.forge;

import java.util.function.BiConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** Before Forge 58 there are no HUD layers: {@code HudMixin} draws at the same place, under the sleep overlay. */
public final class ForgeHud {
    private static @Nullable BiConsumer<GuiGraphics, DeltaTracker> elements;

    private ForgeHud() {
    }

    static void register(ResourceLocation id, BiConsumer<GuiGraphics, DeltaTracker> draw) {
        elements = draw;
    }

    public static void draw(GuiGraphics graphics, DeltaTracker delta) {
        if (elements != null) {
            elements.accept(graphics, delta);
        }
    }
}
