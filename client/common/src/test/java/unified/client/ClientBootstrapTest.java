package unified.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import unified.release.Platform;
import unified.settings.SettingsSystem;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.registry.ModuleEntry;
import unified.settings.registry.ProviderRegistry;

/** The client start sequence (R1): order, single registration, Settings first, reverse stop. */
class ClientBootstrapTest {
    private static final Path CONFIG = Path.of("build", "bootstrap-test-config").toAbsolutePath();
    private final List<String> events = new ArrayList<>();

    @BeforeEach
    @AfterEach
    void reset() {
        ProviderRegistry.reset();
    }

    /** No component of these tests uses the loader. */
    private static final LoaderHooks HOOKS = (LoaderHooks) java.lang.reflect.Proxy.newProxyInstance(
            LoaderHooks.class.getClassLoader(), new Class<?>[] {LoaderHooks.class}, (proxy, method, args) -> {
                throw new UnsupportedOperationException(method.getName());
            });

    private final ClientPlatform platform = new ClientPlatform() {
        @Override
        public LoaderHooks hooks() {
            events.add("hooks");
            return HOOKS;
        }

        @Override
        public Path configDir() {
            events.add("configDir");
            return CONFIG;
        }

        @Override
        public boolean isModLoaded(String modId) {
            return false;
        }

        @Override
        public boolean isDevelopmentEnvironment() {
            return false;
        }

        @Override
        public Platform releasePlatform() {
            return Platform.FABRIC;
        }

        @Override
        public String clientVersion() {
            return "26.3.0";
        }

        @Override
        public String minecraftVersion() {
            return "26.3";
        }
    };

    private ClientBootstrap start(ClientPlatform p, List<ClientComponent> components) {
        return ClientBootstrap.run(p, components, () -> events.add("settingsEntry"));
    }

    private ClientComponent component(String id, int order) {
        return new ClientComponent() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public void start(ClientPlatform p) {
                // Settings is usable before any component starts (the experimental gate is read at start).
                assertEquals(CONFIG, SettingsSystem.configDir());
                events.add("start " + id);
            }

            @Override
            public UnifiedSettingsProvider createSettingsProvider() {
                events.add("provider " + id);
                return provider(id, order);
            }

            @Override
            public void stop() {
                events.add("stop " + id);
            }
        };
    }

    private static UnifiedSettingsProvider provider(String id, int order) {
        return new UnifiedSettingsProvider() {
            @Override
            public String getModuleId() {
                return id;
            }

            @Override
            public String getNameKey() {
                return id + ".name";
            }

            @Override
            public int getOrder() {
                return order;
            }

            @Override
            public Screen openSettings(Screen parent) {
                return null;
            }
        };
    }

    @Test
    void settingsThenComponentsInOrderAndProvidersOnlyWhenTheWorkspaceOpens() {
        start(platform, List.of(component("unified_optimizations", 20), component("qol_unified", 10)));
        assertEquals(List.of("hooks", "configDir", "settingsEntry", "start unified_optimizations", "start qol_unified"), events);

        List<String> modules = ProviderRegistry.modules().stream().map(ModuleEntry::modId).toList();
        assertEquals(List.of("qol_unified", "unified_optimizations"), modules, "Settings order, not start order");
        assertTrue(events.containsAll(List.of("provider qol_unified", "provider unified_optimizations")));
    }

    @Test
    void stopRunsInReverseOrderOnce() {
        ClientBootstrap bootstrap = start(platform,
                List.of(component("unified_optimizations", 20), component("qol_unified", 10)));
        events.clear();
        bootstrap.stop();
        bootstrap.stop();
        assertEquals(List.of("stop qol_unified", "stop unified_optimizations"), events);
    }

    @Test
    void aComponentListedTwiceIsRefusedBeforeAnythingStarts() {
        assertThrows(IllegalArgumentException.class, () -> start(platform,
                List.of(component("qol_unified", 10), component("qol_unified", 10))));
        assertEquals(List.of(), events);
    }

    @Test
    void aFailingStartIsNotHidden() {
        ClientComponent failing = new ClientComponent() {
            @Override
            public String id() {
                return "broken";
            }

            @Override
            public void start(ClientPlatform p) {
                throw new IllegalStateException("boom");
            }

            @Override
            public UnifiedSettingsProvider createSettingsProvider() {
                return provider("broken", 0);
            }
        };
        assertThrows(IllegalStateException.class, () -> start(platform, List.of(failing)));
    }

    @Test
    void lateRegistrationIsIgnoredOnceTheWorkspaceResolved() {
        ProviderRegistry.register("qol_unified", () -> provider("qol_unified", 10));
        assertEquals(1, ProviderRegistry.modules().size());
        ProviderRegistry.register("unified_optimizations", () -> provider("unified_optimizations", 20));
        assertEquals(1, ProviderRegistry.modules().size());
    }

    @Test
    void settingsDirectoryCannotBeReplaced() {
        SettingsSystem.install(CONFIG);
        assertThrows(IllegalStateException.class, () -> SettingsSystem.install(CONFIG.resolveSibling("other")));
        assertEquals(CONFIG, SettingsSystem.configDir());
    }
}
