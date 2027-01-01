import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.tools.ToolProvider;

/** Tests of {@link RuntimeNames}: {@code java RuntimeNamesTest.java} compiles both files and exits with 1 on a failure. */
public final class RuntimeNamesTest {
    private static final List<String> TINY = List.of("tiny\t2\t0\tofficial\tintermediary\tnamed",
            "c\ta\tnet/class_1\tgame/Box", "\tf\tLb;\tx\tfield_1\titems", "\tm\t()V\ty\tmethod_1\titems",
            "c\tb\tnet/class_2\tgame/Stacks", "c\tc\tnet/class_3\tgame/Child");
    private static int failed;

    private RuntimeNamesTest() {}

    public static void main(String[] args) throws Exception {
        expect("the right owner, names and type", null, "Object A = field(game.Box.class, \"items\", \"field_1\", game.Stacks.class);");
        expect("another Fabric name", "is field_1 on Fabric, not field_2", "Object A = field(game.Box.class, \"items\", \"field_2\", game.Stacks.class);");
        expect("a field of the superclass", "is not a field of that class", "Object A = field(game.Child.class, \"items\", \"field_1\", game.Stacks.class);");
        expect("a name that does not exist", "is not a field of that class", "Object A = field(game.Box.class, \"stacks\", \"field_1\", game.Stacks.class);");
        expect("another type", "has the type Lgame/Stacks;", "Object A = field(game.Box.class, \"items\", \"field_1\", game.Box.class);");
        expect("a name that is not constant", "without constant arguments", "Object A = field(game.Box.class, System.lineSeparator(), \"field_1\", game.Stacks.class);");
        expect("no lookup at all", "no lookup found", "");
        expect("a lookup by name elsewhere", "looks up a name with java/lang/Class.getDeclaredField",
                "Object A = field(game.Box.class, \"items\", \"field_1\", game.Stacks.class);\n"
                        + "static Object other() throws Exception { return game.Box.class.getDeclaredField(\"items\"); }");
        System.out.println(failed == 0 ? "RuntimeNamesTest: all passed" : "RuntimeNamesTest: " + failed + " failed");
        if (failed != 0) System.exit(1);
    }

    private static void expect(String name, String problem, String body) throws Exception {
        Path dir = Files.createTempDirectory("runtime-names");
        try {
            List<String> sources = new ArrayList<>(List.of("-d", dir.resolve("out").toString()));
            for (String[] source : new String[][] {{"game/Box", "package game; public class Box { Stacks items; }"},
                {"game/Child", "package game; public class Child extends Box {}"}, {"game/Stacks", "package game; public class Stacks {}"},
                {"unified/server/common/shulker/VanillaStorage", "package unified.server.common.shulker; class VanillaStorage {\n"
                        + "static Object field(Class<?> owner, String name, String fabricName, Class<?> type) { return null; }\nstatic " + (body.isEmpty() ? "{}" : body) + "\n}"}}) {
                Path file = dir.resolve("src/" + source[0] + ".java");
                Files.createDirectories(file.getParent());
                sources.add(Files.writeString(file, source[1]).toString());
            }
            if (ToolProvider.getSystemJavaCompiler().run(null, null, null, sources.toArray(String[]::new)) != 0) throw new AssertionError(name);
            List<String> problems = RuntimeNames.check(TINY, List.of(dir.resolve("out")), new ArrayList<>());
            boolean ok = problem == null ? problems.isEmpty() : problems.size() == 1 && problems.getFirst().contains(problem);
            System.out.println((ok ? "ok   " : "FAIL ") + name + (ok ? "" : ": " + problems));
            if (!ok) failed++;
        } finally {
            try (var files = Files.walk(dir)) {
                for (Path file : files.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(file);
            }
        }
    }
}
