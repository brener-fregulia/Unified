package unified.client.forge;

import java.util.function.BiConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Where the HUD elements are drawn: above the boss bars, under the sleep overlay (Forge 58). */
final class ForgeHud {
    private ForgeHud() {
    }

    static void register(ResourceLocation id, BiConsumer<GuiGraphics, DeltaTracker> draw) {
        AddGuiOverlayLayersEvent.getBus(FMLJavaModLoadingContext.get().getModBusGroup()).addListener(event -> event.getLayeredDraw().addAbove(
                ForgeLayeredDraw.PRE_SLEEP_STACK, id, ForgeLayeredDraw.BOSS_OVERLAY, draw::accept));
    }
}
