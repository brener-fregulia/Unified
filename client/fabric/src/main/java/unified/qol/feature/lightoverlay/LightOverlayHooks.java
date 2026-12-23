package unified.qol.feature.lightoverlay;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.network.chat.Component;
import unified.qol.core.FeatureContext;
import unified.qol.core.SettingsSnapshot;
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
    private static LightGizmo gizmo;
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
        key = KeyMappingHelper.registerKeyMapping(new KeyMapping(KEY, InputConstants.Type.KEYBOARD,
                InputConstants.UNKNOWN.getValue(), SettingsKeyBinding.category()));
        ClientTickEvents.END_CLIENT_TICK.register(LightOverlayHooks::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> minecraft.execute(LightOverlayHooks::reset));
        ClientChunkEvents.CHUNK_LOAD.register((world, chunk) -> {
            if (world == level) {
                SECTIONS.dirtyColumn(chunk.getPos().x(), chunk.getPos().z());
            }
        });
        ClientChunkEvents.CHUNK_UNLOAD.register((world, chunk) -> {
            if (world == level && SECTIONS.unload(chunk.getPos().x(), chunk.getPos().z())) {
                drawn = null;
            }
        });
        // Runs inside vanilla's per-frame gizmo collection, just before it is handed to the renderer.
        LevelExtractionEvents.AFTER_BLOCK_OUTLINE_EXTRACTION.register((context, hit) -> {
            LightGizmo current = gizmo;
            if (current != null && context.level() == level && !Minecraft.getInstance().gui.hud.isHidden()) {
                Gizmos.addGizmo(current);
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
        gizmo = null;
        drawn = null;
    }

    private static void tick(Minecraft minecraft) {
        FeatureContext context = LightOverlayFeature.active();
        while (key.consumeClick()) {
            if (context != null && minecraft.player != null) {
                visible = !visible;
                minecraft.player.sendOverlayMessage(Component.translatable(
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
            gizmo = null;
            drawn = null;
            return;
        }
        int horizontal = settings.getInt(LightOverlaySettings.HORIZONTAL);
        int vertical = settings.getInt(LightOverlaySettings.VERTICAL);
        BlockPos at = minecraft.player.blockPosition();
        boolean changed = SECTIONS.tick(at.getX(), at.getY(), at.getZ(), horizontal, vertical, level.getMinSectionY(),
                level.getMaxSectionY(), ticks++, sampler);
        View view = new View(at, Math.floorMod(Math.round(minecraft.player.getYRot() / 90), 4), settings);
        if (!changed && view.equals(drawn)) {
            return;
        }
        boolean hint = settings.getBoolean(LightOverlaySettings.HINT);
        LightGizmo.Builder builder = new LightGizmo.Builder(view.quadrant, block, sky);
        SECTIONS.visit(at.getX(), at.getY(), at.getZ(), horizontal, vertical, MAX_LABELS,
                (x, y, z, label) -> builder.add(x, y, z, label, hint));
        gizmo = builder.build();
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
        return gizmo == null ? 0 : gizmo.labels();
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
