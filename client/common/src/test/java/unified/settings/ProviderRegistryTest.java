package unified.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.Test;
import unified.settings.api.ModuleOrder;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.registry.ModuleEntry;
import unified.settings.registry.ProviderRegistry;
import unified.settings.registry.ProviderRegistry.Candidate;

class ProviderRegistryTest {
    private static UnifiedSettingsProvider provider(String id, int order) {
        return new UnifiedSettingsProvider() {
            @Override
            public String getModuleId() {
                return id;
            }

            @Override
            public String getNameKey() {
                return "name." + id;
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

    private static List<String> ids(List<ModuleEntry> modules) {
        return modules.stream().map(ModuleEntry::modId).toList();
    }

    @Test
    void ordersByApprovedModuleOrderNotLoadOrder() {
        List<ModuleEntry> modules = ProviderRegistry.resolve(List.of(
                new Candidate("unified_graphics", () -> provider("unified_graphics", ModuleOrder.GRAPHICS)),
                new Candidate("unified_optimizations",
                        () -> provider("unified_optimizations", ModuleOrder.OPTIMIZATIONS)),
                new Candidate("qol_unified", () -> provider("qol_unified", ModuleOrder.QOL))));
        assertEquals(List.of("qol_unified", "unified_optimizations", "unified_graphics"), ids(modules));
    }

    @Test
    void equalOrdersFallBackToModId() {
        List<ModuleEntry> modules = ProviderRegistry.resolve(List.of(
                new Candidate("b_mod", () -> provider("b_mod", 50)),
                new Candidate("a_mod", () -> provider("a_mod", 50))));
        assertEquals(List.of("a_mod", "b_mod"), ids(modules));
    }

    @Test
    void aFailingProviderIsIsolatedAndListedLast() {
        UnifiedSettingsProvider identity = provider("broken_identity", 1);
        List<ModuleEntry> modules = ProviderRegistry.resolve(List.of(
                new Candidate("broken_create", () -> {
                    throw new IllegalStateException("boom");
                }),
                new Candidate("broken_identity", () -> new UnifiedSettingsProvider() {
                    @Override
                    public String getModuleId() {
                        return identity.getModuleId();
                    }

                    @Override
                    public String getNameKey() {
                        return identity.getNameKey();
                    }

                    @Override
                    public int getOrder() {
                        throw new IllegalStateException("bad order");
                    }

                    @Override
                    public Screen openSettings(Screen parent) {
                        return identity.openSettings(parent);
                    }
                }),
                new Candidate("qol_unified", () -> provider("qol_unified", ModuleOrder.QOL))));
        assertEquals("qol_unified", modules.getFirst().modId());
        assertTrue(modules.getFirst().available());
        List<ModuleEntry> failed = modules.subList(1, modules.size());
        assertEquals(Set.of("broken_create", "broken_identity"),
                failed.stream().map(ModuleEntry::modId).collect(Collectors.toSet()));
        assertTrue(failed.stream().noneMatch(ModuleEntry::available));
        assertTrue(failed.stream().allMatch(e -> e.failure() != null));
    }

    @Test
    void aModuleIsListedOnce() {
        List<ModuleEntry> modules = ProviderRegistry.resolve(List.of(
                new Candidate("qol_unified", () -> provider("qol_unified", ModuleOrder.QOL)),
                new Candidate("qol_unified", () -> provider("qol_unified", ModuleOrder.QOL))));
        assertEquals(1, modules.size());
    }

    @Test
    void defaultsNeedNoOverride() {
        UnifiedSettingsProvider p = provider("x", 1);
        assertTrue(p.categories().isEmpty());
        assertTrue(p.capabilities().isEmpty());
        assertNull(p.openSettings(null));
        assertNull(p.workspace());
        assertFalse(ProviderRegistry.resolve(List.of()).iterator().hasNext());
    }

    // ---- R2.3: Java-specific contracts ----

    /** The resolved list is shared by every workspace session; nobody can change it. */
    @Test
    void theResolvedOrderIsUnmodifiable() {
        List<ModuleEntry> modules = ProviderRegistry.resolve(List.of(
                new Candidate("qol_unified", () -> provider("qol_unified", ModuleOrder.QOL))));
        assertThrows(UnsupportedOperationException.class, () -> modules.add(modules.getFirst()));
    }

    /** A provider reporting no id is kept (only logged), as the Kotlin registry's null-safe comparison did. */
    @Test
    void aProviderWithoutModuleIdIsOnlyLogged() {
        List<ModuleEntry> modules = ProviderRegistry.resolve(List.of(
                new Candidate("java_mod", () -> provider(null, ModuleOrder.QOL))));
        assertTrue(modules.getFirst().available(), "a mismatched id does not fail the provider");
    }
}
