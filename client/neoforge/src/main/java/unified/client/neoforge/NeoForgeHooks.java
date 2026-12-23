package unified.client.neoforge;

import com.mojang.blaze3d.platform.InputConstants;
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
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStartedEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.resources.VanillaClientListeners;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import org.jspecify.annotations.Nullable;
import unified.client.ClientBootstrap;
import unified.client.CompanionChannel;
import unified.client.LoaderHooks;
import unified.client.ScreenHooks;
import unified.qol.core.item.ShulkerSelection;
import unified.qol.feature.foodhud.FoodTooltip;
import unified.qol.feature.shulkerpreview.ShulkerTooltip;

/**
 * {@link LoaderHooks} as thin listeners on NeoForge's events. NeoForge collects some registrations once, while the
 * client starts; those are made then and look up here what a feature, which may be enabled much later, registered.
 */
final class NeoForgeHooks implements LoaderHooks {
    private static final Identifier HUD = Identifier.fromNamespaceAndPath(ClientBootstrap.MOD_ID, "hud");

    private final IEventBus modBus;
    private final NeoForgeCompanionChannel companion;
    private final NeoForgeScreens screens = new NeoForgeScreens();
    private final List<Consumer<Minecraft>> ticks = new CopyOnWriteArrayList<>();
    private final List<BiConsumer<GuiGraphicsExtractor, DeltaTracker>> hud = new CopyOnWriteArrayList<>();
    private final Map<Class<?>, Function<? super TooltipComponent, ClientTooltipComponent>> tooltips = new IdentityHashMap<>();
    /** Set only while NeoForge collects key mappings, which is when the client starts. */
    private @Nullable RegisterKeyMappingsEvent keys;

    NeoForgeHooks(IEventBus modBus) {
        this.modBus = modBus;
        companion = new NeoForgeCompanionChannel(modBus);
        modBus.addListener((RegisterGuiLayersEvent event) ->
                event.registerAbove(VanillaGuiLayers.BOSS_OVERLAY, HUD, (graphics, delta) -> {
                    if (!Minecraft.getInstance().gui.hud.isHidden()) {
                        hud.forEach(element -> element.accept(graphics, delta));
                    }
                }));
        modBus.addListener(EventPriority.LOWEST, (RegisterKeyMappingsEvent event) -> keys = null);
        // NeoForge maps exact classes, collected once: every tooltip data class of the components is named here.
        modBus.addListener((RegisterClientTooltipComponentFactoriesEvent event) -> {
            event.register(FoodTooltip.class, this::component);
            event.register(ShulkerTooltip.class, this::component);
            event.register(ShulkerSelection.Indicator.class, this::component);
        });
    }

    /** Runs {@code start} while NeoForge collects key mappings. */
    void registering(RegisterKeyMappingsEvent event, Runnable start) {
        keys = event;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post tick) -> {
            Minecraft minecraft = Minecraft.getInstance();
            screens.tick();
            ticks.forEach(listener -> listener.accept(minecraft));
        });
        screens.install(NeoForge.EVENT_BUS);
        start.run();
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
        return ModList.get().getModContainerById(ClientBootstrap.MOD_ID)
                .map(mod -> mod.getModInfo().getVersion().toString()).orElse("unknown");
    }

    @Override
    public boolean isLoaded(String modId) {
        return ModList.get().isLoaded(modId);
    }

    @Override
    public Optional<String> modName(String modId) {
        return ModList.get().getModContainerById(modId).map(mod -> mod.getModInfo().getDisplayName());
    }

    @Override
    public List<Mod> modsWithFile(String path) {
        return ModList.get().getMods().stream()
                .filter(mod -> mod.getOwningFile().getFile().getContents().containsFile(path))
                .map(mod -> new Mod(mod.getModId(), mod.getDisplayName())).toList();
    }

    @Override
    public Optional<String> containingMod(String modId) {
        return ModList.get().getModContainerById(modId)
                .map(mod -> mod.getModInfo().getOwningFile().getFile().getDiscoveryAttributes().parent())
                .flatMap(parent -> parent.getModInfos().stream().findFirst()).map(mod -> mod.getModId());
    }

    @Override
    public <T> List<T> additions(String name, Class<T> type) {
        return DevelopmentAdditions.get(name, type);
    }

    @Override
    public void onStarted(Consumer<Minecraft> listener) {
        NeoForge.EVENT_BUS.addListener((ClientStartedEvent event) -> listener.accept(Minecraft.getInstance()));
    }

    @Override
    public void onTick(Consumer<Minecraft> listener) {
        ticks.add(listener);
    }

    @Override
    public void onJoin(Runnable listener) {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn event) -> listener.run());
    }

    @Override
    public void onDisconnect(Consumer<Minecraft> listener) {
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut event) -> {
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
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock event) ->
                listener.accept(event.getLevel(), event.getHitVec()));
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
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Load event) -> {
            if (event.getLevel() instanceof ClientLevel level) {
                listener.accept(level, event.getChunk().getPos());
            }
        });
    }

    @Override
    public void onChunkUnload(BiConsumer<ClientLevel, ChunkPos> listener) {
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload event) -> {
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
        modBus.addListener((AddClientReloadListenersEvent event) -> {
            event.addListener(id, (ResourceManagerReloadListener) listener::accept);
            event.addDependency(VanillaClientListeners.LANGUAGE, id);
        });
    }

    @Override
    public void onClientTags(Runnable listener) {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent.ClientPacketReceived event) -> listener.run());
    }

    @Override
    public CompanionChannel companion() {
        return companion;
    }
}
