package unified.client.forge;

import java.util.function.BiConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;

/** Where the HUD elements are drawn: above the boss bars, under the sleep overlay. */
final class ForgeHud {
    private ForgeHud() {
    }

    static void register(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> draw) {
        AddGuiOverlayLayersEvent.BUS.addListener(event -> event.getLayeredDraw().addAbove(
                ForgeLayeredDraw.PRE_SLEEP_STACK, id, ForgeLayeredDraw.BOSS_OVERLAY, draw::accept));
    }
}
