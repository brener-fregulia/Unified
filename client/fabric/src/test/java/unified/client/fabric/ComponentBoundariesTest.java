package unified.client.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Import direction inside the one client compilation (R1; consolidation discovery §4.3): adapter → bootstrap →
 * Settings ← components. Packages, not projects, keep the components apart, so this source check enforces it.
 */
class ComponentBoundariesTest {
    private static final Path CLIENT = Path.of(System.getProperty("unified.clientDir", "../.."));

    private static List<Path> sources(String dir, String pkg) {
        Path root = CLIENT.resolve(dir);
        try (Stream<Path> files = Files.walk(root)) {
            return files.filter(f -> f.toString().endsWith(".java") || f.toString().endsWith(".kt"))
                    .filter(f -> root.relativize(f).toString().replace('\\', '/').contains("unified/" + pkg + "/"))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static List<String> offending(List<Path> files, String... forbidden) {
        return files.stream().filter(f -> {
            try {
                String text = Files.readString(f);
                for (String prefix : forbidden) {
                    if (text.contains("import " + prefix) || text.contains(" " + prefix + ".")) {
                        return true;
                    }
                }
                return false;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).map(f -> CLIENT.relativize(f).toString()).toList();
    }

    @Test
    void sourcesAreFound() {
        assertTrue(sources("fabric/src/main", "qol").size() > 100);
        assertTrue(sources("fabric/src/main", "optimizations").size() > 10);
        assertTrue(sources("common/src/main", "settings").size() > 10);
        assertTrue(sources("common/src/main", "client").size() >= 3);
    }

    @Test
    void componentsNeverImportEachOther() {
        assertEquals(List.of(), offending(sources("fabric/src/main", "qol"), "unified.optimizations"));
        assertEquals(List.of(), offending(sources("fabric/src/main", "optimizations"), "unified.qol"));
    }

    @Test
    void settingsAndBootstrapNeverImportComponentsOrLoaders() {
        String[] forbidden = {"unified.qol", "unified.optimizations", "unified.client.fabric", "net.fabricmc",
                "net.neoforged"};
        assertEquals(List.of(), offending(sources("common/src/main", "settings"), forbidden));
        assertEquals(List.of(), offending(sources("common/src/main", "client"), forbidden));
    }

    /** MV1: Unified Core is plain Java shared by every target and loader (libs/core, Java 21 floor). */
    @Test
    void coreNeverImportsMinecraftLoadersOrTheClient() {
        List<Path> core = Stream.of("qol", "optimizations", "core")
                .flatMap(pkg -> sources("../libs/core/src/main", pkg).stream()).toList();
        assertTrue(core.size() > 30);
        assertEquals(List.of(), offending(core, "net.minecraft", "com.mojang", "net.fabricmc", "net.neoforged",
                "net.minecraftforge", "unified.client", "unified.settings"));
    }

    @Test
    void componentsNeverImportTheAdapter() {
        assertEquals(List.of(), offending(sources("fabric/src/main", "qol"), "unified.client.fabric"));
        assertEquals(List.of(), offending(sources("fabric/src/main", "optimizations"), "unified.client.fabric"));
    }

    /**
     * FR1.1: Mod Menu is optional and compile-only, so only the {@code modmenu} entry point class may name its types;
     * any other class doing so could load them without Mod Menu installed.
     */
    @Test
    void onlyTheModMenuAdapterNamesModMenu() {
        List<Path> all = Stream.of("qol", "optimizations", "client", "settings")
                .flatMap(pkg -> Stream.concat(sources("fabric/src/main", pkg).stream(),
                        sources("common/src/main", pkg).stream()))
                .distinct().toList();
        assertEquals(List.of("fabric/src/main/java/unified/client/fabric/UnifiedModMenu.java"),
                offending(all, "com.terraformersmc").stream().map(f -> f.replace('\\', '/')).toList());
    }

    /** RV3: the same for the recipe viewers; each viewer's types only in its own entry point class. */
    @Test
    void onlyTheViewerAdaptersNameViewers() {
        List<Path> all = Stream.of("qol", "optimizations", "client", "settings")
                .flatMap(pkg -> Stream.concat(sources("fabric/src/main", pkg).stream(),
                        sources("common/src/main", pkg).stream()))
                .distinct().toList();
        assertEquals(List.of("fabric/src/main/java/unified/client/fabric/UnifiedJeiPlugin.java"),
                offending(all, "mezz.jei").stream().map(f -> f.replace('\\', '/')).toList());
        assertEquals(List.of("fabric/src/main/java/unified/client/fabric/UnifiedReiPlugin.java"),
                offending(all, "me.shedaniel").stream().map(f -> f.replace('\\', '/')).toList());
    }
}
