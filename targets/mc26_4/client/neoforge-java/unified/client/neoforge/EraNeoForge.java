package unified.client.neoforge;

import java.util.function.BiConsumer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterHudLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaHudLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/** The NeoForge calls whose shape differs between Minecraft releases (26.4). */
final class EraNeoForge {
    private EraNeoForge() {
    }

    /** A HUD element after the boss bars, not drawn while the player hides the HUD. */
    static void hudAfterBossBars(IEventBus modBus, Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element) {
        modBus.addListener((RegisterHudLayersEvent event) -> event.registerAbove(VanillaHudLayers.BOSS_OVERLAY, id, graphics -> {
            if (!Minecraft.getInstance().gui.hud.isHidden()) {
                element.accept(graphics, graphics.deltaTracker());
            }
        }));
    }

    static void onClientTags(Runnable listener) {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent.ClientPacketReceived event) -> listener.run());
    }
}
