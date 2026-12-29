import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.AbstractMap.SimpleEntry;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.CRC32;

/**
 * Negative tests of {@link ArchiveVerifier} on disposable copies of real artifacts (R1a). Usage:
 * {@code java gradle/verification/ArchiveVerifierTest.java SUITE WORK_DIR CONTRACT...} where SUITE is {@code dist},
 * {@code fabric}, {@code legacy}, {@code universal-client} or {@code universal-server} and CONTRACT is the verifier's own argument list (with
 * {@code --dir}). The unmodified directory must pass; each scenario copies it into WORK_DIR, breaks one rule and must
 * be rejected with the expected message. The original directory is hashed before and after and must be unchanged;
 * WORK_DIR is deleted at the end.
 */
public final class ArchiveVerifierTest {
    record Scenario(String name, String jar, Consumer<Entries> change, Consumer<Path> dirChange, String expected) {
        static Scenario jar(String name, String jar, Consumer<Entries> change, String expected) {
            return new Scenario(name, jar, change, null, expected);
        }

        static Scenario dir(String name, Consumer<Path> change, String expected) {
            return new Scenario(name, null, null, change, expected);
        }
    }

    public static void main(String[] args) throws Exception {
        String suite = args[0];
        if (suite.equals("legacy")) {
            CLIENT = "unified-client-*-fabric.jar"; // one JAR per loader
        }
        Path work = Path.of(args[1]);
        String[] contract = Arrays.copyOfRange(args, 2, args.length);
        for (int i = 0; i + 1 < contract.length; i++) {
            if (contract[i].equals("--jar") && contract[i + 1].startsWith("server/unified-server-")
                    && !contract[i + 1].contains("*")) {
                UNIVERSAL = contract[i + 1];
            }
        }
        int dirIndex = Arrays.asList(contract).indexOf("--dir") + 1;
        Path source = Path.of(contract[dirIndex]);
        Map<String, String> before = hashes(source);

        List<String> failures = new ArrayList<>();
        List<String> baseline = ArchiveVerifier.verify(contract);
        if (!baseline.isEmpty()) {
            failures.add("baseline must pass: " + baseline);
        }
        List<Scenario> scenarios = switch (suite) {
            case "dist" -> concat(concat(dist(PAPER).stream().filter(x -> !x.name().startsWith("18 ")).toList(),
                    universalClientProduct()), universalServerProduct());
            case "fabric-client" -> dist(CLIENT).stream()
                    .filter(s -> CLIENT.equals(s.jar()) || s.jar() == null).toList();
            // MV2.2: a port's distribution holds the universal client and Unified Server Fabric (no Paper companion).
            case "fabric" -> concat(concat(dist(SERVER).stream().filter(s -> !PAPER.equals(s.jar()))
                    .filter(s -> !s.name().startsWith("18 ")).toList(), universalClientProduct()), universalServerProduct());
            // MV-Legacy: one JAR per loader and product, no universal ones.
            // 1.21.9 has no Paper JAR either.
            case "legacy" -> dist(SERVER).stream()
                    .filter(s -> s.jar() == null || List.of(CLIENT, SERVER).contains(s.jar())
                            || PAPER.equals(s.jar()) && Arrays.asList(contract).contains(PAPER))
                    .filter(s -> !s.name().startsWith("18 ")).toList();
            case "universal-client" -> universalClient();
            case "universal-server" -> universalServer();
            default -> throw new IllegalArgumentException("unknown suite " + suite);
        };
        // 1.21.10 is built without the JEI adapter: there the contract forbids the class instead of requiring it.
        String jei = "unified/qol/viewer/UnifiedJeiPlugin.class";
        int rule = Arrays.asList(contract).indexOf(jei);
        if (rule > 0 && contract[rule - 1].equals("--forbid-prefix")) {
            scenarios = scenarios.stream().map(s -> !s.name().startsWith("20g ") ? s : Scenario.jar(
                    "20g JEI adapter where JEI has no search API", CLIENT, e -> e.add(jei, "x"),
                    "contains forbidden " + jei)).toList();
        }
        // R4: dist/forge/, unless the build left Forge out (-Punified.forge=false).
        if (suite.matches("dist|fabric|legacy")) {
            scenarios = concat(scenarios, java());
            if (Arrays.asList(contract).contains(FORGE_CLIENT)) scenarios = concat(scenarios, forge());
            if (Arrays.asList(contract).contains(NEOFORGE_CLIENT)) scenarios = concat(scenarios, neoForge());
            if (Arrays.asList(contract).contains(MIXIN_EXTRAS)) scenarios = concat(scenarios, forgeMixinExtras());
        }
        deleteTree(work);
        int n = 0;
        for (Scenario s : scenarios) {
            Path copy = work.resolve(String.format("%02d", ++n));
            copyTree(source, copy);
            if (s.jar() != null) {
                Path jar = single(copy, s.jar());
                Entries entries = Entries.read(jar);
                s.change().accept(entries);
                entries.write(jar);
            } else {
                s.dirChange().accept(copy);
            }
            String[] mutated = contract.clone();
            mutated[dirIndex] = copy.toString();
            List<String> problems = ArchiveVerifier.verify(mutated);
            Pattern expected = Pattern.compile(s.expected());
            String hit = problems.stream().filter(p -> expected.matcher(p).find()).findFirst().orElse(null);
            if (hit == null) {
                failures.add(s.name() + ": not rejected as expected (" + s.expected() + "); problems: " + problems);
                System.out.println("FAIL " + s.name());
            } else {
                System.out.println("ok   " + s.name() + " -> " + hit);
            }
        }
        deleteTree(work);
        if (Files.exists(work)) failures.add("work directory " + work + " was not removed");
        if (!before.equals(hashes(source))) failures.add("the original directory " + source + " changed");
        System.out.println(scenarios.size() + " scenarios; originals unchanged: " + before.equals(hashes(source))
                + "; work directory removed: " + !Files.exists(work));
        if (!failures.isEmpty()) {
            failures.forEach(f -> System.err.println("error: " + f));
            System.exit(1);
        }
    }

    // ---- scenarios ----

    static String CLIENT = "unified-client-*.jar";
    /** Before 26.1 only: later the universal client JAR is NeoForge's too. */
    static final String NEOFORGE_CLIENT = "unified-client-*-neoforge.jar";
    static final String SERVER = "server/unified-server-*-fabric.jar";
    static final String PAPER = "server/unified-server-*-paper.jar";
    static final String FORGE_CLIENT = "forge/unified-client-*-forge.jar";
    /** Nested in the Forge client JAR below Forge 60 only. */
    static final String MIXIN_EXTRAS = "mixinextras-forge-0.5.5.jar";
    static final String FORGE_SERVER = "forge/unified-server-*-forge.jar";
    static final String NOT_PRODUCED = "is not produced by the production source sets";

    /**
     * dist/ since R1: one Unified Client JAR and the two server companions. Scenarios 1-16 are the R1a ones, moved
     * from the former QoL and Optimizations JARs to the client JAR (same rule each); 17-23 cover what consolidation
     * added: no legacy nested Settings mod or descriptor, no NeoForge part, the client identity and entry point, the
     * nested Protocol's own contents, and a stale per-mod JAR left in dist/.
     */
    static List<Scenario> dist(String missing) {
        return List.of(
                Scenario.jar("1 development fixture class in the client", CLIENT,
                        e -> e.add("unified/qol/dev/DevFixtures.class", "dev"),
                        "development or test content unified/qol/dev/DevFixtures.class|DevFixtures.class " + NOT_PRODUCED),
                Scenario.jar("2a benchmark class in the Fabric server", SERVER,
                        e -> e.add("unified/server/benchmark/ServerBenchmark.class", "bench"),
                        "ServerBenchmark.class (" + NOT_PRODUCED + "|\\(from )"),
                Scenario.jar("2b test class in the client", CLIENT,
                        e -> e.add("unified/optimizations/core/ResultTest.class", "test"),
                        "ResultTest.class (" + NOT_PRODUCED + "|\\(from )"),
                Scenario.jar("3 synthetic development provider registered as an entrypoint", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"entrypoints\"\\s*:\\s*\\{",
                                "\"entrypoints\":{\"qol_unified:dev_features\":[\"unified.qol.dev.DevFixtures\"],"),
                        "Fabric entrypoint qol_unified:dev_features class unified.qol.dev.DevFixtures is missing"),
                Scenario.jar("4 unexpected (development) Mixin configuration", CLIENT,
                        e -> e.add("qol_unified_dev.mixins.json", "{\"package\":\"unified.qol.dev\",\"client\":[]}"),
                        "qol_unified_dev.mixins.json is not declared by any descriptor"),
                Scenario.jar("5 missing referenced Mixin configuration", CLIENT,
                        e -> e.remove("unified_optimizations.mixins.json"),
                        "missing Mixin configuration unified_optimizations.mixins.json"),
                Scenario.jar("6 missing declared Mixin class", CLIENT, ArchiveVerifierTest::removeFirstDeclaredMixin,
                        "qol_unified.mixins.json declares missing Mixin class"),
                Scenario.jar("7 unexpected nested JAR (Kotlin runtime)", CLIENT,
                        e -> e.add("META-INF/jars/kotlin-stdlib-2.4.21.jar", emptyJar()),
                        "unexpected nested JAR META-INF/jars/kotlin-stdlib-2.4.21.jar"),
                Scenario.jar("7b bundled Kotlin runtime class", CLIENT, e -> e.add("kotlin/Unit.class", "k"),
                        "bundles platform or runtime class kotlin/Unit.class"),
                Scenario.jar("8 duplicate archive entry", CLIENT, e -> e.duplicate("fabric.mod.json"),
                        "duplicate entry fabric.mod.json"),
                Scenario.dir("9a unexpected distribution file", d -> write(d.resolve("notes.txt"), "x"),
                        "unexpected distribution file notes.txt"),
                Scenario.dir("9b second copy of a distributed JAR", d -> copyFile(single(d, CLIENT),
                        single(d, CLIENT).resolveSibling("unified-client-0.0.0-old-fabric.jar")), "expected exactly one JAR, found 2"),
                Scenario.dir("9c missing distributed JAR", d -> delete(single(d, missing)),
                        "exactly one " + missing.replace("*", "\\*")),
                Scenario.jar("13 shared library nested twice", CLIENT,
                        e -> e.add("META-INF/jars/unified-protocol-9.9.9.jar", e.get(e.first("META-INF/jars/unified-protocol-"))),
                        "shared library unified-protocol nested twice"),
                Scenario.jar("13b shared library flattened and nested", CLIENT,
                        e -> e.add("unified/protocol/Target.class", "x"), "unified/protocol/Target.class is both flattened and nested"),
                Scenario.jar("14a client class in the Fabric server", SERVER,
                        e -> e.add("unified/qol/QolUnifiedClient.class", "client"), "contains forbidden unified/qol/QolUnifiedClient.class"),
                Scenario.jar("14b platform API class in the Paper plugin", PAPER,
                        e -> e.add("org/bukkit/Bukkit.class", "api"), "bundles platform or runtime class org/bukkit/Bukkit.class"),
                // SA4: CraftBukkit and Minecraft are never bundled; only the core's engine package; isolation kept.
                Scenario.jar("14d CraftBukkit class in the Paper plugin", PAPER,
                        e -> e.add("org/bukkit/craftbukkit/entity/CraftPlayer.class", "impl"),
                        "bundles platform or runtime class org/bukkit/craftbukkit/entity/CraftPlayer.class"),
                Scenario.jar("14e Minecraft class in the Paper plugin", PAPER,
                        e -> e.add("net/minecraft/world/inventory/ChestMenu.class", "impl"),
                        "bundles platform or runtime class net/minecraft/world/inventory/ChestMenu.class"),
                Scenario.jar("14f companion core beyond the Shulker engine in the Paper plugin", PAPER,
                        e -> e.add("unified/server/common/CompanionServer.class", "core"),
                        "unified/server/common/CompanionServer.class is outside unified/server/common/shulker/"),
                Scenario.jar("14g API-only Paper class references CraftBukkit", PAPER,
                        e -> e.add("unified/server/paper/Leak.class", "Lorg/bukkit/craftbukkit/entity/CraftPlayer;"),
                        "unified/server/paper/Leak.class references org/bukkit/craftbukkit/\\* \\(isolated"),
                Scenario.jar("14h Shulker engine references Paper", PAPER,
                        e -> e.add("unified/server/common/shulker/Leak.class", "Lorg/bukkit/Bukkit;"),
                        "unified/server/common/shulker/Leak.class references org/bukkit/\\* \\(isolated"),
                Scenario.jar("14i nested class left over from an older build", CLIENT,
                        e -> e.add("unified/client/ClientBootstrap$Gone.class", "old"),
                        "unified/client/ClientBootstrap\\$Gone.class is not a nested class of its outer class"),
                Scenario.jar("14c server class in the client", CLIENT,
                        e -> e.add("unified/server/CompanionServer.class", "s"), "contains forbidden unified/server/CompanionServer.class"),
                Scenario.jar("15 nested-library reference to a missing entry", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "META-INF/jars/unified-protocol-", "META-INF/jars/unified-protocolz-"),
                        "fabric.mod.json references missing nested JAR META-INF/jars/unified-protocolz-"),
                Scenario.jar("16 wrong Paper main class", PAPER,
                        e -> e.replaceAll("paper-plugin.yml", "main: unified.server.paper.UnifiedServerPaper",
                                "main: unified.server.paper.Missing"), "main class unified.server.paper.Missing is missing"),
                Scenario.jar("17 obsolete nested Settings mod in the client", CLIENT,
                        e -> e.add("META-INF/jars/unified-settings-1.3.0.jar", emptyJar()),
                        "unexpected nested JAR META-INF/jars/unified-settings-1.3.0.jar"),
                Scenario.jar("17b obsolete reflective Settings platform class", CLIENT,
                        e -> e.add("unified/settings/platform/LoaderSettingsPlatform.class", "x"),
                        "contains forbidden unified/settings/platform/LoaderSettingsPlatform.class"),
                Scenario.jar("17c Kotlin-compiled class in the client (R2.3)", CLIENT,
                        e -> e.add("unified/settings/ui/KotlinLeak.class", "Lkotlin/Metadata;"),
                        "KotlinLeak.class references kotlin/"),
                Scenario.jar("17g release signing code in the client (UPD2)", CLIENT,
                        e -> e.add("unified/release/PrivateKeys.class", "x"),
                        "contains forbidden unified/release/PrivateKeys.class"),
                Scenario.jar("17h the version rules flattened beside the nested ones (UPD2)", CLIENT,
                        e -> e.add("unified/core/version/UnifiedVersion.class", "x"),
                        "contains forbidden unified/core/version/UnifiedVersion.class"),
                Scenario.jar("17d Kotlin module file in the client (R2.3)", CLIENT,
                        e -> e.add("META-INF/unified_client.kotlin_module", "x"),
                        "contains forbidden META-INF/unified_client.kotlin_module"),
                Scenario.jar("17e Fabric Language Kotlin required again (R2.4)", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"depends\"\\s*:\\s*\\{",
                                "\"depends\": {\"fabric-language-kotlin\": \">=1.14.2\", "),
                        "fabric.mod.json depends forbidden mod fabric-language-kotlin"),
                Scenario.jar("17f Fabric Language Kotlin declared incompatible (R2.4)", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"breaks\"\\s*:\\s*\\{",
                                "\"breaks\": {\"fabric-language-kotlin\": \"*\", "),
                        "fabric.mod.json breaks forbidden mod fabric-language-kotlin"),
                Scenario.jar("18 NeoForge descriptor in the Fabric-only client", CLIENT,
                        e -> e.add("META-INF/neoforge.mods.toml", "modLoader = \"javafml\"\n"),
                        "contains forbidden META-INF/neoforge.mods.toml"),
                Scenario.jar("19 wrong client mod id", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"id\"\\s*:\\s*\"unified_client\"", "\"id\": \"qol_unified\""),
                        "mod id qol_unified, expected unified_client"),
                Scenario.jar("20 missing client entry point", CLIENT,
                        e -> e.remove("unified/client/fabric/UnifiedClientFabric.class"),
                        "Fabric entrypoint client class unified.client.fabric.UnifiedClientFabric is missing"),
                Scenario.jar("20b Mod Menu bundled in the client (FR1.1)", CLIENT,
                        e -> e.add("com/terraformersmc/modmenu/api/ModMenuApi.class", "x"),
                        "contains forbidden com/terraformersmc/modmenu/api/ModMenuApi.class"),
                Scenario.jar("20c Mod Menu declared as a dependency (FR1.1)", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"depends\"\\s*:\\s*\\{",
                                "\"depends\": {\"modmenu\": \">=21.0.3\", "),
                        "fabric.mod.json depends forbidden mod modmenu"),
                Scenario.jar("20d missing Mod Menu entry point class (FR1.1)", CLIENT,
                        e -> e.remove("unified/client/fabric/UnifiedModMenu.class"),
                        "missing required unified/client/fabric/UnifiedModMenu.class"),
                Scenario.jar("20e REI bundled in the client (RV3)", CLIENT,
                        e -> e.add("me/shedaniel/rei/api/client/plugins/REIClientPlugin.class", "x"),
                        "contains forbidden me/shedaniel/rei/api/client/plugins/REIClientPlugin.class"),
                Scenario.jar("20f JEI declared as a dependency (RV3)", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"depends\"\\s*:\\s*\\{",
                                "\"depends\": {\"jei\": \"*\", "),
                        "fabric.mod.json depends forbidden mod jei"),
                Scenario.jar("20g missing JEI adapter (RV3)", CLIENT,
                        e -> e.remove("unified/qol/viewer/UnifiedJeiPlugin.class"),
                        "missing required unified/qol/viewer/UnifiedJeiPlugin.class"),
                Scenario.jar("21 foreign class inside the nested Protocol", CLIENT,
                        e -> e.edit(e.first("META-INF/jars/unified-protocol-"),
                                inner -> inner.add("unified/protocol/Injected.class", "x")),
                        "contains unified/protocol/Injected.class, not produced by its production source sets"),
                Scenario.jar("24L3 notice missing from the nested Protocol", SERVER,
                        e -> e.edit(e.first("META-INF/jars/unified-protocol-"), inner -> inner.remove("META-INF/NOTICE")),
                        "lacks the expected META-INF/NOTICE"),
                Scenario.jar("21b platform class inside the nested Protocol", SERVER,
                        e -> e.edit(e.first("META-INF/jars/unified-protocol-"),
                                inner -> inner.add("net/minecraft/server/MinecraftServer.class", "x")),
                        "bundles platform or runtime class net/minecraft/server/MinecraftServer.class"),
                Scenario.dir("22 stale per-mod JAR left in dist/", d -> copyFile(single(d, CLIENT),
                        d.resolve("unified-qol-26.3.0-alpha.1-SNAPSHOT.jar")),
                        "unexpected distribution file unified-qol-26.3.0-alpha.1-SNAPSHOT.jar"),
                Scenario.jar("23 Optimizations Mixin configuration dropped from the descriptor", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", ",\\s*\"unified_optimizations.mixins.json\"", ""),
                        "unified_optimizations.mixins.json is not declared by (any descriptor|fabric)"),
                Scenario.jar("24L1 license text missing from the client", CLIENT, e -> e.remove("META-INF/LICENSE"),
                        "missing required META-INF/LICENSE"),
                Scenario.jar("24L2 altered notice in the Fabric server", SERVER,
                        e -> e.append("META-INF/NOTICE", "changed"), "META-INF/NOTICE differs from NOTICE"),
                // SA3.3: Inventory Sort stays suspended and out of every distributed client.
                Scenario.jar("24a suspended Inventory Sort class in the client", CLIENT,
                        e -> e.add("unified/qol/feature/inventorysort/InventorySort.class", "x"),
                        "(contains forbidden|development or test content) unified/qol/feature/inventorysort/InventorySort.class"),
                Scenario.jar("24b production class registering Inventory Sort", CLIENT,
                        e -> e.append("unified/qol/Features.class", "unified/qol/feature/inventorysort/InventorySort"),
                        "references unified/qol/feature/inventorysort/"),
                Scenario.jar("24c Inventory Sort translations in the client", CLIENT,
                        e -> e.replaceAll("assets/qol_unified/lang/en_us.json", "^\\{",
                                "{\"qol_unified.feature.inventory_sort.name\": \"Inventory Sort\","),
                        "contains forbidden text qol_unified.feature.inventory_sort."),
                Scenario.jar("24d Inventory Sort Mixin declared in the client", CLIENT,
                        e -> e.replaceAll("qol_unified.mixins.json", "\"client\"\\s*:\\s*\\[",
                                "\"client\": [\"inventorysort.SortScreenMixin\","),
                        "contains forbidden text inventorysort"),
                // R3: a production client is only ever the production profile.
                Scenario.jar("25a preview class in the production client", CLIENT,
                        e -> e.add("unified/qol/preview/PreviewFeatures.class", "x"),
                        "(contains forbidden|development or test content) unified/qol/preview/PreviewFeatures.class"),
                Scenario.jar("25b preview profile marker in the production client", CLIENT,
                        e -> e.replaceAll("assets/unified_client/build-profile.txt", "production", "preview"),
                        "assets/unified_client/build-profile.txt differs from build-profile.txt"),
                Scenario.jar("25c profile marker missing", CLIENT,
                        e -> e.remove("assets/unified_client/build-profile.txt"),
                        "missing required assets/unified_client/build-profile.txt"),
                Scenario.jar("25d preview entrypoint in the production client", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"entrypoints\"\\s*:\\s*\\{", "\"entrypoints\": "
                                + "{\"qol_unified:preview_features\": [\"unified.qol.preview.PreviewFeatures\"],"),
                        "contains forbidden text qol_unified:preview_features"),
                Scenario.jar("21c nested library packaged but not declared", CLIENT,
                        e -> e.replaceAll("fabric.mod.json",
                                "\\{\"file\":\"META-INF/jars/unified-protocol-[^\"]*\"\\},", ""),
                        "fabric.mod.json does not declare nested JAR META-INF/jars/unified-protocol-"),
                Scenario.jar("25e production class naming a preview class", CLIENT,
                        e -> e.append("unified/qol/Features.class", "unified/qol/preview/PreviewFeatures"),
                        "references unified/qol/preview/"),
                Scenario.jar("25f preview version in the production client", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "(\"version\"\\s*:\\s*\"[^\"]+)\"", "$1+preview\""),
                        "contains forbidden text \\+preview"));
    }

    static List<Scenario> concat(List<Scenario> a, List<Scenario> b) {
        return Stream.concat(a.stream(), b.stream()).toList();
    }

    /** The universal server JAR's exact name, taken from the contract (the one server --jar without a glob). */
    static String UNIVERSAL = "server/unified-server-?.jar";
    static final String LIBRARIES = "META-INF/unified/server-libraries.txt";

    static String manifestLine(Entries e, String library) {
        return new String(e.get(LIBRARIES), StandardCharsets.UTF_8).lines().filter(l -> l.contains(library))
                .findFirst().orElseThrow();
    }

    /** R4: the universal Unified Client JAR (Fabric and NeoForge). */
    private static List<Scenario> universalClientProduct() {
        String adapter = "unified/client/neoforge/UnifiedClientNeoForge.class";
        return List.of(
                Scenario.jar("UC1 NeoForge descriptor missing", CLIENT, e -> e.remove("META-INF/neoforge.mods.toml"),
                        "missing required META-INF/neoforge.mods.toml"),
                Scenario.jar("UC2 NeoForge adapter missing", CLIENT, e -> e.remove(adapter),
                        "missing NeoForge mod class unified.client.neoforge.UnifiedClientNeoForge"),
                Scenario.jar("UC3 shared Mixins not declared for NeoForge", CLIENT,
                        e -> e.replaceAll("META-INF/neoforge.mods.toml", "config\\s*=\\s*\"qol_unified.mixins.json\"",
                                "config = \"absent.mixins.json\""),
                        "qol_unified.mixins.json is not declared by neoforge"),
                Scenario.jar("UC4 NeoForge Mixins declared for Fabric", CLIENT,
                        e -> e.replaceAll("fabric.mod.json", "\"qol_unified.mixins.json\"",
                                "\"qol_unified.mixins.json\", \"unified_client.neoforge.mixins.json\""),
                        "unified_client.neoforge.mixins.json is neoforge-only but declared by fabric"),
                Scenario.jar("UC5 a feature that calls Fabric API", CLIENT,
                        e -> e.append("unified/qol/Features.class", "net/fabricmc/fabric/api/Any"),
                        "unified/qol/Features.class references net/fabricmc/"),
                Scenario.jar("UC6 the NeoForge adapter calls Fabric API", CLIENT,
                        e -> e.append(adapter, "net/fabricmc/fabric/api/Any"), "references net/fabricmc/"),
                Scenario.jar("UC7 jar-in-jar list names a missing library", CLIENT,
                        e -> e.replaceAll("META-INF/jarjar/metadata.json", "META-INF/jars/unified-protocol-",
                                "META-INF/jars/absent-"), "absent-"));
    }

    /** MV-Legacy: classes the target's Java cannot load, in a JAR and in one it nests. */
    private static List<Scenario> java() {
        String protocol = "unified/protocol/ProtocolLimits.class";
        return List.of(
                Scenario.jar("J1 class for a newer Java", CLIENT, e -> newer(e, "unified/client/ClientBootstrap.class"),
                        "1 classes need a Java newer than \\d+, e.g. unified/client/ClientBootstrap.class"),
                Scenario.jar("J2 nested library for a newer Java", CLIENT,
                        e -> e.edit(e.first("META-INF/jars/unified-protocol-"), inner -> newer(inner, protocol)),
                        "unified-protocol-.*1 classes need a Java newer than"));
    }

    private static void newer(Entries e, String name) {
        e.get(name)[7] = 99;
    }

    /** NeoForge's own JAR of a target Fabric runs under other names. */
    private static List<Scenario> neoForge() {
        return List.of(Scenario.jar("N1 nested library in Fabric's intermediary names", NEOFORGE_CLIENT,
                e -> e.edit(e.first("META-INF/jarjar/io.github.brener_fregulia.unified-server-common-"),
                        inner -> inner.add("unified/server/common/CompanionServer.class", "net/minecraft/class_155")),
                "unified-server-common-.*CompanionServer.class references net/minecraft/class_"));
    }

    /** Forge below 60 brings no MixinExtras: the client's Forge JAR nests it, described and with its license. */
    private static List<Scenario> forgeMixinExtras() {
        return List.of(
                Scenario.jar("M1 MixinExtras missing", FORGE_CLIENT, e -> e.remove("META-INF/jarjar/" + MIXIN_EXTRAS),
                        "missing nested JAR " + MIXIN_EXTRAS),
                Scenario.jar("M2 MixinExtras without its license", FORGE_CLIENT,
                        e -> e.remove("META-INF/LICENSE_MixinExtras"), "META-INF/LICENSE_MixinExtras"),
                Scenario.jar("M3 MixinExtras not described", FORGE_CLIENT, e -> e.remove("META-INF/jarjar/metadata.json"),
                        "META-INF/jarjar/metadata.json"));
    }

    /** R4: the Forge client and server JARs. */
    private static List<Scenario> forge() {
        return List.of(
                Scenario.jar("F1 client descriptor missing", FORGE_CLIENT, e -> e.remove("META-INF/mods.toml"),
                        "-forge.jar: missing META-INF/mods.toml"),
                Scenario.jar("F2 client pack.mcmeta missing", FORGE_CLIENT, e -> e.remove("pack.mcmeta"),
                        "missing required pack.mcmeta"),
                Scenario.jar("F3 client entry class missing", FORGE_CLIENT,
                        e -> e.remove("unified/client/forge/UnifiedClientForge.class"),
                        "missing Forge mod class unified.client.forge.UnifiedClientForge"),
                Scenario.jar("F4 undeclared Mixin configuration", FORGE_CLIENT,
                        e -> e.add("stray.mixins.json", "{\"package\": \"unified.qol.mixin\", \"mixins\": []}"),
                        "stray.mixins.json"),
                Scenario.jar("F5 a feature that names Forge", FORGE_CLIENT,
                        e -> e.append("unified/qol/Features.class", "net/minecraftforge/event/Any"),
                        "unified/qol/Features.class references net/minecraftforge/"),
                Scenario.jar("F6 a class that names Fabric", FORGE_CLIENT,
                        e -> e.append("unified/client/forge/ForgeHooks.class", "net/fabricmc/api/Any"),
                        "references net/fabricmc/"),
                Scenario.jar("F7 wrong client mod id", FORGE_CLIENT,
                        e -> e.replaceAll("META-INF/mods.toml", "modId = \"unified_client\"", "modId = \"other\""),
                        "mod id other, expected unified_client"),
                Scenario.jar("F8 Inventory Sort in the client", FORGE_CLIENT,
                        e -> e.add("unified/qol/feature/inventorysort/InventorySort.class", "x"),
                        "unified/qol/feature/inventorysort/"),
                Scenario.jar("F9 server references a client class", FORGE_SERVER,
                        e -> e.append("unified/server/forge/UnifiedServerForge.class", "net/minecraft/client/Minecraft"),
                        "references net/minecraft/client/"),
                Scenario.jar("F10 server menu Mixin missing", FORGE_SERVER,
                        e -> e.remove("unified/server/mixin/ServerMenuMixin.class"), "ServerMenuMixin"),
                Scenario.jar("F11 server entry class missing", FORGE_SERVER,
                        e -> e.remove("unified/server/forge/UnifiedServerForge.class"),
                        "missing Forge mod class unified.server.forge.UnifiedServerForge"),
                Scenario.jar("F12 the companion core names Forge", FORGE_SERVER,
                        e -> e.edit(e.first("META-INF/jarjar/unified-server-common-"),
                                inner -> inner.append("unified/server/common/CompanionHost.class", "net/minecraftforge/event/Any")),
                        "unified/server/common/CompanionHost.class references net/minecraftforge/"),
                Scenario.jar("F13 server game tests in the server", FORGE_SERVER,
                        e -> e.add("unified/server/forgetest/GameTests.class", "x"), NOT_PRODUCED),
                Scenario.dir("F14 missing Forge client", d -> delete(single(d, FORGE_CLIENT)),
                        "exactly one forge/unified-client-"),
                // Two mods with the same package: Forge does not start with both products installed.
                Scenario.jar("F15 shared library unpacked in the client", FORGE_CLIENT,
                        e -> e.add("unified/protocol/ProtocolLimits.class", "x"), "unified/protocol/ProtocolLimits.class"),
                Scenario.jar("F16 shared library not nested in the server", FORGE_SERVER,
                        e -> e.remove(e.first("META-INF/jarjar/unified-protocol-")), "missing nested JAR unified-protocol-"));
    }

    /** R4-S1: the universal Unified Server JAR (integrity manifest, adapter isolation, descriptors). */
    static List<Scenario> universalServerProduct() {
        return List.of(
                Scenario.jar("U1 library manifest digest does not match the nested JAR", UNIVERSAL,
                        e -> e.replaceAll(LIBRARIES, "(?m)^[0-9a-f]{8}", "00000000"),
                        "library manifest digest or length mismatch for META-INF/jars/unified-"),
                Scenario.jar("U1L universal JAR carrying only the Apache license", UNIVERSAL,
                        e -> e.replaceAll("META-INF/LICENSE", "(?s)^.*$", "Apache License"),
                        "META-INF/LICENSE differs from LICENSE"),
                Scenario.jar("U2 nested library missing from the manifest", UNIVERSAL,
                        e -> e.replaceAll(LIBRARIES, "(?m)^.*unified-server-common-.*$", ""),
                        "nested META-INF/jars/unified-server-common-.* is not in the library manifest"),
                Scenario.jar("U3 extra nested library", UNIVERSAL,
                        e -> e.add("META-INF/jars/unified-extra-1.0.jar", emptyJar()),
                        "nested META-INF/jars/unified-extra-1.0.jar is not in the library manifest"),
                Scenario.jar("U4 library listed twice", UNIVERSAL,
                        e -> e.append(LIBRARIES, manifestLine(e, "unified-protocol-") + "\n"),
                        "library manifest lists unified-protocol-.* twice"),
                Scenario.jar("U5 manifest names a library that is not nested", UNIVERSAL,
                        e -> e.append(LIBRARIES, manifestLine(e, "unified-protocol-").replace("unified-protocol-",
                                "unified-ghost-") + "\n"),
                        "lists META-INF/jars/unified-ghost-.*, which is not nested"),
                Scenario.jar("U6 unsafe library name in the manifest", UNIVERSAL,
                        e -> e.append(LIBRARIES, manifestLine(e, "unified-protocol-").replace("unified-protocol-",
                                "../unified-protocol-") + "\n"),
                        "malformed library manifest line"),
                Scenario.jar("U7 Paper adapter references Fabric", UNIVERSAL,
                        e -> e.add("unified/server/paper/Leak.class", "Lnet/fabricmc/api/ModInitializer;"),
                        "unified/server/paper/Leak.class references net/fabricmc/\\* \\(isolated"),
                Scenario.jar("U8 Fabric adapter references Paper", UNIVERSAL,
                        e -> e.add("unified/server/Leak.class", "Lorg/bukkit/Bukkit;"),
                        "unified/server/Leak.class references org/bukkit/\\* \\(isolated"),
                Scenario.jar("U9 Paper library loader removed from paper-plugin.yml", UNIVERSAL,
                        e -> e.replaceAll("paper-plugin.yml", "(?m)^loader: .*$", ""),
                        "paper-plugin.yml loader is null, expected unified.server.paper.boot.UnifiedServerPaperLoader"),
                Scenario.jar("U10 companion core flattened", UNIVERSAL,
                        e -> e.add("unified/server/common/CompanionServer.class", "x"),
                        "contains forbidden unified/server/common/CompanionServer.class"),
                Scenario.jar("U11 missing NeoForge descriptor", UNIVERSAL, e -> e.remove("META-INF/neoforge.mods.toml"),
                        "missing required META-INF/neoforge.mods.toml"),
                Scenario.jar("U11b missing NeoForge entry point", UNIVERSAL,
                        e -> e.remove("unified/server/neoforge/UnifiedServerNeoForge.class"),
                        "missing NeoForge mod class"),
                Scenario.jar("U11c NeoForge adapter references Fabric", UNIVERSAL,
                        e -> e.add("unified/server/neoforge/Leak.class", "Lnet/fabricmc/api/ModInitializer;"),
                        "unified/server/neoforge/Leak.class references net/fabricmc/\\* \\(isolated"),
                Scenario.jar("U11d JarJar path to a missing entry", UNIVERSAL,
                        e -> e.replaceAll("META-INF/jarjar/metadata.json", "META-INF/jars/unified-protocol-", "META-INF/jars/missing-"),
                        "JarJar metadata references missing nested JAR"),
                Scenario.jar("U12 missing integrity manifest", UNIVERSAL, e -> e.remove(LIBRARIES),
                        "missing library manifest META-INF/unified/server-libraries.txt"),
                Scenario.dir("U13 missing universal JAR", d -> delete(single(d, UNIVERSAL)),
                        "exactly one server/unified-server-"),
                // SA4: Paper internals only in the Shulker Access adapter; never bundled; the adapter never on Fabric.
                Scenario.jar("U14 API-only Paper class references Minecraft internals", UNIVERSAL,
                        e -> e.add("unified/server/paper/Leak.class", "Lnet/minecraft/server/level/ServerPlayer;"),
                        "unified/server/paper/Leak.class references net/minecraft/\\* \\(isolated"),
                Scenario.jar("U15 Paper library loader references CraftBukkit", UNIVERSAL,
                        e -> e.add("unified/server/paper/boot/Leak.class", "Lorg/bukkit/craftbukkit/entity/CraftPlayer;"),
                        "unified/server/paper/boot/Leak.class references org/bukkit/craftbukkit/\\* \\(isolated"),
                Scenario.jar("U16 Shulker Access adapter references Fabric", UNIVERSAL,
                        e -> e.add("unified/server/paper/shulker/Leak.class", "Lnet/fabricmc/api/ModInitializer;"),
                        "unified/server/paper/shulker/Leak.class references net/fabricmc/\\* \\(isolated"),
                Scenario.jar("U17 Shulker Access adapter missing", UNIVERSAL,
                        e -> e.remove("unified/server/paper/shulker/PaperShulkerAccess.class"),
                        "missing required unified/server/paper/shulker/PaperShulkerAccess.class"));
    }

    static List<Scenario> universalClient() {
        String jar = "unified-uspike-client-*.jar";
        return List.of(
                Scenario.jar("1 unexpected development class", jar,
                        e -> e.add("unified/uspike/client/DevProbe.class", "x"), "DevProbe.class " + NOT_PRODUCED),
                Scenario.jar("4 unexpected Mixin configuration", jar,
                        e -> e.add("unified_uspike.dev.mixins.json", "{\"package\":\"x\"}"), "is not declared by any descriptor"),
                Scenario.jar("8 duplicate archive entry", jar, e -> e.duplicate("unified_uspike.mixins.json"),
                        "duplicate entry unified_uspike.mixins.json"),
                Scenario.jar("10 missing NeoForge descriptor", jar, e -> e.remove("META-INF/neoforge.mods.toml"),
                        "missing required META-INF/neoforge.mods.toml"),
                Scenario.jar("10b missing Fabric descriptor", jar, e -> e.remove("fabric.mod.json"),
                        "missing required fabric.mod.json"),
                Scenario.jar("10c Paper descriptor in the client", jar, e -> e.add("paper-plugin.yml", "main: x"),
                        "contains forbidden paper-plugin.yml"),
                Scenario.jar("11a missing NeoForge entry point", jar,
                        e -> e.remove("unified/uspike/client/neoforge/UniversalClientNeoForge.class"),
                        "missing NeoForge mod class unified.uspike.client.neoforge.UniversalClientNeoForge"),
                Scenario.jar("11b missing Fabric entry point", jar,
                        e -> e.remove("unified/uspike/client/fabric/UniversalClientFabric.class"),
                        "Fabric entrypoint client class unified.uspike.client.fabric.UniversalClientFabric is missing"),
                Scenario.jar("12 Fabric-only Mixin configuration declared by NeoForge", jar,
                        e -> e.append("META-INF/neoforge.mods.toml", "\n[[mixins]]\nconfig = \"unified_uspike.fabric.mixins.json\"\n"),
                        "unified_uspike.fabric.mixins.json is fabric-only but declared by neoforge"),
                Scenario.jar("12b a loader declares a configuration twice", jar,
                        e -> e.append("META-INF/neoforge.mods.toml", "\n[[mixins]]\nconfig = \"unified_uspike.mixins.json\"\n"),
                        "neoforge declares unified_uspike.mixins.json twice"),
                Scenario.jar("13 shared library nested twice", jar,
                        e -> e.add("META-INF/jars/uspike-shared-0.0.0-r02.jar", e.get(e.first("META-INF/jars/uspike-shared-"))),
                        "shared library uspike-shared nested twice"),
                Scenario.jar("14 dedicated-server implementation in the client", jar,
                        e -> e.add("unified/uspike/server/ServerCore.class", "s"), "contains forbidden unified/uspike/server/ServerCore.class"),
                Scenario.jar("15 JarJar path to a missing entry", jar,
                        e -> e.replaceAll("META-INF/jarjar/metadata.json", "META-INF/jars/uspike-shared-", "META-INF/jars/missing-"),
                        "JarJar metadata references missing nested JAR META-INF/jars/missing-"));
    }

    static List<Scenario> universalServer() {
        String jar = "unified-uspike-server-*.jar";
        return List.of(
                Scenario.jar("10 missing Paper descriptor", jar, e -> e.remove("paper-plugin.yml"), "missing paper-plugin.yml"),
                Scenario.jar("10b missing NeoForge descriptor", jar, e -> e.remove("META-INF/neoforge.mods.toml"),
                        "missing required META-INF/neoforge.mods.toml"),
                Scenario.jar("11 missing Paper entry point", jar,
                        e -> e.remove("unified/uspike/server/paper/UniversalServerPaper.class"),
                        "paper-plugin.yml main class unified.uspike.server.paper.UniversalServerPaper is missing"),
                Scenario.jar("11b missing NeoForge entry point", jar,
                        e -> e.remove("unified/uspike/server/neoforge/UniversalServerNeoForge.class"),
                        "missing NeoForge mod class"),
                Scenario.jar("14a client feature class in the server", jar,
                        e -> e.add("unified/uspike/client/UniversalClient.class", "c"),
                        "contains forbidden unified/uspike/client/UniversalClient.class"),
                Scenario.jar("14b class referencing client UI", jar,
                        e -> e.add("unified/uspike/server/Leak.class", "Lnet/minecraft/client/gui/screens/Screen;"),
                        "Leak.class references net/minecraft/client/"),
                Scenario.jar("14c client Mixins in the server configuration", jar,
                        e -> e.replaceAll("unified_userver.mixins.json", "\"mixins\"\\s*:", "\"client\": [\"MinecraftServerStopMixin\"], \"mixins\":"),
                        "declares client Mixins in a server artifact"),
                Scenario.jar("13 shared library nested twice", jar,
                        e -> e.add("META-INF/jars/uspike-shared-0.0.0-r02.jar", e.get(e.first("META-INF/jars/uspike-shared-"))),
                        "shared library uspike-shared nested twice"),
                Scenario.jar("15 JarJar path to a missing entry", jar,
                        e -> e.replaceAll("META-INF/jarjar/metadata.json", "META-INF/jars/uspike-shared-", "META-INF/jars/missing-"),
                        "JarJar metadata references missing nested JAR"));
    }

    static void removeFirstDeclaredMixin(Entries e) {
        String config = new String(e.get("qol_unified.mixins.json"), StandardCharsets.UTF_8);
        String pkg = config.replaceAll("(?s).*\"package\"\\s*:\\s*\"([^\"]+)\".*", "$1");
        String name = config.replaceAll("(?s).*\"(client|mixins)\"\\s*:\\s*\\[\\s*\"([^\"]+)\".*", "$2");
        e.remove(ArchiveVerifier.classEntry(pkg + "." + name));
    }

    // ---- archive editing ----

    /** The entries of a JAR in order; written back as a STORED zip (duplicates allowed, unlike java.util.zip). */
    static final class Entries {
        final List<Map.Entry<String, byte[]>> list = new ArrayList<>();

        static Entries read(Path jar) {
            try {
                Entries out = new Entries();
                ArchiveVerifier.read(Files.readAllBytes(jar)).forEach((k, v) -> out.list.add(new SimpleEntry<>(k, v)));
                return out;
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        byte[] get(String name) {
            return list.stream().filter(x -> x.getKey().equals(name)).findFirst().orElseThrow(
                    () -> new IllegalStateException("no entry " + name)).getValue();
        }

        String first(String prefix) {
            return list.stream().map(Map.Entry::getKey).filter(k -> k.startsWith(prefix)).findFirst().orElseThrow();
        }

        void add(String name, String text) {
            add(name, text.getBytes(StandardCharsets.UTF_8));
        }

        void add(String name, byte[] bytes) {
            list.add(new SimpleEntry<>(name, bytes));
        }

        void remove(String name) {
            if (!list.removeIf(x -> x.getKey().equals(name))) throw new IllegalStateException("no entry " + name);
        }

        void duplicate(String name) {
            add(name, get(name));
        }

        void replaceAll(String name, String regex, String replacement) {
            String text = new String(get(name), StandardCharsets.UTF_8);
            String changed = text.replaceAll(regex, java.util.regex.Matcher.quoteReplacement(replacement));
            if (changed.equals(text)) throw new IllegalStateException("no match for " + regex + " in " + name);
            set(name, changed);
        }

        void append(String name, String text) {
            set(name, new String(get(name), StandardCharsets.UTF_8) + text);
        }

        private void set(String name, String text) {
            for (Map.Entry<String, byte[]> x : list) {
                if (x.getKey().equals(name)) x.setValue(text.getBytes(StandardCharsets.UTF_8));
            }
        }

        void write(Path jar) {
            write(jar, list);
        }

        /** Rewrites the nested JAR {@code name} through {@code change}. */
        void edit(String name, java.util.function.Consumer<Entries> change) {
            Entries inner = new Entries();
            try {
                ArchiveVerifier.read(get(name)).forEach((k, v) -> inner.list.add(new SimpleEntry<>(k, v)));
            } catch (IOException ex) {
                throw new UncheckedIOException(ex);
            }
            change.accept(inner);
            for (Map.Entry<String, byte[]> x : list) {
                if (x.getKey().equals(name)) x.setValue(bytes(inner.list));
            }
        }

        static void write(Path jar, List<Map.Entry<String, byte[]>> entries) {
            try {
                Files.write(jar, bytes(entries));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        static byte[] bytes(List<Map.Entry<String, byte[]>> entries) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ByteArrayOutputStream central = new ByteArrayOutputStream();
            for (Map.Entry<String, byte[]> entry : entries) {
                byte[] name = entry.getKey().getBytes(StandardCharsets.UTF_8);
                byte[] data = entry.getValue();
                CRC32 crc = new CRC32();
                crc.update(data);
                int offset = out.size();
                out.writeBytes(header(0x04034b50, 30, name, data.length, (int) crc.getValue(), 0));
                out.writeBytes(data);
                central.writeBytes(header(0x02014b50, 46, name, data.length, (int) crc.getValue(), offset));
            }
            int centralOffset = out.size();
            out.writeBytes(central.toByteArray());
            ByteBuffer end = ByteBuffer.allocate(22).order(ByteOrder.LITTLE_ENDIAN);
            end.putInt(0x06054b50).putShort((short) 0).putShort((short) 0).putShort((short) entries.size())
                    .putShort((short) entries.size()).putInt(central.size()).putInt(centralOffset).putShort((short) 0);
            out.writeBytes(end.array());
            return out.toByteArray();
        }

        private static byte[] header(int signature, int size, byte[] name, int length, int crc, int offset) {
            ByteBuffer b = ByteBuffer.allocate(size + name.length).order(ByteOrder.LITTLE_ENDIAN);
            b.putInt(signature);
            if (signature == 0x02014b50) b.putShort((short) 20); // version made by
            b.putShort((short) 20).putShort((short) 0).putShort((short) 0).putShort((short) 0).putShort((short) 0)
                    .putInt(crc).putInt(length).putInt(length).putShort((short) name.length).putShort((short) 0);
            if (signature == 0x02014b50) {
                b.putShort((short) 0).putShort((short) 0).putShort((short) 0).putInt(0).putInt(offset);
            }
            b.put(name);
            return b.array();
        }
    }

    static byte[] emptyJar() {
        try {
            Path tmp = Files.createTempFile("empty", ".jar");
            Entries.write(tmp, List.of(new SimpleEntry<>("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\n".getBytes())));
            byte[] bytes = Files.readAllBytes(tmp);
            Files.delete(tmp);
            return bytes;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // ---- files ----

    static Path single(Path dir, String glob) {
        Pattern p = ArchiveVerifier.glob(glob);
        try (Stream<Path> walk = Files.walk(dir)) {
            List<Path> hits = walk.filter(Files::isRegularFile)
                    .filter(f -> p.matcher(dir.relativize(f).toString().replace('\\', '/')).matches()).toList();
            if (hits.size() != 1) throw new IllegalStateException(glob + " matches " + hits);
            return hits.get(0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static Map<String, String> hashes(Path dir) throws Exception {
        Map<String, String> out = new TreeMap<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path f : walk.filter(Files::isRegularFile).toList()) {
                out.put(dir.relativize(f).toString(), HexFormat.of().formatHex(
                        MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(f))));
            }
        }
        return out;
    }

    static void copyTree(Path from, Path to) {
        try (Stream<Path> walk = Files.walk(from)) {
            for (Path f : walk.toList()) {
                Path target = to.resolve(from.relativize(f).toString());
                if (Files.isDirectory(f)) Files.createDirectories(target);
                else Files.copy(f, target);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void copyFile(Path from, Path to) {
        try {
            Files.copy(from, to);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void write(Path file, String text) {
        try {
            Files.writeString(file, text);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void delete(Path file) {
        try {
            Files.delete(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void deleteTree(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            for (Path p : walk.sorted(Comparator.reverseOrder()).toList()) Files.delete(p);
        }
    }
}
