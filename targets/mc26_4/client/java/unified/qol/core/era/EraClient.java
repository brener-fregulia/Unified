package unified.qol.core.era;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.arguments.ArgumentType;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.stream.Stream;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.color.ColorLerper;
import net.minecraft.client.core.registries.BuiltInClientRegistries;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.components.BossHealthOverlay;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import net.minecraft.client.gui.components.PlayerTabOverlay;
import net.minecraft.client.gui.components.debug.DebugScreenDisplayer;
import net.minecraft.client.gui.components.debug.DebugScreenEntry;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.commands.arguments.SerializableArgument;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.Identifier;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RedstoneWireBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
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

    private static final java.util.Map<Identifier, Object[]> DEBUG_GROUPS = new java.util.HashMap<>();

    /**
     * A titled block of F3 lines (Enhanced Debug metrics): a 26.4 debug group with the title and an accent bar in the
     * metric's color. Rebuilt only when the title (language) or the color changes; render thread.
     */
    public static void debugGroup(DebugScreenDisplayer displayer, Identifier id, String title, int rgb,
            java.util.List<String> lines) {
        Object[] cached = DEBUG_GROUPS.get(id);
        if (cached == null || !title.equals(cached[0]) || rgb != (int) cached[1]) {
            cached = new Object[] {title, rgb, net.minecraft.client.gui.components.debug.DebugGroup.Builder
                    .titled(title).withAccentColor(rgb).build()};
            DEBUG_GROUPS.put(id, cached);
        }
        displayer.addToGroup((net.minecraft.client.gui.components.debug.DebugGroup) cached[2], lines);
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

    // MV2.3: the HUD, the camera and item containers.

    public static boolean hudHidden(Minecraft mc) {
        return mc.gui.hud.isHidden();
    }

    /** F1. */
    public static void toggleHud(Minecraft mc) {
        mc.gui.hud.toggle();
    }

    public static DebugScreenOverlay debugOverlay(Minecraft mc) {
        return mc.gui.hud.getDebugOverlay();
    }

    public static void extractDebugOverlay(Minecraft mc, GuiGraphicsExtractor g) {
        mc.gui.hud.extractDebugOverlay(g);
    }

    public static PlayerTabOverlay tabList(Minecraft mc) {
        return mc.gui.hud.getTabList();
    }

    public static BossHealthOverlay bossOverlay(Minecraft mc) {
        return mc.gui.hud.getBossOverlay();
    }

    public static ChatComponent chat(Minecraft mc) {
        return mc.gui.hud.getChat();
    }

    public static Identifier effectSprite(Holder<MobEffect> effect) {
        return Hud.getMobEffectSprite(effect);
    }

    public static Camera camera(Minecraft mc) {
        return mc.gameRenderer.mainCamera();
    }

    public static Item shulkerBox(DyeColor color) {
        return Items.DYED_SHULKER_BOX.pick(color);
    }

    /** Every slot of a container item in order, empty ones included. */
    public static Stream<ItemStack> copies(ItemContainerContents contents) {
        return contents.itemCopies();
    }

    public static Stream<ItemStack> copies(BundleContents contents) {
        return contents.itemCopies();
    }

    public static int slots(ItemContainerContents contents) {
        return contents.size();
    }

    /** The redstone wire block, whose class name differs between versions. */
    public static final Class<? extends Block> REDSTONE_WIRE = RedstoneWireBlock.class;

    /** Whether either side of a sign runs commands when clicked. */
    public static boolean signHasCommands(SignBlockEntity sign) {
        for (SignTextSlot slot : SignTextSlot.values()) {
            if (sign.getText(slot).hasAnyClickCommands(false)) {
                return true;
            }
        }
        return false;
    }

    public static EntityType<?> zombie() { // not a field: reading it loads the registries
        return EntityTypes.ZOMBIE;
    }

    /** Whether the entity is exactly vanilla's item frame or glow item frame. */
    public static boolean vanillaFrame(Entity entity) {
        return entity.getType() == EntityTypes.ITEM_FRAME || entity.getType() == EntityTypes.GLOW_ITEM_FRAME;
    }

    /** Runs inside vanilla's per-frame gizmo collection, just before it is handed to the renderer. */
    public static void onOutlineExtraction(Consumer<ClientLevel> listener) {
        LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> listener.accept(context.level()));
    }
}
