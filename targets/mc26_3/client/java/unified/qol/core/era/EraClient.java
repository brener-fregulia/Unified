package unified.qol.core.era;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.ArgumentType;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import unified.qol.mixin.CommandSuggestionsEraAccessor;

/** 26.3 client registrations and small lookups (MV2.2 adapter). */
public final class EraClient {
    private EraClient() {}

    public static Object commandArgument(ArgumentType<?> type) {
        return type;
    }

    public static ParseResults<?> commandParse(CommandSuggestionsEraAccessor source) {
        return source.qolUnified$parse();
    }

    /** Registers an F3 entry once. */
    public static void registerDebugEntry(Identifier id, DebugScreenEntry entry) {
        if (DebugScreenEntries.getEntry(id) == null) {
            DebugScreenEntries.register(id, entry);
        }
    }

    /** An ordinary F3 line. */
    public static void debugLine(DebugScreenDisplayer displayer, String line) {
        displayer.addLine(line);
    }

    /**
     * A titled block of F3 lines (Enhanced Debug metrics). 26.3 groups have no title or accent: the lines are grouped
     * under the identifier and the first line names the metric's subject.
     */
    public static void debugGroup(DebugScreenDisplayer displayer, Identifier id, String title, int rgb,
            java.util.List<String> lines) {
        displayer.addToGroup(id, lines);
    }

    public static void hudAfterBossBar(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element) {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, id, element::accept);
    }

    public static SoundEventListener soundListener(Consumer<SoundInstance> played) {
        return (sound, events, range) -> played.accept(sound);
    }

    /** The dye's diffuse colour, RGB. */
    public static int dyeColor(DyeColor color) {
        return color.getTextureDiffuseColor();
    }
}
