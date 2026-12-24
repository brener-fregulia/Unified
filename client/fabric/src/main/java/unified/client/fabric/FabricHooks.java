package unified.client.fabric;

import com.mojang.blaze3d.platform.InputConstants;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientChunkEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.ClientTooltipComponentCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.lifecycle.v1.CommonLifecycleEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.fabricmc.fabric.api.resource.v1.reloader.ResourceReloaderKeys;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import unified.client.ClientBootstrap;
import unified.client.CompanionChannel;
import unified.client.LoaderHooks;
import unified.client.ScreenHooks;

/** {@link LoaderHooks} as thin calls into Fabric Loader and Fabric API. */
final class FabricHooks implements LoaderHooks {
    private final FabricLoader loader = FabricLoader.getInstance();
    private final FabricCompanionChannel companion = new FabricCompanionChannel();

    @Override
    public Path gameDir() {
        return loader.getGameDir();
    }

    @Override
    public String clientVersion() {
        return loader.getModContainer(ClientBootstrap.MOD_ID)
                .map(mod -> mod.getMetadata().getVersion().getFriendlyString()).orElse("unknown");
    }

    @Override
    public boolean isLoaded(String modId) {
        return loader.isModLoaded(modId);
    }

    @Override
    public Optional<String> modName(String modId) {
        return loader.getModContainer(modId).map(mod -> mod.getMetadata().getName());
    }

    @Override
    public List<Mod> modsWithFile(String path) {
        return loader.getAllMods().stream().filter(mod -> mod.findPath(path).isPresent())
                .map(mod -> new Mod(mod.getMetadata().getId(), mod.getMetadata().getName())).toList();
    }

    @Override
    public Optional<String> containingMod(String modId) {
        return loader.getModContainer(modId).flatMap(ModContainer::getContainingMod).map(mod -> mod.getMetadata().getId());
    }

    @Override
    public <T> List<T> additions(String name, Class<T> type) {
        return loader.getEntrypoints(name, type);
    }

    @Override
    public void onStarted(Consumer<Minecraft> listener) {
        ClientLifecycleEvents.CLIENT_STARTED.register(listener::accept);
    }

    @Override
    public void onTick(Consumer<Minecraft> listener) {
        ClientTickEvents.END_CLIENT_TICK.register(listener::accept);
    }

    @Override
    public void onJoin(Runnable listener) {
        ClientPlayConnectionEvents.JOIN.register((handler, sender, minecraft) -> listener.run());
    }

    @Override
    public void onDisconnect(Consumer<Minecraft> listener) {
        ClientPlayConnectionEvents.DISCONNECT.register((handler, minecraft) -> listener.accept(minecraft));
    }

    @Override
    public KeyMapping registerKey(KeyMapping mapping) {
        return KeyMappingHelper.registerKeyMapping(mapping);
    }

    @Override
    public InputConstants.Key boundKey(KeyMapping mapping) {
        return KeyMappingHelper.getBoundKeyOf(mapping);
    }

    @Override
    public KeyUse keyUse(KeyMapping mapping) {
        return EraHooks.keyUse(mapping);
    }

    @Override
    public void onUseBlock(BiConsumer<Level, BlockHitResult> listener) {
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            listener.accept(level, hit);
            return InteractionResult.PASS;
        });
    }

    @Override
    public void onScreenInit(ScreenInit listener) {
        ScreenEvents.AFTER_INIT.register((minecraft, screen, width, height) -> listener.init(minecraft, screen));
    }

    @Override
    public ScreenHooks screen(Screen screen) {
        return new FabricScreen(screen);
    }

    @Override
    public List<AbstractWidget> widgets(Screen screen) {
        return Screens.getWidgets(screen);
    }

    @Override
    public void onChunkLoad(BiConsumer<ClientLevel, ChunkPos> listener) {
        ClientChunkEvents.CHUNK_LOAD.register((level, chunk) -> listener.accept(level, chunk.getPos()));
    }

    @Override
    public void onChunkUnload(BiConsumer<ClientLevel, ChunkPos> listener) {
        ClientChunkEvents.CHUNK_UNLOAD.register((level, chunk) -> listener.accept(level, chunk.getPos()));
    }

    @Override
    public <T extends TooltipComponent> void tooltip(Class<T> data, Function<T, ClientTooltipComponent> component) {
        ClientTooltipComponentCallback.EVENT.register(d -> data.isInstance(d) ? component.apply(data.cast(d)) : null);
    }

    @Override
    public void hudAfterBossBars(Identifier id, BiConsumer<GuiGraphicsExtractor, DeltaTracker> element) {
        EraHooks.hudAfterBossBars(id, element);
    }

    @Override
    public void onLevelExtraction(Consumer<ClientLevel> listener) {
        EraHooks.onLevelExtraction(listener);
    }

    @Override
    public void onReload(Identifier id, Consumer<ResourceManager> listener) {
        ResourceLoader resources = ResourceLoader.get(PackType.CLIENT_RESOURCES);
        resources.registerReloadListener(id, (ResourceManagerReloadListener) listener::accept);
        resources.addListenerOrdering(ResourceReloaderKeys.Client.LANGUAGES, id);
    }

    @Override
    public void onClientTags(Runnable listener) {
        CommonLifecycleEvents.TAGS_LOADED.register((registries, client) -> {
            if (client) {
                listener.run();
            }
        });
    }

    @Override
    public CompanionChannel companion() {
        return companion;
    }

    /** Fabric keeps one set of events per screen and init; {@link Order} is an event phase. */
    private record FabricScreen(Screen screen) implements ScreenHooks {
        private static final Identifier FIRST = Identifier.fromNamespaceAndPath("unified_client", "first");
        private static final Identifier VIEW = Identifier.fromNamespaceAndPath("unified_client", "view");

        private static <T> void add(Event<T> event, Order order, T listener) {
            event.addPhaseOrdering(FIRST, VIEW);
            event.addPhaseOrdering(VIEW, Event.DEFAULT_PHASE);
            event.register(switch (order) {
                case FIRST -> FIRST;
                case VIEW -> VIEW;
                case NORMAL -> Event.DEFAULT_PHASE;
            }, listener);
        }

        @Override
        public void allowClick(Order order, Predicate<MouseButtonEvent> listener) {
            add(ScreenMouseEvents.allowMouseClick(screen), order, (s, event) -> listener.test(event));
        }

        @Override
        public void allowDrag(Order order, Predicate<MouseButtonEvent> listener) {
            add(ScreenMouseEvents.allowMouseDrag(screen), order, (s, event, dx, dy) -> listener.test(event));
        }

        @Override
        public void allowRelease(Order order, Predicate<MouseButtonEvent> listener) {
            add(ScreenMouseEvents.allowMouseRelease(screen), order, (s, event) -> listener.test(event));
        }

        @Override
        public void allowScroll(Order order, Scroll listener) {
            add(ScreenMouseEvents.allowMouseScroll(screen), order, (s, x, y, h, v) -> listener.allow(x, y, h, v));
        }

        @Override
        public void allowKey(Order order, Predicate<KeyEvent> listener) {
            add(ScreenKeyboardEvents.allowKeyPress(screen), order, (s, event) -> listener.test(event));
        }

        @Override
        public void beforeClick(Consumer<MouseButtonEvent> listener) {
            ScreenMouseEvents.beforeMouseClick(screen).register((s, event) -> listener.accept(event));
        }

        @Override
        public void afterClick(Runnable listener) {
            ScreenMouseEvents.afterMouseClick(screen).register((s, event, consumed) -> {
                listener.run();
                return consumed;
            });
        }

        @Override
        public void afterKey(Consumer<KeyEvent> listener) {
            ScreenKeyboardEvents.afterKeyPress(screen).register((s, event) -> listener.accept(event));
        }

        @Override
        public void beforeKeyRelease(Consumer<KeyEvent> listener) {
            ScreenKeyboardEvents.beforeKeyRelease(screen).register((s, event) -> listener.accept(event));
        }

        @Override
        public void afterTick(Runnable listener) {
            ScreenEvents.afterTick(screen).register(s -> listener.run());
        }

        @Override
        public void beforeExtract(Runnable listener) {
            EraHooks.beforeExtract(screen, listener);
        }

        @Override
        public void afterExtract(Consumer<GuiGraphicsExtractor> listener) {
            EraHooks.afterExtract(screen, listener);
        }

        @Override
        public void onRemove(Runnable listener) {
            ScreenEvents.remove(screen).register(s -> listener.run());
        }
    }
}
