package unified.client;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Everything the client's features need from a mod loader's own API (R4): one interface, one implementation per
 * loader, so the features exist once and never name a loader. The adapter only translates events; it decides nothing.
 * Listeners run on the client thread unless a method says otherwise, stay for the whole session (a feature that is off
 * returns at once) and may be added at any time after the client started its components.
 */
public interface LoaderHooks {
    /** An installed mod as players know it. */
    record Mod(String id, String name) {
    }

    /** Where a key mapping applies, when the loader knows. */
    enum KeyUse { UNKNOWN, GAME, SCREEN }

    interface ScreenInit {
        void init(Minecraft minecraft, Screen screen);
    }

    /** The adapter's hooks; set by {@link ClientBootstrap} before any component starts. */
    static LoaderHooks get() {
        LoaderHooks hooks = Holder.hooks;
        if (hooks == null) {
            throw new IllegalStateException("Unified Client is not started");
        }
        return hooks;
    }

    /** For the bootstrap and unit tests. */
    static void install(LoaderHooks hooks) {
        Holder.hooks = hooks;
    }

    // ---- Mods ----

    Path gameDir();

    /** Unified Client's own version, as its loader descriptor states it. */
    String clientVersion();

    boolean isLoaded(String modId);

    /** The mod's display name, or empty when it is not installed. */
    Optional<String> modName(String modId);

    /** The installed mods whose own files contain this path. */
    List<Mod> modsWithFile(String path);

    /** The id of the mod that carries this one inside its file, if any. */
    Optional<String> containingMod(String modId);

    /** Implementations another source set of this build registered under a name; empty on loaders without them. */
    <T> List<T> additions(String name, Class<T> type);

    // ---- Lifecycle ----

    void onStarted(Consumer<Minecraft> listener);

    /** The end of each client tick. */
    void onTick(Consumer<Minecraft> listener);

    void onJoin(Runnable listener);

    /** The connection ended; may run on the network thread. */
    void onDisconnect(Consumer<Minecraft> listener);

    // ---- Input ----

    /** Registers a key mapping; only while the client starts. */
    KeyMapping registerKey(KeyMapping mapping);

    InputConstants.Key boundKey(KeyMapping mapping);

    KeyUse keyUse(KeyMapping mapping);

    /** The player uses a block, before Minecraft handles it; observes only. */
    void onUseBlock(BiConsumer<Level, BlockHitResult> listener);

    // ---- Screens ----

    /** After a screen was opened or initialized again. */
    void onScreenInit(ScreenInit listener);

    ScreenHooks screen(Screen screen);

    /** The screen's widgets, live: an added widget is drawn, narrated and focusable at its place in the list. */
    List<AbstractWidget> widgets(Screen screen);

    // ---- World and drawing ----

    void onChunkLoad(BiConsumer<ClientLevel, ChunkPos> listener);

    void onChunkUnload(BiConsumer<ClientLevel, ChunkPos> listener);

    <T extends TooltipComponent> void tooltip(Class<T> data, Function<T, ClientTooltipComponent> component);

    /** Draws a HUD element right after the boss bars. */
    void hudAfterBossBars(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element);

    /** Once per frame, inside the collection of the level's gizmos. */
    void onLevelExtraction(Consumer<ClientLevel> listener);

    // ---- Resources ----

    /** After each resource reload, once the languages are loaded; registered while the client starts. */
    void onReload(Identifier id, Consumer<ResourceManager> listener);

    /** The server's tags reached the client. */
    void onClientTags(Runnable listener);

    // ---- Network ----

    CompanionChannel companion();

    /** Keeps the one reference; interfaces have no private mutable field. */
    final class Holder {
        private static volatile @Nullable LoaderHooks hooks;

        private Holder() {
        }
    }
}
