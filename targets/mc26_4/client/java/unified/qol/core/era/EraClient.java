package unified.qol.core.era;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.ArgumentType;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.color.ColorLerper;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.DyeColor;
import unified.qol.mixin.CommandSuggestionsEraAccessor;

/** 26.4 client registrations and small lookups (MV2.2 adapter). */
public final class EraClient {
    private EraClient() {}

    public static Object commandArgument(ArgumentType<?> type) {
        return type instanceof SerializableArgument.BrigadierWrapper<?> wrapper ? wrapper.argument() : type;
    }

    public static ParseResults<?> commandParse(CommandSuggestionsEraAccessor source) {
        var result = source.qolUnified$result();
        return result == null ? null : result.parseResults();
    }

    /** Registers an F3 entry once, in the client registry 26.4 uses. */
    public static void registerDebugEntry(Identifier id, DebugScreenEntry entry) {
        if (!BuiltInClientRegistries.DEBUG_SCREEN_ENTRY.containsKey(id)) {
            Registry.register(BuiltInClientRegistries.DEBUG_SCREEN_ENTRY, id, entry);
        }
    }

    /** An ordinary F3 line: 26.4 keeps only priority lines and groups. */
    public static void debugLine(DebugScreenDisplayer displayer, String line) {
        displayer.addPriorityLine(line);
    }

    public static void hudAfterBossBar(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element) {
        HudElementRegistry.attachElementAfter(VanillaHudElements.BOSS_BAR, id,
                g -> element.accept(g, g.deltaTracker()));
    }

    public static SoundEventListener soundListener(Consumer<SoundInstance> played) {
        return (sound, events, range, streaming) -> played.accept(sound);
    }

    /** The dye's diffuse colour, RGB. */
    public static int dyeColor(DyeColor color) {
        return ColorLerper.Type.SHEEP.getColor(color);
    }
}
