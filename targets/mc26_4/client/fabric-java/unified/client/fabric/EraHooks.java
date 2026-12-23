package unified.client.fabric;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import unified.client.LoaderHooks;

/** The Fabric API calls whose shape differs between Minecraft releases (26.4). */
final class EraHooks {
    private EraHooks() {
    }

    static void hudAfterBossBars(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element) {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, id, g -> element.accept(g, g.deltaTracker()));
    }

    static void beforeExtract(Screen screen, Runnable listener) {
        ScreenEvents.beforeExtract(screen).register((s, g) -> listener.run());
    }

    static void afterExtract(Screen screen, Consumer<GuiGraphicsExtractor> listener) {
        ScreenEvents.afterExtract(screen).register((s, g) -> listener.accept(g));
    }

    static void onLevelExtraction(Consumer<ClientLevel> listener) {
        LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> listener.accept(context.level()));
    }

    static LoaderHooks.KeyUse keyUse(KeyMapping mapping) {
        var context = net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext.of(mapping);
        if (context == net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext.IN_GAME) return LoaderHooks.KeyUse.GAME;
        if (context == net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingContext.IN_SCREEN) return LoaderHooks.KeyUse.SCREEN;
        return LoaderHooks.KeyUse.UNKNOWN;
    }
}
