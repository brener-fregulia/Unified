package unified.client.forge;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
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
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.client.event.AddGuiOverlayLayersEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.gui.overlay.ForgeLayeredDraw;
import net.minecraftforge.client.settings.KeyConflictContext;
import net.minecraftforge.event.TagsUpdatedEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jspecify.annotations.Nullable;
import unified.client.ClientBootstrap;
import unified.client.CompanionChannel;
import unified.client.LoaderHooks;
import unified.client.ScreenHooks;
import unified.qol.core.item.ShulkerSelection;
import unified.qol.feature.foodhud.FoodTooltip;
import unified.qol.feature.shulkerpreview.ShulkerTooltip;

/**
 * {@link LoaderHooks} as thin listeners on Forge's events. Forge collects some registrations once, while the
 * client starts; those are made then and look up here what a feature, which may be enabled much later, registered.
 */
final class ForgeHooks implements LoaderHooks {
    private static final Identifier HUD = Identifier.fromNamespaceAndPath(ClientBootstrap.MOD_ID, "hud");

    private final ForgeCompanionChannel companion = new ForgeCompanionChannel();
    private final ForgeScreens screens = new ForgeScreens();
    private final List<Consumer<Minecraft>> started = new CopyOnWriteArrayList<>();
    private final List<Consumer<Minecraft>> ticks = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<GuiGraphicsExtractor, DeltaTracker>> hud = new CopyOnWriteArrayList<>();
    private final List<Consumer<ResourceManager>> reloads = new CopyOnWriteArrayList<>();
    private final Map<Class<?>, Function<? super TooltipComponent, ClientTooltipComponent>> tooltips = new IdentityHashMap<>();
    /** Set only while Forge collects key mappings, which is when the client starts. */
    private @Nullable RegisterKeyMappingsEvent keys;
    private boolean running;

    ForgeHooks() {
        AddGuiOverlayLayersEvent.BUS.addListener(event -> event.getLayeredDraw().addAbove(
                ForgeLayeredDraw.PRE_SLEEP_STACK, HUD, ForgeLayeredDraw.BOSS_OVERLAY, (graphics, delta) -> {
                    if (!EraForge.hudHidden()) {
                        hud.forEach(element -> element.accept(graphics, delta));
                    }
                }));
        // Forge maps exact classes, collected once: every tooltip data class of the components is named here.
        RegisterClientTooltipComponentFactoriesEvent.BUS.addListener(event -> {
            event.register(FoodTooltip.class, this::component);
            event.register(ShulkerTooltip.class, this::component);
            event.register(ShulkerSelection.Indicator.class, this::component);
        });
        // Forge collects reload listeners once, before the key mappings with which the components start. Appended, so
        // it runs after vanilla's own listeners, the languages among them.
        RegisterClientReloadListenersEvent.BUS.addListener(event -> event.registerReloadListener(
                (ResourceManagerReloadListener) manager -> reloads.forEach(listener -> listener.accept(manager))));
    }

    /** Runs {@code start} while Forge collects key mappings. */
    void registering(RegisterKeyMappingsEvent event, Runnable start) {
        keys = event;
        // Forge has no event for a client that finished starting; its first tick is the first moment after it.
        TickEvent.ClientTickEvent.Pre.BUS.addListener(tick -> {
            if (!running) {
                running = true;
                started.forEach(listener -> listener.accept(Minecraft.getInstance()));
            }
        });
        TickEvent.ClientTickEvent.Post.BUS.addListener(tick -> {
            Minecraft minecraft = Minecraft.getInstance();
            screens.tick();
            ticks.forEach(listener -> listener.accept(minecraft));
        });
        screens.install();
        start.run();
        keys = null;
    }

    private ClientTooltipComponent component(TooltipComponent data) {
        // Such data exists only once its feature registered the component and is active.
        return tooltips.get(data.getClass()).apply(data);
    }

    @Override
    public Path gameDir() {
        return FMLPaths.GAMEDIR.get();
    }

    @Override
    public String clientVersion() {
        return ModList.getModContainerById(ClientBootstrap.MOD_ID)
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("unknown");
    }

    @Override
    public boolean isLoaded(String modId) {
        return ModList.isLoaded(modId);
    }

    @Override
    public Optional<String> modName(String modId) {
        return ModList.getModContainerById(modId).map(mod -> mod.getModInfo().getDisplayName());
    }

    @Override
    public List<Mod> modsWithFile(String path) {
        return ModList.getMods().stream()
                .filter(mod -> Files.exists(mod.getOwningFile().getFile().findResource(path)))
                .map(mod -> new Mod(mod.getModId(), mod.getDisplayName())).toList();
    }

    /** Forge does not say which file carries a nested mod. */
    @Override
    public Optional<String> containingMod(String modId) {
        return Optional.empty();
    }

    @Override
    public <T> List<T> additions(String name, Class<T> type) {
        return DevelopmentAdditions.get(name, type);
    }

    @Override
    public void onStarted(Consumer<Minecraft> listener) {
        started.add(listener);
    }

    @Override
    public void onTick(Consumer<Minecraft> listener) {
        ticks.add(listener);
    }

    @Override
    public void onJoin(Runnable listener) {
        ClientPlayerNetworkEvent.LoggingIn.BUS.addListener(event -> listener.run());
    }

    @Override
    public void onDisconnect(Consumer<Minecraft> listener) {
        ClientPlayerNetworkEvent.LoggingOut.BUS.addListener(event -> {
            // Also posted, with nothing in it, when the game quits or drops a level that was never joined.
            if (event.getConnection() != null) {
                listener.accept(Minecraft.getInstance());
            }
        });
    }

    @Override
    public KeyMapping registerKey(KeyMapping mapping) {
        if (keys == null) {
            throw new IllegalStateException("Key mappings are registered only while the client starts");
        }
        keys.register(mapping);
        return mapping;
    }

    @Override
    public InputConstants.Key boundKey(KeyMapping mapping) {
        return mapping.getKey();
    }

    @Override
    public KeyUse keyUse(KeyMapping mapping) {
        var context = mapping.getKeyConflictContext();
        return context == KeyConflictContext.IN_GAME ? KeyUse.GAME
                : context == KeyConflictContext.GUI ? KeyUse.SCREEN : KeyUse.UNKNOWN;
    }

    @Override
    public void onUseBlock(BiConsumer<Level, BlockHitResult> listener) {
        PlayerInteractEvent.RightClickBlock.BUS.addListener(event -> {
            listener.accept(event.getLevel(), event.getHitVec());
        });
    }

    @Override
    public void onScreenInit(ScreenInit listener) {
        screens.onInit(listener);
    }

    @Override
    public ScreenHooks screen(Screen screen) {
        return screens.of(screen);
    }

    @Override
    public List<AbstractWidget> widgets(Screen screen) {
        return new ScreenWidgets(screen);
    }

    @Override
    public void onChunkLoad(BiConsumer<ClientLevel, ChunkPos> listener) {
        ChunkEvent.Load.BUS.addListener(event -> {
            if (event.getLevel() instanceof ClientLevel level) {
                listener.accept(level, event.getChunk().getPos());
            }
        });
    }

    @Override
    public void onChunkUnload(BiConsumer<ClientLevel, ChunkPos> listener) {
        ChunkEvent.Unload.BUS.addListener(event -> {
            if (event.getLevel() instanceof ClientLevel level) {
                listener.accept(level, event.getChunk().getPos());
            }
        });
    }

    @Override
    public <T extends TooltipComponent> void tooltip(Class<T> data, Function<T, ClientTooltipComponent> component) {
        tooltips.put(data, d -> component.apply(data.cast(d)));
    }

    @Override
    public void hudAfterBossBars(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element) {
        hud.add(element);
    }

    @Override
    public void onLevelExtraction(Consumer<ClientLevel> listener) {
        LevelExtraction.add(listener);
    }

    @Override
    public void onReload(Identifier id, Consumer<ResourceManager> listener) {
        reloads.add(listener);
    }

    @Override
    public void onClientTags(Runnable listener) {
        TagsUpdatedEvent.BUS.addListener(event -> {
            if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
                listener.run();
            }
        });
    }

    @Override
    public CompanionChannel companion() {
        return companion;
    }
}
