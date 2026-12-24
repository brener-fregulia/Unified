package unified.client.neoforge;

import java.util.function.BiConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/** The NeoForge calls whose shape differs between Minecraft releases (26.1 and 26.1.1). */
final class EraNeoForge {
    private EraNeoForge() {
    }

    /** A HUD element after the boss bars, not drawn while the player hides the HUD. */
    static void hudAfterBossBars(IEventBus modBus, Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element) {
        modBus.addListener((RegisterGuiLayersEvent event) -> event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, id, (graphics, delta) -> {
            if (!Minecraft.getInstance().options.hideGui) {
                element.accept(graphics, delta);
            }
        }));
    }

    static void onClientTags(Runnable listener) {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent event) -> {
            if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
                listener.run();
            }
        });
    }
}
