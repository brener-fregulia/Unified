import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/**
 * Packaging guard for Unified artifacts (R1a): checks a distribution directory and each JAR in it against an explicit
 * contract given on the command line. JDK only; run with the source launcher, e.g.
 * {@code java gradle/verification/ArchiveVerifier.java --dir dist --expect 'unified-qol-*.jar' --jar 'unified-qol-*.jar'
 * --from mods/qol/build/classes/java/main ...}. Called by the root {@code verifyDist} task and by the universal-JAR
 * spike; its negative tests are {@code ArchiveVerifierTest.java} next to it.
 *
 * <p>Global options (before the first {@code --jar}):
 * <ul>
 * <li>{@code --dir D}: the distribution directory; {@code --jar} and {@code --expect} are relative to it.</li>
 * <li>{@code --expect GLOB}: exactly one file matches; together they are the only files allowed in D.</li>
 * <li>{@code --forbid-from LABEL=DIR}: classes and Mixin configurations of a non-production source-set output
 * (tests, game tests, fixtures, benchmarks, probes); none may appear in any JAR.</li>
 * </ul>
 * Per-JAR options (after {@code --jar GLOB}):
 * <ul>
 * <li>{@code --from DIR}: production source-set output; every packaged file must exist in one of them (or be a
 * manifest, an expected nested JAR or {@code --allow}ed).</li>
 * <li>{@code --allow ENTRY}, {@code --require ENTRY}, {@code --forbid ENTRY}, {@code --forbid-prefix PREFIX}.</li>
 * <li>{@code --forbid-reference PREFIX}: no class, nested libraries included, may reference a class name starting with
 * PREFIX (e.g. client classes in a server JAR).</li>
 * <li>{@code --nested GLOB}: the nested JARs ({@code META-INF/jars/}, {@code META-INF/jarjar/}) are exactly these.</li>
 * <li>{@code --nested-from GLOB=DIR} (repeatable): every file of a nested JAR matching GLOB comes from DIR (the
 * library's production output), apart from its manifest and Loom's generated {@code fabric.mod.json}; it bundles no
 * platform or runtime class either.</li>
 * <li>{@code --forbid-dependency MODID}: no descriptor declares any relationship to this mod id (Fabric
 * {@code depends}, {@code recommends}, {@code suggests}, {@code breaks}, {@code conflicts}; a NeoForge
 * {@code [[dependencies.*]]} entry), e.g. a language runtime the JAR no longer needs (R2.4).</li>
 * <li>{@code --mod-id ID}: every mod descriptor present declares this id.</li>
 * <li>{@code --neoforge-mod CLASS}: the class exists and carries {@code @Mod}.</li>
 * <li>{@code --forge-mod CLASS}: the same for Forge, whose descriptor is {@code META-INF/mods.toml} and whose Mixin
 * configurations are the manifest's {@code MixinConfigs}.</li>
 * <li>{@code --paper-main CLASS}, {@code --paper-loader CLASS}: {@code paper-plugin.yml} names these and they exist.</li>
 * <li>{@code --loader-only LOADER=CONFIG}: that Mixin configuration is declared by that loader's descriptor only.
 * Every other configuration must be declared by each mod loader's descriptor in the JAR.</li>
 * <li>{@code --no-client-mixins}: no Mixin configuration has client Mixins.</li>
 * <li>{@code --library-manifest ENTRY} (R4-S1, Q-U6): ENTRY lists every nested JAR ({@code <sha256> <length> <name>
 * <platforms>}); each digest and length is recomputed, and duplicates, omissions, extra libraries and unsafe names
 * are rejected.</li>
 * <li>{@code --isolate GLOB=PREFIX} (R4-S1): no class, nested ones included, whose entry matches GLOB ({@code *} within a directory,
 * {@code **} across directories) references a class name starting with PREFIX, e.g. the Paper adapter and Fabric.</li>
 * <li>{@code --confine PREFIX=ALLOWED} (SA4): every entry under PREFIX lies under ALLOWED, e.g. only the Shulker Access
 * engine of the companion core in the Paper plugin.</li>
 * <li>{@code --java N} (before the first {@code --jar}, MV-Legacy): no class of any JAR or nested JAR needs a Java newer
 * than N.</li>
 * <li>{@code --same ENTRY=FILE}: ENTRY is present with exactly FILE's bytes, e.g. the license texts and notices. A nested
 * JAR must equal the LICENSE and NOTICE of its {@code --nested-from} directories.</li>
 * </ul>
 * Always checked: no duplicate entry; no Minecraft, loader, platform API, Mixin or Kotlin runtime class; descriptors
 * parse; every referenced entry point, Mixin configuration, Mixin class, config plugin and nested JAR exists; every
 * packaged Mixin configuration is declared; no loader declares a configuration twice; no shared library nested twice
 * or both nested and flattened. Archive validity does not prove that Mixins apply at run time.
 */
public final class ArchiveVerifier {
    /** Never packaged: Minecraft, loaders, platform APIs, Mixin, ASM, Kotlin runtime. */
    static final List<String> PLATFORM_PREFIXES = List.of("net/minecraft/", "com/mojang/", "net/fabricmc/",
            "net/neoforged/", "org/bukkit/", "io/papermc/", "org/spigotmc/", "org/spongepowered/", "org/objectweb/",
            "kotlin/", "kotlinx/");

    private ArchiveVerifier() {
    }

    public static void main(String[] args) {
        List<String> problems = verify(args);
        if (!problems.isEmpty()) {
            problems.forEach(p -> System.err.println("error: " + p));
            System.exit(1);
        }
    }

    private static final class JarContract {
        final String glob;
        final List<Path> from = new ArrayList<>();
        final Set<String> allow = new HashSet<>();
        final List<String> require = new ArrayList<>();
        final List<String> forbid = new ArrayList<>();
        final List<String> forbidPrefix = new ArrayList<>();
        final List<String> forbidReference = new ArrayList<>();
        /** Text that no resource (a non-class entry such as a translation or Mixin configuration) may contain. */
        final List<String> forbidText = new ArrayList<>();
        final List<String> forbidDependency = new ArrayList<>();
        final List<String> nested = new ArrayList<>();
        final List<Map.Entry<String, Path>> nestedFrom = new ArrayList<>();
        final List<String> neoforgeMods = new ArrayList<>();
        final List<String> forgeMods = new ArrayList<>();
        final Map<String, String> loaderOnly = new LinkedHashMap<>();
        String modId;
        String paperMain;
        String paperLoader;
        String libraryManifest;
        final List<Map.Entry<String, String>> isolate = new ArrayList<>();
        final List<Map.Entry<String, String>> confine = new ArrayList<>();
        final List<Map.Entry<String, Path>> same = new ArrayList<>();
        boolean noClientMixins;

        JarContract(String glob) {
            this.glob = glob;
        }
    }

    /** Returns every problem found; empty means the contract holds. */
    public static List<String> verify(String[] args) {
        Path dir = Path.of(".");
        List<String> expect = new ArrayList<>();
        List<Map.Entry<String, Path>> forbidFrom = new ArrayList<>();
        List<JarContract> jars = new ArrayList<>();
        JarContract jar = null;
        int javaRelease = Integer.MAX_VALUE;
        for (int i = 0; i < args.length; i++) {
            String option = args[i];
            if (option.equals("--no-client-mixins")) {
                current(jar, option).noClientMixins = true;
                continue;
            }
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException("missing value for " + option);
            }
            String value = args[++i];
            switch (option) {
                case "--dir" -> dir = Path.of(value);
                case "--expect" -> expect.add(value);
                case "--java" -> javaRelease = Integer.parseInt(value);
                case "--forbid-from" -> {
                    int eq = value.indexOf('=');
                    forbidFrom.add(Map.entry(value.substring(0, eq), Path.of(value.substring(eq + 1))));
                }
                case "--jar" -> jars.add(jar = new JarContract(value));
                case "--from" -> current(jar, option).from.add(Path.of(value));
                case "--allow" -> current(jar, option).allow.add(value);
                case "--require" -> current(jar, option).require.add(value);
                case "--forbid" -> current(jar, option).forbid.add(value);
                case "--forbid-prefix" -> current(jar, option).forbidPrefix.add(value);
                case "--forbid-reference" -> current(jar, option).forbidReference.add(value);
                case "--forbid-text" -> current(jar, option).forbidText.add(value);
                case "--forbid-dependency" -> current(jar, option).forbidDependency.add(value);
                case "--nested" -> current(jar, option).nested.add(value);
                case "--nested-from" -> {
                    int eq = value.indexOf('=');
                    if (eq <= 0) throw new IllegalArgumentException("--nested-from needs GLOB=DIR: " + value);
                    current(jar, option).nestedFrom.add(Map.entry(value.substring(0, eq), Path.of(value.substring(eq + 1))));
                }
                case "--mod-id" -> current(jar, option).modId = value;
                case "--neoforge-mod" -> current(jar, option).neoforgeMods.add(value);
                case "--forge-mod" -> current(jar, option).forgeMods.add(value);
                case "--paper-main" -> current(jar, option).paperMain = value;
                case "--paper-loader" -> current(jar, option).paperLoader = value;
                case "--library-manifest" -> current(jar, option).libraryManifest = value;
                case "--isolate" -> {
                    int eq = value.indexOf('=');
                    current(jar, option).isolate.add(Map.entry(value.substring(0, eq), value.substring(eq + 1)));
                }
                case "--same" -> {
                    int at = value.indexOf('=');
                    if (at < 1) throw new IllegalArgumentException("--same needs ENTRY=FILE: " + value);
                    current(jar, option).same.add(Map.entry(value.substring(0, at), Path.of(value.substring(at + 1))));
                }
                case "--confine" -> {
                    int eq = value.indexOf('=');
                    if (eq <= 0) throw new IllegalArgumentException("--confine needs PREFIX=ALLOWED: " + value);
                    current(jar, option).confine.add(Map.entry(value.substring(0, eq), value.substring(eq + 1)));
                }
                case "--loader-only" -> {
                    int eq = value.indexOf('=');
                    current(jar, option).loaderOnly.put(value.substring(eq + 1), value.substring(0, eq));
                }
                default -> throw new IllegalArgumentException("unknown option " + option);
            }
        }
        List<String> problems = new ArrayList<>();
        Map<String, String> forbiddenEntries = forbiddenEntries(forbidFrom);
        if (!expect.isEmpty()) {
            checkLayout(dir, expect, problems);
        }
        for (JarContract contract : jars) {
            List<Path> matches = match(dir, contract.glob);
            if (matches.size() != 1) {
                problems.add(contract.glob + ": expected exactly one JAR, found " + matches.size());
                continue;
            }
            checkJar(matches.get(0), contract, forbiddenEntries, javaRelease, problems);
        }
        return problems;
    }

    private static JarContract current(JarContract jar, String option) {
        if (jar == null) {
            throw new IllegalArgumentException(option + " must follow --jar");
        }
        return jar;
    }

    /** A class built for a newer Java fails only when the game first loads it, so it is checked here. */
    private static void checkJava(String jar, Map<String, byte[]> content, int javaRelease, List<String> problems) {
        List<String> newer = content.entrySet().stream().filter(e -> e.getKey().endsWith(".class") && e.getValue().length > 7
                && e.getValue()[0] == (byte) 0xCA && ((e.getValue()[6] & 0xFF) << 8 | e.getValue()[7] & 0xFF) - 44L > javaRelease).map(Map.Entry::getKey).sorted().toList();
        if (!newer.isEmpty()) {
            problems.add(jar + ": " + newer.size() + " classes need a Java newer than " + javaRelease + ", e.g. " + newer.get(0));
        }
    }

    // ---- distribution layout ----

    private static void checkLayout(Path dir, List<String> expect, List<String> problems) {
        Set<String> files = new TreeSet<>();
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.filter(Files::isRegularFile).forEach(f -> files.add(dir.relativize(f).toString().replace('\\', '/')));
        } catch (IOException e) {
            problems.add("cannot list " + dir + ": " + e.getMessage());
            return;
        }
        Set<String> expected = new HashSet<>();
        for (String glob : expect) {
            Pattern pattern = glob(glob);
            List<String> hits = files.stream().filter(f -> pattern.matcher(f).matches()).toList();
            if (hits.size() != 1) {
                problems.add("distribution must hold exactly one " + glob + ", found " + hits);
            }
            expected.addAll(hits);
        }
        files.stream().filter(f -> !expected.contains(f))
                .forEach(f -> problems.add("unexpected distribution file " + f));
    }

    private static List<Path> match(Path dir, String glob) {
        // Windows refuses a path with a '*', so a pattern is never resolved as one.
        if (!glob.contains("*") && Files.isRegularFile(dir.resolve(glob))) {
            return List.of(dir.resolve(glob));
        }
        Pattern pattern = glob(glob);
        try (Stream<Path> walk = Files.walk(dir)) {
            return walk.filter(Files::isRegularFile)
                    .filter(f -> pattern.matcher(dir.relativize(f).toString().replace('\\', '/')).matches()).toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    /** {@code *} matches within one path segment. */
    static Pattern glob(String glob) {
        StringBuilder regex = new StringBuilder();
        for (char c : glob.toCharArray()) {
            regex.append(c == '*' ? "[^/]*" : Pattern.quote(String.valueOf(c)));
        }
        return Pattern.compile(regex.toString().replace("[^/]*[^/]*", ".*"));
    }

    // ---- one JAR ----

    private static void checkJar(Path path, JarContract c, Map<String, String> forbiddenEntries, int javaRelease,
            List<String> problems) {
        String name = path.getFileName().toString();
        List<String> names;
        Map<String, byte[]> content;
        try {
            byte[] bytes = Files.readAllBytes(path);
            names = centralDirectoryNames(bytes);
            content = read(bytes);
        } catch (IOException | RuntimeException e) {
            problems.add(name + ": not a readable JAR (" + e.getMessage() + ")");
            return;
        }
        Set<String> seen = new HashSet<>();
        for (String entry : names) {
            if (!seen.add(entry)) {
                problems.add(name + ": duplicate entry " + entry);
            }
        }
        Set<String> files = new LinkedHashSet<>();
        for (String entry : names) {
            if (!entry.endsWith("/")) files.add(entry);
        }

        checkJava(name, content, javaRelease, problems);

        // Nested JARs: exactly the expected ones, each a different library, none also flattened.
        List<String> nested = files.stream()
                .filter(e -> (e.startsWith("META-INF/jars/") || e.startsWith("META-INF/jarjar/")) && e.endsWith(".jar"))
                .toList();
        for (String n : nested) {
            String file = n.substring(n.lastIndexOf('/') + 1);
            if (c.nested.stream().noneMatch(g -> glob(g).matcher(file).matches())) {
                problems.add(name + ": unexpected nested JAR " + n);
            }
        }
        for (String g : c.nested) {
            if (nested.stream().noneMatch(n -> glob(g).matcher(n.substring(n.lastIndexOf('/') + 1)).matches())) {
                problems.add(name + ": missing nested JAR " + g);
            }
        }
        Map<String, String> libraries = new HashMap<>();
        for (String n : nested) {
            String library = n.substring(n.lastIndexOf('/') + 1).replaceFirst("-\\d[^/]*\\.jar$", "");
            String previous = libraries.put(library, n);
            if (previous != null) {
                problems.add(name + ": shared library " + library + " nested twice (" + previous + ", " + n + ")");
            }
            try {
                Map<String, byte[]> innerContent = read(content.get(n));
                Set<String> innerFiles = innerContent.keySet();
                checkJava(name + ": nested " + n, innerContent, javaRelease, problems);
                for (String inner : innerFiles) {
                    if (inner.endsWith(".class") && files.contains(inner)) {
                        problems.add(name + ": " + inner + " is both flattened and nested in " + n);
                        break;
                    }
                }
                for (String inner : innerFiles) { // a library in another platform's names would only fail in the game
                    if (!inner.endsWith(".class")) continue;
                    String text = new String(innerContent.get(inner), StandardCharsets.ISO_8859_1);
                    for (String prefix : c.forbidReference) {
                        if (text.contains(prefix)) problems.add(name + ": nested " + n + ": " + inner + " references " + prefix + "*");
                    }
                    for (Map.Entry<String, String> rule : c.isolate) {
                        if (glob(rule.getKey()).matcher(inner).matches() && text.contains(rule.getValue())) {
                            problems.add(name + ": nested " + n + ": " + inner + " references " + rule.getValue()
                                    + "* (isolated from " + rule.getKey() + ")");
                        }
                    }
                }
                String nestedFile = n.substring(n.lastIndexOf('/') + 1);
                List<Path> sources = c.nestedFrom.stream().filter(e -> glob(e.getKey()).matcher(nestedFile).matches())
                        .map(Map.Entry::getValue).toList();
                if (!sources.isEmpty()) {
                    for (String text : List.of("META-INF/LICENSE", "META-INF/NOTICE")) {
                        for (Path source : sources) {
                            Path expected = source.resolve(text);
                            if (Files.isRegularFile(expected)
                                    && !java.util.Arrays.equals(Files.readAllBytes(expected), innerContent.get(text))) {
                                problems.add(name + ": nested " + n + " lacks the expected " + text);
                            }
                        }
                    }
                    for (String inner : innerFiles) {
                        if (inner.endsWith("/") || inner.equals("META-INF/MANIFEST.MF") || inner.equals("fabric.mod.json")) {
                            continue;
                        }
                        for (String prefix : PLATFORM_PREFIXES) {
                            if (inner.startsWith(prefix)) {
                                problems.add(name + ": nested " + n + " bundles platform or runtime class " + inner);
                            }
                        }
                        if (sources.stream().noneMatch(d -> Files.isRegularFile(d.resolve(inner)))) {
                            problems.add(name + ": nested " + n + " contains " + inner
                                    + ", not produced by its production source sets");
                        }
                    }
                }
            } catch (IOException e) {
                problems.add(name + ": nested " + n + " is not readable");
            }
        }

        // Provenance: every file comes from a production source-set output, or is expected packaging.
        boolean checkProvenance = !c.from.isEmpty();
        for (String entry : files) {
            String forbidden = forbiddenEntries.get(entry);
            if (forbidden != null) {
                problems.add(name + ": development or test content " + entry + " (from " + forbidden + ")");
                continue;
            }
            for (String prefix : PLATFORM_PREFIXES) {
                if (entry.startsWith(prefix)) {
                    problems.add(name + ": bundles platform or runtime class " + entry);
                }
            }
            for (String prefix : c.forbidPrefix) {
                if (entry.startsWith(prefix)) {
                    problems.add(name + ": contains forbidden " + entry);
                }
            }
            boolean packaging = entry.equals("META-INF/MANIFEST.MF") || nested.contains(entry) || c.allow.contains(entry);
            if (checkProvenance && !packaging && c.from.stream().noneMatch(d -> Files.isRegularFile(d.resolve(entry)))) {
                problems.add(name + ": " + entry + " is not produced by the production source sets");
            }
        }
        // A build folder can keep a nested class whose source is gone; its outer class no longer names it (NestMembers).
        for (String entry : files) {
            int nest = entry.indexOf('$');
            if (nest < 0 || !entry.startsWith("unified/") || !entry.endsWith(".class")) continue;
            byte[] outer = content.get(entry.substring(0, nest) + ".class");
            if (outer == null || !new String(outer, StandardCharsets.ISO_8859_1)
                    .contains(entry.substring(0, entry.length() - ".class".length()))) {
                problems.add(name + ": " + entry + " is not a nested class of its outer class (left over from an older build?)");
            }
        }
        for (String entry : c.require) {
            if (!files.contains(entry)) problems.add(name + ": missing required " + entry);
        }
        for (Map.Entry<String, Path> same : c.same) {
            byte[] actual = content.get(same.getKey());
            byte[] expected;
            try {
                expected = Files.readAllBytes(same.getValue());
            } catch (IOException e) {
                problems.add(name + ": cannot read " + same.getValue() + " to compare " + same.getKey());
                continue;
            }
            if (actual == null) {
                problems.add(name + ": missing required " + same.getKey());
            } else if (!java.util.Arrays.equals(actual, expected)) {
                problems.add(name + ": " + same.getKey() + " differs from " + same.getValue().getFileName());
            }
        }
        for (String entry : c.forbid) {
            if (files.contains(entry)) problems.add(name + ": contains forbidden " + entry);
        }
        if (!c.forbidText.isEmpty()) {
            for (String entry : files) {
                if (entry.endsWith(".class") || entry.endsWith(".jar") || entry.endsWith(".png") || content.get(entry) == null) continue;
                String text = new String(content.get(entry), StandardCharsets.UTF_8);
                for (String forbidden : c.forbidText) {
                    if (text.contains(forbidden)) problems.add(name + ": " + entry + " contains forbidden text " + forbidden);
                }
            }
        }
        if (!c.forbidReference.isEmpty()) {
            for (String entry : files) {
                if (!entry.endsWith(".class")) continue;
                String text = new String(content.get(entry), StandardCharsets.ISO_8859_1);
                for (String prefix : c.forbidReference) {
                    if (text.contains(prefix)) problems.add(name + ": " + entry + " references " + prefix + "*");
                }
            }
        }

        for (Map.Entry<String, String> rule : c.isolate) {
            Pattern scope = glob(rule.getKey());
            for (String entry : files) {
                if (!entry.endsWith(".class") || !scope.matcher(entry).matches()) continue;
                if (new String(content.get(entry), StandardCharsets.ISO_8859_1).contains(rule.getValue())) {
                    problems.add(name + ": " + entry + " references " + rule.getValue() + "* (isolated from "
                            + rule.getKey() + ")");
                }
            }
        }
        for (Map.Entry<String, String> rule : c.confine) {
            for (String entry : files) {
                if (entry.startsWith(rule.getKey()) && !entry.equals(rule.getKey()) && !entry.startsWith(rule.getValue())) {
                    problems.add(name + ": " + entry + " is outside " + rule.getValue() + " (confined " + rule.getKey() + ")");
                }
            }
        }
        if (c.libraryManifest != null) {
            checkLibraryManifest(name, content, nested, c.libraryManifest, problems);
        }

        // Descriptors.
        Map<String, List<String>> mixinsByLoader = new LinkedHashMap<>();
        Set<String> modIds = new LinkedHashSet<>();
        if (content.containsKey("fabric.mod.json")) {
            checkFabric(name, content, files, modIds, mixinsByLoader, problems);
        }
        if (content.containsKey("META-INF/neoforge.mods.toml")) {
            checkNeoForge(name, text(content, "META-INF/neoforge.mods.toml"), files, modIds, mixinsByLoader, problems);
        }
        if (!c.forgeMods.isEmpty()) {
            checkForge(name, content, modIds, mixinsByLoader, problems);
        }
        if (!c.forbidDependency.isEmpty()) {
            checkForbiddenDependencies(name, content, c.forbidDependency, problems);
        }
        if (content.containsKey("META-INF/jarjar/metadata.json")) {
            checkJarJar(name, content, files, problems);
        }
        if (content.containsKey("paper-plugin.yml")) {
            checkPaper(name, text(content, "paper-plugin.yml"), files, c, problems);
        } else if (c.paperMain != null) {
            problems.add(name + ": missing paper-plugin.yml");
        }
        if (c.modId != null) {
            for (String id : modIds) {
                if (!id.equals(c.modId)) problems.add(name + ": mod id " + id + ", expected " + c.modId);
            }
            if (modIds.isEmpty()) problems.add(name + ": no mod descriptor declares " + c.modId);
        }
        checkModClasses(name, content, c.neoforgeMods, "NeoForge", "Lnet/neoforged/fml/common/Mod;", problems);
        checkModClasses(name, content, c.forgeMods, "Forge", "Lnet/minecraftforge/fml/common/Mod;", problems);

        // Mixins: declared once per loader, all present, every packaged configuration declared.
        Set<String> declared = new HashSet<>();
        mixinsByLoader.forEach((loader, configs) -> {
            Set<String> once = new HashSet<>();
            for (String config : configs) {
                if (!once.add(config)) problems.add(name + ": " + loader + " declares " + config + " twice");
                declared.add(config);
                String owner = c.loaderOnly.get(config);
                if (owner != null && !owner.equals(loader)) {
                    problems.add(name + ": " + config + " is " + owner + "-only but declared by " + loader);
                }
            }
        });
        // A shared configuration must reach every loader the archive serves.
        for (String config : declared) {
            if (!c.loaderOnly.containsKey(config)) {
                mixinsByLoader.forEach((loader, configs) -> {
                    if (!configs.contains(config)) problems.add(name + ": " + config + " is not declared by " + loader);
                });
            }
        }
        for (String entry : files) {
            if (entry.endsWith(".mixins.json") && !declared.contains(entry)) {
                problems.add(name + ": Mixin configuration " + entry + " is not declared by any descriptor");
            }
        }
        for (String config : declared) {
            if (!files.contains(config)) {
                problems.add(name + ": missing Mixin configuration " + config);
                continue;
            }
            checkMixinConfig(name, config, text(content, config), files, c.noClientMixins, problems);
        }
        c.loaderOnly.keySet().stream().filter(cfg -> !declared.contains(cfg))
                .forEach(cfg -> problems.add(name + ": loader-only Mixin configuration " + cfg + " is not declared"));
    }

    private static void checkFabric(String jar, Map<String, byte[]> content, Set<String> files, Set<String> modIds,
            Map<String, List<String>> mixins, List<String> problems) {
        Object parsed;
        try {
            parsed = Json.parse(text(content, "fabric.mod.json"));
        } catch (RuntimeException e) {
            problems.add(jar + ": fabric.mod.json does not parse: " + e.getMessage());
            return;
        }
        if (!(parsed instanceof Map<?, ?> mod) || !(mod.get("id") instanceof String id)) {
            problems.add(jar + ": fabric.mod.json has no id");
            return;
        }
        modIds.add(id);
        if (mod.get("entrypoints") instanceof Map<?, ?> entrypoints) {
            entrypoints.forEach((key, list) -> {
                for (Object e : list instanceof List<?> l ? l : List.of()) {
                    Object value = e instanceof Map<?, ?> m ? m.get("value") : e;
                    String type = String.valueOf(value).split("::")[0];
                    if (!files.contains(classEntry(type))) {
                        problems.add(jar + ": Fabric entrypoint " + key + " class " + type + " is missing");
                    }
                }
            });
        }
        List<String> configs = new ArrayList<>();
        for (Object m : mod.get("mixins") instanceof List<?> l ? l : List.of()) {
            configs.add(String.valueOf(m instanceof Map<?, ?> map ? map.get("config") : m));
        }
        mixins.put("fabric", configs);
        Set<String> declared = new HashSet<>();
        for (Object j : mod.get("jars") instanceof List<?> l ? l : List.of()) {
            String file = j instanceof Map<?, ?> map ? String.valueOf(map.get("file")) : String.valueOf(j);
            declared.add(file);
            if (!files.contains(file)) problems.add(jar + ": fabric.mod.json references missing nested JAR " + file);
        }
        // Fabric loads only declared nested JARs: a packaged but undeclared one crashes at its first use.
        for (String file : files) {
            if (file.startsWith("META-INF/jars/") && file.endsWith(".jar") && !declared.contains(file)) {
                problems.add(jar + ": fabric.mod.json does not declare nested JAR " + file);
            }
        }
    }

    private static final List<String> FABRIC_RELATIONS = List.of("depends", "recommends", "suggests", "breaks",
            "conflicts");

    private static void checkForbiddenDependencies(String jar, Map<String, byte[]> content, List<String> forbidden,
            List<String> problems) {
        if (content.containsKey("fabric.mod.json")) {
            try {
                if (Json.parse(text(content, "fabric.mod.json")) instanceof Map<?, ?> mod) {
                    for (String relation : FABRIC_RELATIONS) {
                        if (!(mod.get(relation) instanceof Map<?, ?> ids)) continue;
                        for (String id : forbidden) {
                            if (ids.containsKey(id)) {
                                problems.add(jar + ": fabric.mod.json " + relation + " forbidden mod " + id);
                            }
                        }
                    }
                }
            } catch (RuntimeException e) {
                // Reported by checkFabric.
            }
        }
        if (content.containsKey("META-INF/neoforge.mods.toml")) {
            String table = "";
            for (String line : text(content, "META-INF/neoforge.mods.toml").split("\n")) {
                Matcher t = TOML_TABLE.matcher(line);
                if (t.matches()) {
                    table = t.group(1);
                    continue;
                }
                Matcher kv = TOML_STRING.matcher(line);
                if (table.startsWith("dependencies.") && kv.matches() && kv.group(1).equals("modId")
                        && forbidden.contains(kv.group(2))) {
                    problems.add(jar + ": neoforge.mods.toml declares a dependency on forbidden mod " + kv.group(2));
                }
            }
        }
    }

    private static final Pattern TOML_TABLE = Pattern.compile("^\\s*\\[\\[\\s*([A-Za-z0-9_.]+)\\s*]]\\s*$");
    private static final Pattern TOML_STRING = Pattern.compile("^\\s*([A-Za-z0-9_]+)\\s*=\\s*\"([^\"]*)\"\\s*(#.*)?$");

    private static void checkModClasses(String jar, Map<String, byte[]> content, List<String> mods, String loader,
            String annotation, List<String> problems) {
        for (String mod : mods) {
            byte[] bytes = content.get(classEntry(mod));
            if (bytes == null) {
                problems.add(jar + ": missing " + loader + " mod class " + mod);
            } else if (!new String(bytes, StandardCharsets.ISO_8859_1).contains(annotation)) {
                problems.add(jar + ": " + mod + " has no @Mod annotation");
            }
        }
    }

    /** Forge: the mod ids of {@code META-INF/mods.toml} and the Mixin configurations of the manifest. */
    private static void checkForge(String jar, Map<String, byte[]> content, Set<String> modIds,
            Map<String, List<String>> mixinsByLoader, List<String> problems) {
        if (!content.containsKey("META-INF/mods.toml") || !content.containsKey("META-INF/MANIFEST.MF")) {
            problems.add(jar + ": missing META-INF/mods.toml or its manifest");
            return;
        }
        Matcher id = Pattern.compile("(?m)^\\[\\[mods]]\\s*(?:(?!\\[).*\\n)*?modId\\s*=\\s*\"([^\"]+)\"")
                .matcher(text(content, "META-INF/mods.toml"));
        while (id.find()) modIds.add(id.group(1));
        try {
            String configs = new java.util.jar.Manifest(new ByteArrayInputStream(content.get("META-INF/MANIFEST.MF")))
                    .getMainAttributes().getValue("MixinConfigs");
            mixinsByLoader.put("forge", configs == null ? List.of() : List.of(configs.split(",")));
        } catch (IOException e) {
            problems.add(jar + ": its manifest does not parse: " + e.getMessage());
        }
    }

    private static void checkNeoForge(String jar, String toml, Set<String> files, Set<String> modIds,
            Map<String, List<String>> mixins, List<String> problems) {
        String table = "";
        List<String> configs = new ArrayList<>();
        for (String line : toml.split("\n")) {
            Matcher t = TOML_TABLE.matcher(line);
            if (t.matches()) {
                table = t.group(1);
                continue;
            }
            Matcher kv = TOML_STRING.matcher(line);
            if (!kv.matches()) continue;
            if (table.equals("mods") && kv.group(1).equals("modId")) modIds.add(kv.group(2));
            if (table.equals("mixins") && kv.group(1).equals("config")) configs.add(kv.group(2));
        }
        if (!toml.contains("[[mods]]")) problems.add(jar + ": neoforge.mods.toml declares no [[mods]]");
        mixins.put("neoforge", configs);
    }

    private static void checkJarJar(String jar, Map<String, byte[]> content, Set<String> files,
            List<String> problems) {
        try {
            Object parsed = Json.parse(text(content, "META-INF/jarjar/metadata.json"));
            for (Object j : parsed instanceof Map<?, ?> m && m.get("jars") instanceof List<?> l ? l : List.of()) {
                String path = j instanceof Map<?, ?> map ? String.valueOf(map.get("path")) : "?";
                if (!files.contains(path)) {
                    problems.add(jar + ": JarJar metadata references missing nested JAR " + path);
                }
            }
        } catch (RuntimeException e) {
            problems.add(jar + ": META-INF/jarjar/metadata.json does not parse: " + e.getMessage());
        }
    }

    private static final Pattern LIBRARY_LINE =
            Pattern.compile("^([0-9a-f]{64}) (\\d+) ([A-Za-z0-9][A-Za-z0-9._+-]{0,127}\\.jar) ([a-z]+(,[a-z]+)*)$");

    /** R4-S1: the integrity manifest names exactly the nested JARs, with their real lengths and SHA-256. */
    private static void checkLibraryManifest(String jar, Map<String, byte[]> content, List<String> nested,
            String manifest, List<String> problems) {
        byte[] bytes = content.get(manifest);
        if (bytes == null) {
            problems.add(jar + ": missing library manifest " + manifest);
            return;
        }
        Map<String, String> listed = new LinkedHashMap<>();
        for (String line : new String(bytes, StandardCharsets.UTF_8).split("\n")) {
            if (line.isBlank() || line.startsWith("#")) continue;
            Matcher m = LIBRARY_LINE.matcher(line.strip());
            if (!m.matches() || m.group(3).contains("..")) {
                problems.add(jar + ": malformed library manifest line: " + line);
                continue;
            }
            String path = "META-INF/jars/" + m.group(3);
            if (listed.put(path, m.group(1) + " " + m.group(2)) != null) {
                problems.add(jar + ": library manifest lists " + m.group(3) + " twice");
            }
        }
        for (String n : nested) {
            if (!listed.containsKey(n)) problems.add(jar + ": nested " + n + " is not in the library manifest");
        }
        listed.forEach((path, expected) -> {
            byte[] lib = content.get(path);
            if (lib == null) {
                problems.add(jar + ": library manifest lists " + path + ", which is not nested");
                return;
            }
            String actual = sha256(lib) + " " + lib.length;
            if (!actual.equals(expected)) {
                problems.add(jar + ": library manifest digest or length mismatch for " + path + " (manifest "
                        + expected + ", actual " + actual + ")");
            }
        });
    }

    private static String sha256(byte[] bytes) {
        try {
            return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void checkPaper(String jar, String yml, Set<String> files, JarContract c, List<String> problems) {
        Map<String, String> keys = new HashMap<>();
        for (String line : yml.split("\n")) {
            Matcher m = Pattern.compile("^([a-z-]+):\\s*'?([^'#]*?)'?\\s*$").matcher(line);
            if (m.matches()) keys.put(m.group(1), m.group(2));
        }
        for (String key : List.of("main", "loader", "bootstrapper")) {
            String type = keys.get(key);
            if (type != null && !files.contains(classEntry(type))) {
                problems.add(jar + ": paper-plugin.yml " + key + " class " + type + " is missing");
            }
        }
        if (c.paperMain != null && !c.paperMain.equals(keys.get("main"))) {
            problems.add(jar + ": paper-plugin.yml main is " + keys.get("main") + ", expected " + c.paperMain);
        }
        if (c.paperLoader != null && !c.paperLoader.equals(keys.get("loader"))) {
            problems.add(jar + ": paper-plugin.yml loader is " + keys.get("loader") + ", expected " + c.paperLoader);
        }
    }

    private static void checkMixinConfig(String jar, String config, String json, Set<String> files,
            boolean noClientMixins, List<String> problems) {
        Object parsed;
        try {
            parsed = Json.parse(json);
        } catch (RuntimeException e) {
            problems.add(jar + ": " + config + " does not parse: " + e.getMessage());
            return;
        }
        if (!(parsed instanceof Map<?, ?> map) || !(map.get("package") instanceof String pkg)) {
            problems.add(jar + ": " + config + " has no package");
            return;
        }
        if (map.get("plugin") instanceof String plugin && !files.contains(classEntry(plugin))) {
            problems.add(jar + ": " + config + " plugin " + plugin + " is missing");
        }
        for (String side : List.of("mixins", "client", "server")) {
            if (!(map.get(side) instanceof List<?> list)) continue;
            if (side.equals("client") && noClientMixins && !list.isEmpty()) {
                problems.add(jar + ": " + config + " declares client Mixins in a server artifact");
            }
            for (Object mixin : list) {
                String type = pkg + "." + mixin;
                if (!files.contains(classEntry(type))) {
                    problems.add(jar + ": " + config + " declares missing Mixin class " + type);
                }
            }
        }
    }

    // ---- helpers ----

    private static Map<String, String> forbiddenEntries(List<Map.Entry<String, Path>> dirs) {
        Map<String, String> out = new HashMap<>();
        dirs.forEach(d -> {
            String label = d.getKey();
            Path dir = d.getValue();
            if (!Files.isDirectory(dir)) return;
            try (Stream<Path> walk = Files.walk(dir)) {
                walk.filter(Files::isRegularFile).map(f -> dir.relativize(f).toString().replace('\\', '/'))
                        .filter(e -> e.endsWith(".class") || e.endsWith(".mixins.json"))
                        .forEach(e -> out.putIfAbsent(e, label));
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        return out;
    }

    static String classEntry(String type) {
        return type.replace('.', '/') + ".class";
    }

    private static String text(Map<String, byte[]> content, String entry) {
        return new String(content.get(entry), StandardCharsets.UTF_8);
    }

    /** Entry contents by name (the last one wins for a duplicate name; duplicates are found separately). */
    static Map<String, byte[]> read(byte[] jar) throws IOException {
        Map<String, byte[]> out = new LinkedHashMap<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(jar))) {
            for (ZipEntry e; (e = in.getNextEntry()) != null; ) {
                out.put(e.getName(), in.readAllBytes());
            }
        }
        return out;
    }

    /** Every name in the central directory, duplicates included (java.util.zip hides them). */
    static List<String> centralDirectoryNames(byte[] zip) {
        ByteBuffer b = ByteBuffer.wrap(zip).order(ByteOrder.LITTLE_ENDIAN);
        int eocd = -1;
        for (int i = zip.length - 22; i >= Math.max(0, zip.length - 22 - 65_535); i--) {
            if (b.getInt(i) == 0x06054b50) {
                eocd = i;
                break;
            }
        }
        if (eocd < 0) throw new IllegalStateException("no end of central directory");
        int count = Short.toUnsignedInt(b.getShort(eocd + 10));
        int offset = b.getInt(eocd + 16);
        List<String> names = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            if (b.getInt(offset) != 0x02014b50) throw new IllegalStateException("bad central directory");
            int nameLength = Short.toUnsignedInt(b.getShort(offset + 28));
            int extra = Short.toUnsignedInt(b.getShort(offset + 30));
            int comment = Short.toUnsignedInt(b.getShort(offset + 32));
            names.add(new String(zip, offset + 46, nameLength, StandardCharsets.UTF_8));
            offset += 46 + nameLength + extra + comment;
        }
        return names;
    }

    /** Minimal JSON reader (objects, arrays, strings, numbers, literals) for descriptors and Mixin configurations. */
    static final class Json {
        private final String s;
        private int i;

        private Json(String s) {
            this.s = s;
        }

        static Object parse(String text) {
            Json json = new Json(text);
            Object value = json.value();
            json.space();
            if (json.i != text.length()) throw json.error("trailing content");
            return value;
        }

        private Object value() {
            space();
            if (i >= s.length()) throw error("unexpected end");
            char c = s.charAt(i);
            if (c == '{') {
                i++;
                Map<String, Object> map = new LinkedHashMap<>();
                space();
                if (peek('}')) return map;
                do {
                    space();
                    String key = string();
                    space();
                    expect(':');
                    map.put(key, value());
                    space();
                } while (peek(','));
                expect('}');
                return map;
            }
            if (c == '[') {
                i++;
                List<Object> list = new ArrayList<>();
                space();
                if (peek(']')) return list;
                do {
                    list.add(value());
                    space();
                } while (peek(','));
                expect(']');
                return list;
            }
            if (c == '"') return string();
            int start = i;
            while (i < s.length() && "{}[],: \t\r\n".indexOf(s.charAt(i)) < 0) i++;
            String literal = s.substring(start, i);
            return switch (literal) {
                case "true" -> Boolean.TRUE;
                case "false" -> Boolean.FALSE;
                case "null" -> null;
                default -> {
                    if (!literal.matches("-?\\d+(\\.\\d+)?([eE][+-]?\\d+)?")) throw error("bad literal " + literal);
                    yield literal;
                }
            };
        }

        private String string() {
            expect('"');
            StringBuilder out = new StringBuilder();
            while (i < s.length() && s.charAt(i) != '"') {
                char c = s.charAt(i++);
                if (c == '\\') {
                    char e = s.charAt(i++);
                    switch (e) {
                        case 'n' -> out.append('\n');
                        case 't' -> out.append('\t');
                        case 'r' -> out.append('\r');
                        case 'b' -> out.append('\b');
                        case 'f' -> out.append('\f');
                        case 'u' -> {
                            out.append((char) Integer.parseInt(s.substring(i, i + 4), 16));
                            i += 4;
                        }
                        default -> out.append(e);
                    }
                } else {
                    out.append(c);
                }
            }
            expect('"');
            return out.toString();
        }

        private void space() {
            while (i < s.length() && Character.isWhitespace(s.charAt(i))) i++;
        }

        private boolean peek(char c) {
            if (i < s.length() && s.charAt(i) == c) {
                i++;
                return true;
            }
            return false;
        }

        private void expect(char c) {
            if (!peek(c)) throw error("expected '" + c + "'");
        }

        private RuntimeException error(String message) {
            return new IllegalArgumentException(message + " at " + i);
        }
    }
}
