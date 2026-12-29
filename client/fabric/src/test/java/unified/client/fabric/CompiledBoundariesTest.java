package unified.client.fabric;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.spi.ToolProvider;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import unified.client.ClientBootstrap;

/**
 * The client's boundaries in its <em>compiled</em> classes (Q-TR1-2 [Approved 2026-12-23, PO]), read with the JDK's own
 * {@code jdeps}. {@link ComponentBoundariesTest} reads source text and cannot see a type reached only through
 * inference, a lambda or an inherited member; this one sees every class the bytecode names. It checks the classes of the
 * Minecraft target being built, so both targets are covered by their own builds. A name used only inside a string (a
 * Mixin configuration, reflection) stays outside both; {@code verifyDist} checks the packaged JARs.
 */
class CompiledBoundariesTest {
    private record Use(String from, String to) {
    }

    /** One use per line: {@code "   from   -> to   module or 'not found'"}. */
    private static final Pattern LINE = Pattern.compile("^\\s+(unified\\.\\S+)\\s+->\\s+(\\S+)\\s+\\S.*$");
    private static final Pattern FEATURE = Pattern.compile("unified\\.qol\\.feature\\.(\\w+)\\..*");
    private static List<Use> uses;

    @BeforeAll
    static void readClasses() throws Exception {
        Path classes = Path.of(ClientBootstrap.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        ToolProvider jdeps = ToolProvider.findFirst("jdeps").orElseThrow();
        StringWriter out = new StringWriter();
        StringWriter err = new StringWriter();
        int exit = jdeps.run(new PrintWriter(out), new PrintWriter(err), "-verbose:class", "-filter:none",
                classes.toString());
        assertEquals(0, exit, err::toString);
        uses = parse(out.toString());
    }

    private static List<Use> parse(String report) {
        return report.lines().map(LINE::matcher).filter(Matcher::matches).map(m -> new Use(m.group(1), m.group(2)))
                .toList();
    }

    private static boolean in(String name, String... packages) {
        for (String prefix : packages) {
            if (name.startsWith(prefix + ".")) return true;
        }
        return false;
    }

    /** Uses of {@code to} by {@code from}, as "from -> to". */
    private static final String VIEWERS = "unified.qol.viewer.";

    private static List<String> offending(List<String> from, String... to) {
        return uses.stream().filter(u -> in(u.from(), from.toArray(String[]::new)) && in(u.to(), to))
                .map(u -> u.from() + " -> " + u.to()).toList();
    }

    @Test
    void theReportIsReadAndCoversEveryComponent() {
        assertEquals(List.of(new Use("unified.a.B$1", "x.Y"), new Use("unified.a.B", "java.lang.Object")),
                parse("main -> java.base\n   unified.a.B$1     -> x.Y      not found\n"
                        + "   unified.a.B  -> java.lang.Object    java.base\n"));
        for (String component : List.of("unified.qol", "unified.optimizations", "unified.serversettings",
                "unified.settings", "unified.client")) {
            assertTrue(uses.stream().filter(u -> in(u.from(), component)).count() > 20, component);
        }
        // A use that exists is found, whichever package it reaches.
        assertTrue(!offending(List.of("unified.client.fabric"), "net.fabricmc").isEmpty());
    }

    @Test
    void componentsNeverUseEachOtherOrTheAdapter() {
        assertEquals(List.of(), offending(List.of("unified.qol"), "unified.optimizations", "unified.serversettings",
                "unified.client.fabric"));
        assertEquals(List.of(), offending(List.of("unified.optimizations"), "unified.qol", "unified.serversettings",
                "unified.client.fabric"));
        assertEquals(List.of(), offending(List.of("unified.serversettings"), "unified.optimizations",
                "unified.qol.feature", "unified.client.fabric"));
    }

    @Test
    void settingsAndBootstrapNeverUseComponentsOrLoaders() {
        List<String> shared = uses.stream().filter(u -> in(u.from(), "unified.settings", "unified.client")
                && !in(u.from(), "unified.client.fabric")
                && in(u.to(), "unified.qol", "unified.optimizations", "unified.serversettings", "unified.client.fabric",
                        "net.fabricmc", "net.neoforged")).map(Use::toString).toList();
        assertEquals(List.of(), shared);
    }

    /**
     * Optional mods: only their own entry point class (and its nested classes) may load their types, plus EraJei, the
     * version adapter only the JEI entry point calls (MV2.3).
     */
    @Test
    void optionalIntegrationsStayInTheirEntryPoint() {
        for (var rule : List.of(List.of("com.terraformersmc", "unified.client.fabric.UnifiedModMenu"),
                List.of("mezz.jei", VIEWERS + "UnifiedJeiPlugin"), List.of("me.shedaniel", VIEWERS + "UnifiedReiPlugin"),
                List.of("dev.emi", VIEWERS + "UnifiedEmiPlugin"))) {
            var users = new TreeSet<String>();
            uses.stream().filter(u -> in(u.to(), rule.get(0))).forEach(u -> users.add(u.from().replaceAll("\\$.*", "")));
            if (users.isEmpty() && getClass().getResource("/" + rule.get(1).replace('.', '/') + ".class") == null) {
                continue; // no JEI with the search API (1.21.2 to 1.21.10), or no official EMI: built without it
            }
            if (rule.get(1).endsWith("UnifiedJeiPlugin")) {
                assertTrue(users.remove(VIEWERS + "EraJei"));
                assertEquals(Set.of(rule.get(1)), uses.stream()
                        .filter(u -> u.to().equals(VIEWERS + "EraJei")).map(Use::from)
                        .collect(java.util.stream.Collectors.toSet()));
            }
            assertEquals(List.of(rule.get(1)), List.copyOf(users));
        }
    }

    /**
     * Feature isolation (AGENTS.md): shared needs go through the Core. The uses below exist, are read-only and move to
     * the Core when those features change next (Q-TR1-2); a new one, or one that went away, fails here.
     */
    @Test
    void featuresUseEachOtherOnlyWhereRecorded() {
        var found = new TreeSet<String>();
        for (Use use : uses) {
            Matcher from = FEATURE.matcher(use.from());
            Matcher to = FEATURE.matcher(use.to());
            if (from.matches() && to.matches() && !from.group(1).equals(to.group(1))) {
                found.add(from.group(1) + " -> " + use.to().replaceAll(".*\\.", ""));
            }
        }
        assertEquals(List.of("enhancedstats -> UnifiedSearchFeature", "targetinfo -> ShulkerContents",
                "targetinfo -> ShulkerPreviewSettings", "targetinfo -> ShulkerSlotDecorator",
                "targetinfo -> ShulkerSummary"), List.copyOf(found));
        assertEquals(List.of(), offending(List.of("unified.qol.core"), "unified.qol.feature"));
    }
}
