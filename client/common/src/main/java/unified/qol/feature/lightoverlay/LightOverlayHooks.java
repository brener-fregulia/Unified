package unified.qol.feature.lightoverlay;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import unified.client.LoaderHooks;
import unified.client.era.ClientEra;
import unified.qol.core.FeatureContext;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.era.EraCalls;
import unified.qol.core.era.EraClient;
import unified.qol.core.era.EraWorldQuads;
import unified.qol.ui.screen.SettingsKeyBinding;

/**
 * Glue between Minecraft and the Light Overlay (light-overlay-v1.md §4–§6). Everything runs on the client thread. Reads
 * only the loaded client world; sends nothing.
 */
public final class LightOverlayHooks {
    public static final String KEY = "qol_unified.key.light_overlay";
    /** Numbers drawn at once, whatever the range. */
    static final int MAX_LABELS = 4096;

    private static final LightSections SECTIONS = new LightSections();
    private static KeyMapping key;
    /** Chosen with the shortcut; kept for the session, never saved. */
    private static boolean visible;
    private static ClientLevel level;
    private static LightSampler sampler;
    private static LightPicture picture;
    private static View drawn;
    private static long ticks;

    /** What the current picture was built for. */
    private record View(BlockPos position, int quadrant, SettingsSnapshot settings) {
    }

    private LightOverlayHooks() {
    }

    /** Registers the shortcut (unbound) and the hooks. */
    public static void register() {
        if (key != null) {
            return;
        }
        key = LoaderHooks.get().registerKey(SettingsKeyBinding.category().key(KEY, ClientEra.KEYBOARD,
                InputConstants.UNKNOWN.getValue()));
        LoaderHooks.get().onTick(LightOverlayHooks::tick);
        LoaderHooks.get().onDisconnect(minecraft -> minecraft.execute(LightOverlayHooks::reset));
        LoaderHooks.get().onChunkLoad((world, chunk) -> {
            if (world == level) {
                SECTIONS.dirtyColumn(EraCalls.chunkX(chunk), EraCalls.chunkZ(chunk));
            }
        });
        LoaderHooks.get().onChunkUnload((world, chunk) -> {
            if (world == level && SECTIONS.unload(EraCalls.chunkX(chunk), EraCalls.chunkZ(chunk))) {
                drawn = null;
            }
        });
        // Runs while vanilla collects the frame's level state, before its debug drawing.
        LoaderHooks.get().onLevelExtraction(shown -> {
            LightPicture current = picture;
            if (current != null && shown == level && !EraClient.hudHidden(Minecraft.getInstance())) {
                EraWorldQuads.show(current);
            }
        });
    }

    static void featureDisabled() {
        reset();
    }

    private static void reset() {
        SECTIONS.clear();
        level = null;
        sampler = null;
        picture = null;
        drawn = null;
    }

    private static void tick(Minecraft minecraft) {
        FeatureContext context = LightOverlayFeature.active();
        while (key.consumeClick()) {
            if (context != null && minecraft.player != null) {
                visible = !visible;
                EraCalls.overlayMessage(minecraft.player, Component.translatable(
                        "qol_unified.light_overlay." + (visible ? "shown" : "hidden")));
            }
        }
        if (context == null || !visible || minecraft.level == null || minecraft.player == null) {
            if (level != null) {
                reset();
            }
            return;
        }
        if (minecraft.level != level) { // another world or dimension: nothing of the old one may be drawn
            reset();
            level = minecraft.level;
            sampler = new LightSampler(level);
        }
        SettingsSnapshot settings = context.settings();
        boolean block = settings.getBoolean(LightOverlaySettings.BLOCK);
        boolean sky = settings.getBoolean(LightOverlaySettings.SKY);
        if (!block && !sky) {
            picture = null;
            drawn = null;
            return;
        }
        int horizontal = settings.getInt(LightOverlaySettings.HORIZONTAL);
        int vertical = settings.getInt(LightOverlaySettings.VERTICAL);
        BlockPos at = minecraft.player.blockPosition();
        boolean changed = SECTIONS.tick(at.getX(), at.getY(), at.getZ(), horizontal, vertical, level.getSectionYFromSectionIndex(0),
                level.getSectionYFromSectionIndex(level.getSectionsCount() - 1), ticks++, sampler);
        View view = new View(at, Math.floorMod(Math.round(minecraft.player.getYRot() / 90), 4), settings);
        if (!changed && view.equals(drawn)) {
            return;
        }
        boolean hint = settings.getBoolean(LightOverlaySettings.HINT);
        LightPicture.Builder builder = new LightPicture.Builder(view.quadrant, block, sky);
        SECTIONS.visit(at.getX(), at.getY(), at.getZ(), horizontal, vertical, MAX_LABELS,
                (x, y, z, label) -> builder.add(x, y, z, label, hint));
        picture = builder.build();
        drawn = view;
    }

    // ---- Mixin entry points: changes in the client world ----

    /** A block changed: its own reading and the one of the space above it. */
    public static void blockChanged(ClientLevel world, BlockPos pos) {
        if (world == level && level != null) {
            SECTIONS.dirty(pos.getX() >> 4, pos.getY() >> 4, pos.getZ() >> 4);
            SECTIONS.dirty(pos.getX() >> 4, pos.getY() + 1 >> 4, pos.getZ() >> 4);
        }
    }

    /** The light engine changed a section of the client's world. */
    public static void lightChanged(int x, int y, int z) {
        if (level != null) {
            SECTIONS.dirty(x, y, z);
        }
    }

    // ---- development game tests ----

    public static KeyMapping key() {
        return key;
    }

    public static boolean visible() {
        return visible;
    }

    /** Numbers in the current picture. */
    public static int labels() {
        return picture == null ? 0 : picture.labels();
    }

    public static int cachedSections() {
        return SECTIONS.size();
    }

    /** The reading of a space as {@code {block, sky, height in sixteenths, hint}}, or null if none is drawn there. */
    public static int[] reading(BlockPos space) {
        if (drawn == null) {
            return null;
        }
        int[][] found = {null};
        SECTIONS.visit(drawn.position.getX(), drawn.position.getY(), drawn.position.getZ(),
                drawn.settings.getInt(LightOverlaySettings.HORIZONTAL),
                drawn.settings.getInt(LightOverlaySettings.VERTICAL), MAX_LABELS, (x, y, z, label) -> {
                    if (x == space.getX() && y == space.getY() && z == space.getZ()) {
                        found[0] = new int[] {LightLabel.block(label), LightLabel.sky(label), LightLabel.height(label),
                                LightLabel.hint(label) ? 1 : 0};
                    }
                });
        return found[0];
    }
}
