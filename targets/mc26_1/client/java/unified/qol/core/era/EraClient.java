package unified.qol.core.era;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.ArgumentType;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntries;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import unified.qol.mixin.CommandSuggestionsEraAccessor;

/** 26.1.x client registrations and small lookups (MV2.3 adapter): the HUD is still Gui itself. */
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

    // MV2.3: the HUD, the camera and item containers.

    public static boolean hudHidden(Minecraft mc) {
        return mc.options.hideGui;
    }

    /** F1. */
    public static void toggleHud(Minecraft mc) {
        mc.options.hideGui = !mc.options.hideGui;
    }

    public static DebugScreenOverlay debugOverlay(Minecraft mc) {
        return mc.gui.getDebugOverlay();
    }

    public static void extractDebugOverlay(Minecraft mc, GuiGraphicsExtractor g) {
        mc.gui.extractDebugOverlay(g);
    }

    public static PlayerTabOverlay tabList(Minecraft mc) {
        return mc.gui.getTabList();
    }

    public static BossHealthOverlay bossOverlay(Minecraft mc) {
        return mc.gui.getBossOverlay();
    }

    public static ChatComponent chat(Minecraft mc) {
        return mc.gui.getChat();
    }

    public static Identifier effectSprite(Holder<MobEffect> effect) {
        return Gui.getMobEffectSprite(effect);
    }

    public static Camera camera(Minecraft mc) {
        return mc.gameRenderer.getMainCamera();
    }

    public static Item shulkerBox(DyeColor color) {
        return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(color.getName() + "_shulker_box"));
    }

    /** Every slot of a container item in order, empty ones included. */
    public static Stream<ItemStack> copies(ItemContainerContents contents) {
        return contents.allItemsCopyStream();
    }

    public static Stream<ItemStack> copies(BundleContents contents) {
        return contents.itemCopyStream();
    }

    public static int slots(ItemContainerContents contents) {
        return (int) contents.allItemsCopyStream().count();
    }

    /** The redstone wire block, whose class name differs between versions. */
    public static final Class<? extends Block> REDSTONE_WIRE = RedStoneWireBlock.class;

    /** Whether either side of a sign runs commands when clicked. */
    public static boolean signHasCommands(SignBlockEntity sign) {
        var player = Minecraft.getInstance().player;
        return sign.getFrontText().hasAnyClickCommands(player) || sign.getBackText().hasAnyClickCommands(player);
    }

    public static EntityType<?> zombie() { // not a field: reading it loads the registries
        return EntityType.ZOMBIE;
    }

    /** Whether the entity is exactly vanilla's item frame or glow item frame. */
    public static boolean vanillaFrame(Entity entity) {
        return entity.getType() == EntityType.ITEM_FRAME || entity.getType() == EntityType.GLOW_ITEM_FRAME;
    }

    /** Runs inside vanilla's per-frame gizmo collection, just before it is handed to the renderer. */
    public static void onOutlineExtraction(Consumer<ClientLevel> listener) {
        LevelRenderEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> listener.accept(context.level()));
    }
}
