package unified.client.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

/**
 * Import direction inside the one client compilation (R1; consolidation discovery §4.3): adapter → bootstrap →
 * Settings ← components. Packages, not projects, keep the components apart, so this source check enforces it, for the
 * shared sources and for each Minecraft target's adapters. It finds names written in the source: a type reached only
 * through inference has none (REV-010, technical-review-tr1.md).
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

    /** The production sources of one client package: shared ones and every Minecraft target's adapters. */
    private static List<Path> client(String pkg) {
        return Stream.concat(Stream.of("fabric/src/main", "common/src/main"), Stream.of("mc26_1", "mc26_2", "mc26_3", "mc26_4")
                        .flatMap(t -> Stream.of("java", "common-java", "fabric-java").map(k -> "../targets/" + t + "/client/" + k))
                        .filter(dir -> Files.isDirectory(CLIENT.resolve(dir))))
                .flatMap(dir -> sources(dir, pkg).stream()).toList();
    }

    /** Whether {@code text} names something under one of the packages, in an import or anywhere in the code. */
    private static boolean names(String text, String... packages) {
        for (String prefix : packages) {
            if (Pattern.compile("(?<![\\w.$])" + Pattern.quote(prefix) + "\\.").matcher(text).find()) {
                return true;
            }
        }
        return false;
    }

    private static List<String> offending(List<Path> files, String... forbidden) {
        return files.stream().filter(f -> {
            try {
                return names(Files.readString(f), forbidden);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }).map(f -> CLIENT.relativize(f).toString()).toList();
    }

    @Test
    void qualifiedNamesAreFoundWhereverTheyStand() {
        for (String code : List.of("import a.b.C;", "import static a.b.C.d;", "x(a.b.C.d());", "List<a.b.C> l;",
                "@a.b.C void x()", "if (!a.b.C.d())", "\ta.b.C.d();")) {
            assertTrue(names(code, "a.b"), code);
        }
        for (String code : List.of("import a.bc.D;", "import z.a.b.C;", "a.b = 1;")) {
            assertFalse(names(code, "a.b"), code);
        }
    }

    @Test
    void sourcesAreFound() {
        assertTrue(sources("common/src/main", "qol").size() > 100);
        assertTrue(sources("common/src/main", "optimizations").size() > 10);
        assertTrue(sources("common/src/main", "settings").size() > 10);
        assertTrue(sources("common/src/main", "client").size() >= 3);
        for (String target : List.of("mc26_3", "mc26_4")) {
            assertTrue(sources("../targets/" + target + "/client/java", "qol").size() > 5, target);
        }
        assertTrue(client("serversettings").size() >= 3);
    }

    @Test
    void componentsNeverImportEachOther() {
        assertEquals(List.of(), offending(client("qol"), "unified.optimizations", "unified.serversettings"));
        assertEquals(List.of(), offending(client("optimizations"), "unified.qol", "unified.serversettings"));
        // The Unified Server settings show the companion state that QoL's Core keeps; nothing else of a component.
        assertEquals(List.of(), offending(client("serversettings"), "unified.optimizations", "unified.qol.feature"));
    }

    @Test
    void settingsAndBootstrapNeverImportComponentsOrLoaders() {
        String[] forbidden = {"unified.qol", "unified.optimizations", "unified.serversettings",
                "unified.client.fabric", "net.fabricmc", "net.neoforged"};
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
    void componentsNeverImportTheAdapterOrALoader() {
        // R4: nor any loader's own API; what they need of it is LoaderHooks.
        String[] forbidden = {"unified.client.fabric", "unified.client.neoforge", "net.fabricmc", "net.neoforged",
                "net.minecraftforge"};
        for (String component : List.of("qol", "optimizations", "serversettings")) {
            assertEquals(List.of(), offending(client(component), forbidden));
        }
    }

    /**
     * FR1.1: Mod Menu is optional and compile-only, so only the {@code modmenu} entry point class may name its types;
     * any other class doing so could load them without Mod Menu installed.
     */
    @Test
    void onlyTheModMenuAdapterNamesModMenu() {
        List<Path> all = Stream.of("qol", "optimizations", "client", "settings", "serversettings")
                .flatMap(pkg -> Stream.concat(client(pkg).stream(),
                        sources("common/src/main", pkg).stream()))
                .distinct().toList();
        assertEquals(List.of("fabric/src/main/java/unified/client/fabric/UnifiedModMenu.java"),
                offending(all, "com.terraformersmc").stream().map(f -> f.replace('\\', '/')).toList());
    }

    /** RV3: the same for the recipe viewers; each viewer's types only in its own entry point class. */
    @Test
    void onlyTheViewerAdaptersNameViewers() {
        List<Path> all = Stream.of("qol", "optimizations", "client", "settings", "serversettings")
                .flatMap(pkg -> Stream.concat(client(pkg).stream(),
                        sources("common/src/main", pkg).stream()))
                .distinct().toList();
        assertEquals(List.of("fabric/src/main/java/unified/client/fabric/UnifiedJeiPlugin.java",
                        "../targets/mc26_2/client/fabric-java/unified/client/fabric/EraJei.java", // called by it alone
                        "../targets/mc26_3/client/fabric-java/unified/client/fabric/EraJei.java"),
                offending(all, "mezz.jei").stream().map(f -> f.replace('\\', '/')).toList());
        assertEquals(List.of("fabric/src/main/java/unified/client/fabric/UnifiedReiPlugin.java"),
                offending(all, "me.shedaniel").stream().map(f -> f.replace('\\', '/')).toList());
    }
}
