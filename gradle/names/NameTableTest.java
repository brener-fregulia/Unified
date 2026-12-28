import java.io.IOException;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.stream.Stream;
import javax.tools.ToolProvider;

/** Tests of {@link NameTable}: {@code java NameTableTest.java} compiles both files and exits with 1 on a failure. */
public final class NameTableTest {
    private static final String TABLE = """
            # comment
            type      game.draw.Extractor        game.draw.Graphics   # trailing comment
            call      game.draw.Extractor.text   drawString
            override  game.Widget.extract        render
            name      game.Mode.handleInput      handleClick
            """;
    private static final String HEAD = "package app;\nimport game.draw.Extractor;\n";
    private static int failed;

    private NameTableTest() {}

    interface Check {
        void run() throws Exception;
    }

    public static void main(String[] args) throws Exception {
        // Correctness
        test("types, calls, overrides and names change; everything else stays", () -> same(rewrite(HEAD + """
                class A extends game.Widget {
                    // Extractor.text and handleInput in a comment
                    private final Extractor field = null;
                    @Override public void extract(Extractor g, int x) {
                        super.extract(g, x);
                        g.text("Extractor text( handleInput extract", x);
                        this.field.text("a", 1);
                        text("own", 2);
                        new Label().text("other receiver", 3);
                        game.draw.Extractor q = g; q . text("b", 4);
                    }
                    void text(String s, int x) { new game.Mode().handleInput(x); }
                }
                class Label { void text(String s, int x) {} }
                """), "package app;\nimport game.draw.Graphics;\n" + """
                class A extends game.Widget {
                    // Extractor.text and handleInput in a comment
                    private final Graphics field = null;
                    @Override public void render(Graphics g, int x) {
                        super.render(g, x);
                        g.drawString("Extractor text( handleInput extract", x);
                        this.field.drawString("a", 1);
                        text("own", 2);
                        new Label().text("other receiver", 3);
                        game.draw.Graphics q = g; q . drawString("b", 4);
                    }
                    void text(String s, int x) { new game.Mode().handleClick(x); }
                }
                class Label { void text(String s, int x) {} }
                """));
        test("a variable that hides a mapped one is not mistaken for it", () -> {
            String out = rewrite(HEAD + """
                    class A extends game.Widget {
                        Extractor g;
                        public void extract(Extractor e, int x) { e.text("", 0); new game.Mode().handleInput(0); }
                        void other(Label g) { g.text("", 0); }
                        void later() { g.text("", 0); { Label g = null; g.text("", 0); } g.text("", 0); }
                        java.util.function.Consumer<Label> c = (Label g) -> g.text("", 0);
                    }
                    class Label { void text(String s, int x) {} }
                    """);
            check(count(out, "g.drawString(") == 2 && count(out, "g.text(") == 3, out);
        });
        test("a class of the same simple name from elsewhere stays", () -> {
            SortedMap<String, String> sources = new TreeMap<>();
            sources.put("app/A.java", USES);
            sources.put("app/B.java", "package app;\nimport other.Extractor;\nclass B { Extractor g; void f() { g.text(); } }\n");
            var out = rewrite(TABLE, sources);
            same(out.get("app/B.java"), sources.get("app/B.java"));
        });
        test("a method reference on a mapped variable and a static call", () -> {
            String out = rewrite(HEAD + "class A extends game.Widget { public void extract(Extractor g, int x) {"
                    + " Runnable r = g::text; Extractor.text(); new game.Mode().handleInput(0); } }");
            check(out.contains("g::drawString") && out.contains("Graphics.drawString()"), out);
        });

        // An event the target does not have
        String spread = """
                type game.Press own.Press
                spread game.Press.press key:int,mods:int
                spread game.Press.fire -
                """;
        test("an event parameter becomes its parts, and is built again for the body", () -> {
            String out = rewrite(spread, "package app;\nimport game.Press;\nclass A extends game.Pad {\n"
                    + "    public boolean press(Press e, boolean twice) { return twice || super.press(e, twice); }\n"
                    + "    public void fire(Press e) { e.key(); super.fire(e); }\n    void press() { press(); }\n}\n");
            check(out.contains("import own.Press;"), out);
            check(out.contains("public boolean press(int e$key, int e$mods) { own.Press e = own.Press.of(e$key, e$mods);"
                    + " boolean twice = false; return twice || super.press(e.key(), e.mods()); }"), out);
            check(out.contains("public void fire() { own.Press e = own.Press.of(); e.key(); super.fire(); }"), out);
            check(out.contains("void press() { press(); }"), out);
        });
        test("spread: another first parameter stays, an unclear call is refused", () -> {
            String use = "class A extends game.Pad { public void fire(Press e) { super.fire(e); }"
                    + " boolean press(Press e) { return super.press(e); } void press(int x) {} %s }";
            String out = rewrite(spread, "package app;\nimport game.Press;\n" + use.formatted(""));
            check(out.contains("void press(int x) {}"), out);
            fails("ambiguous", () -> rewrite(spread, "package app;\nimport game.Press;\n"
                    + use.formatted("void f(Object o) { press(o); }")));
        });

        // Ambiguity and collisions
        refused("ambiguous", HEAD + "class A { void extract(int x) {} }");
        refused("ambiguous", HEAD + "class A { void f(Object o) { new game.Widget().extract(o, 1); } }");
        refused("ambiguous", "package app;\nclass A { void handleInput(int x) {} }");
        refused("ambiguous", "package app;\nrecord A(int handleInput) {}");
        refused("already declares render", HEAD + "class A { void extract(Extractor g, int x) {} void render(Object o, int x) {} }");
        refused("Graphics is already used here", HEAD + "import other.Graphics;\nclass A { Extractor g; Graphics h; }");
        refused("a mapped class", HEAD + "class A { Extractor g; class Extractor {} }");
        refused("needs a version adapter", HEAD + "class A { Extractor g; String s = \"Lgame/draw/Extractor;text()V\"; }");
        refused("needs a version adapter", "package app;\n@interface Inject { String[] method(); }\n"
                + "class A { @Inject(method = {\"x\", \"extract(I)V\"}) void f() {} }");
        refused("does not parse", "package app;\nclass A { void }");

        // The table itself
        table("unknown rule", "rename a.B a.C");
        table("expected:", "type a.B");
        table("repeats", "type a.B a.C\ntype a.B a.D");
        table("another class already maps", "type a.B a.C\ntype a.D a.C");
        table("is mapped itself", "type a.B a.C\ntype a.C a.D");
        table("no change", "type a.B a.B");
        table("has no type rule", "call a.B.m n");
        table("has no type rule", "spread a.B.m x:int");
        table("expected name:type", "type a.B a.C\nspread a.B.m x");
        test("an unused rule is refused", () -> fails("no source uses it",
                () -> rewrite(TABLE + "type game.Unused game.Used\n", USES)));

        // Reproducibility and isolation
        test("the same input gives the same bytes, whatever the order", () -> {
            Path root = tree(USES, "package app;\nclass B {}\n");
            Path a = run(root, List.of("app/A.java", "app/B.java"));
            Path b = run(root, List.of("app/B.java", "app/A.java"));
            for (String f : List.of("app/A.java", "app/B.java")) same(Files.readString(a.resolve(f)), Files.readString(b.resolve(f)));
        });
        test("sources are read only and nothing is written after a failure", () -> {
            Path root = tree(USES, HEAD + "class B { String s = \"game.draw.Extractor\"; }");
            Path out = Files.createTempDirectory("names");
            fails("needs a version adapter", () -> NameTable.run(root.resolve("table"), root, list(root,
                    List.of("app/A.java", "app/B.java")), out, List.of(), List.of()));
            same(Files.readString(root.resolve("app/A.java")), USES);
            try (Stream<Path> written = Files.list(out)) {
                check(written.findAny().isEmpty(), "output after a failure");
            }
        });

        // The target's classes
        test("names are checked against the target", () -> {
            String widget = "package game; public class Widget { public void render(game.draw.Graphics g, int x) {} }";
            String mode = "package game; public class Mode { public void handleClick(int x) {} }";
            target(TABLE, null, widget, mode, "package game.draw; public class Graphics { public void drawString() {} }");
            target(TABLE, "has no method drawString", widget, mode, "package game.draw; public class Graphics {}");
            target(TABLE, "still has this method", widget, mode,
                    "package game.draw; public class Graphics { public void drawString() {} public void text() {} }");
            target(TABLE, "still has this class", widget, mode,
                    "package game.draw; public class Graphics { public void drawString() {} } class Extractor {}");
            target("type game.Old.Inner game.Widget.Inner", null, "package game; public class Widget { static class Inner {} }");
            target("type game.Old game.Missing", "the target has no class game.Missing", widget.replace("game.draw.Graphics g, ", ""));
        });

        System.out.println(failed == 0 ? "NameTableTest: passed" : "NameTableTest: " + failed + " failed");
        if (failed > 0) System.exit(1);
    }

    /** A source that uses every rule of {@link #TABLE}. */
    private static final String USES = HEAD + "class A extends game.Widget { public void extract(Extractor g, int x) {"
            + " g.text(\"\", x); new game.Mode().handleInput(x); } }\n";

    private static String rewrite(String source) throws IOException {
        return rewrite(TABLE, source);
    }

    private static String rewrite(String table, String source) throws IOException {
        SortedMap<String, String> sources = new TreeMap<>();
        sources.put("app/A.java", source);
        return rewrite(table, sources).get("app/A.java");
    }

    private static SortedMap<String, String> rewrite(String table, SortedMap<String, String> sources) throws IOException {
        Path root = Files.createTempDirectory("names");
        SortedMap<String, Path> files = new TreeMap<>();
        for (var e : sources.entrySet()) files.put(e.getKey(), write(root.resolve(e.getKey()), e.getValue()));
        return new NameTable(table.lines().toList()).apply(files);
    }

    private static void refused(String message, String source) {
        test("refused (" + message + "): " + source.lines().skip(1).findFirst().orElse(""),
                () -> fails(message, () -> rewrite(source)));
    }

    private static void table(String message, String table) {
        test("table refused: " + message, () -> fails(message, () -> new NameTable(table.lines().toList())));
    }

    private static Path tree(String a, String b) throws IOException {
        Path root = Files.createTempDirectory("names");
        write(root.resolve("app/A.java"), a);
        write(root.resolve("app/B.java"), b);
        write(root.resolve("table"), TABLE);
        return root;
    }

    private static Path list(Path root, List<String> files) throws IOException {
        return write(root.resolve("list"), String.join("\n", files) + "\n");
    }

    private static Path run(Path root, List<String> files) throws IOException {
        Path out = Files.createTempDirectory("names");
        NameTable.run(root.resolve("table"), root, list(root, files), out, List.of(), List.of());
        return out;
    }

    /** Checks a table against compiled classes; {@code message} null: every name must be fine. */
    private static void target(String table, String message, String... classes) throws IOException {
        Path root = Files.createTempDirectory("names");
        List<String> args = new ArrayList<>(List.of("-d", root.resolve("out").toString()));
        for (int i = 0; i < classes.length; i++) {
            String name = classes[i].replaceFirst("(?s).*?public class (\\w+).*", "$1");
            args.add(write(root.resolve("src" + i + "/" + name + ".java"), classes[i]).toString());
        }
        check(ToolProvider.getSystemJavaCompiler().run(null, null, null, args.toArray(String[]::new)) == 0, "test classes");
        NameTable names = new NameTable(table.lines().toList());
        try (var loader = new URLClassLoader(new URL[] {root.resolve("out").toUri().toURL()}, null)) {
            names.checkTarget(loader, java.util.Set.of("own.Press"));
        }
        check(message == null ? names.problems.isEmpty() : names.problems.stream().anyMatch(l -> l.contains(message)),
                String.valueOf(names.problems));
    }

    private static Path write(Path file, String text) throws IOException {
        Files.createDirectories(file.getParent());
        return Files.writeString(file, text);
    }

    private static int count(String text, String part) {
        return text.split(java.util.regex.Pattern.quote(part), -1).length - 1;
    }

    private static void fails(String message, Check check) throws Exception {
        try {
            check.run();
        } catch (NameTable.Failure e) {
            check(e.getMessage().contains(message), "expected \"" + message + "\", got: " + e.getMessage());
            return;
        }
        throw new AssertionError("not refused: " + message);
    }

    private static void same(String actual, String expected) {
        check(actual.equals(expected), "expected:\n" + expected + "\ngot:\n" + actual);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private static void test(String name, Check check) {
        try {
            check.run();
        } catch (Throwable e) {
            failed++;
            System.err.println("FAILED " + name + "\n  " + e);
        }
    }
}
