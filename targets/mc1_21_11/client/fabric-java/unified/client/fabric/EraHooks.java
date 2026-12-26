package unified.client.fabric;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import unified.client.LoaderHooks;

/** The Fabric API calls whose shape differs between Minecraft releases (1.21.11). */
final class EraHooks {
    private EraHooks() {
    }

    static void hudAfterBossBars(Identifier id, BiConsumer<GuiGraphics, DeltaTracker> element) {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, id, element::accept);
    }

    static void beforeExtract(Screen screen, Runnable listener) {
        ScreenEvents.beforeRender(screen).register((s, g, mouseX, mouseY, delta) -> listener.run());
    }

    static void afterExtract(Screen screen, Consumer<GuiGraphics> listener) {
        ScreenEvents.afterRender(screen).register((s, g, mouseX, mouseY, delta) -> listener.accept(g));
    }

    static void onLevelExtraction(Consumer<ClientLevel> listener) {
        WorldRenderEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> listener.accept(context.world()));
    }

    /** Fabric API names no context before 26.4. */
    static LoaderHooks.KeyUse keyUse(KeyMapping mapping) {
        return LoaderHooks.KeyUse.UNKNOWN;
    }
}
