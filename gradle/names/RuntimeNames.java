import java.io.IOException;
import java.lang.classfile.ClassFile;
import java.lang.classfile.Instruction;
import java.lang.classfile.instruction.ConstantInstruction;
import java.lang.classfile.instruction.InvokeInstruction;
import java.lang.constant.ClassDesc;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * BL-SA1: checks the private game fields the companion looks up by name, on a target whose installed Fabric game has
 * other names than the build. Every call of {@code VanillaStorage.field(owner, name, fabricName, type)} in the compiled
 * classes must name a field that the mappings list in exactly that class, with exactly that type and both names.
 * No other lookup by name is allowed in the classes: the build renames classes and members, never text.
 *
 * <p>{@code java RuntimeNames.java --mappings <tiny v2: official, intermediary, named> --classes <dir>...}
 */
public final class RuntimeNames {
    private static final String STORAGE = "unified/server/common/shulker/VanillaStorage";
    private static final Set<String> BY_NAME = Set.of("java/lang/Class.forName", "java/lang/Class.getField",
            "java/lang/Class.getDeclaredField", "java/lang/Class.getMethod", "java/lang/Class.getDeclaredMethod",
            "java/lang/invoke/MethodHandles$Lookup.findVarHandle", "java/lang/invoke/MethodHandles$Lookup.findStaticVarHandle",
            "java/lang/invoke/MethodHandles$Lookup.findGetter", "java/lang/invoke/MethodHandles$Lookup.findSetter",
            "java/lang/invoke/MethodHandles$Lookup.findStaticGetter", "java/lang/invoke/MethodHandles$Lookup.findStaticSetter",
            "java/lang/invoke/MethodHandles$Lookup.findVirtual", "java/lang/invoke/MethodHandles$Lookup.findStatic",
            "java/lang/invoke/MethodHandles$Lookup.findSpecial", "java/lang/invoke/MethodHandles$Lookup.findClass");

    private RuntimeNames() {}

    public static void main(String[] args) throws IOException {
        Path mappings = null;
        List<Path> classes = new ArrayList<>();
        for (int i = 0; i < args.length; i += 2) {
            switch (args[i]) {
                case "--mappings" -> mappings = Path.of(args[i + 1]);
                case "--classes" -> classes.add(Path.of(args[i + 1]));
                default -> throw new IllegalArgumentException(args[i]);
            }
        }
        List<String> checked = new ArrayList<>();
        List<String> problems = check(Files.readAllLines(mappings), classes, checked);
        problems.forEach(problem -> System.err.println("runtime names: " + problem));
        if (!problems.isEmpty()) System.exit(1);
        System.out.println("runtime names: " + checked.size() + " fields agree with the mappings");
    }

    /** Fields by "owner name", both as the build names them: {Fabric's name, descriptor}. */
    static Map<String, String[]> fields(List<String> tiny) {
        if (!tiny.getFirst().equals("tiny\t2\t0\tofficial\tintermediary\tnamed")) {
            throw new IllegalArgumentException("unexpected mappings header: " + tiny.getFirst());
        }
        Map<String, String> classes = new HashMap<>();
        for (String line : tiny) {
            String[] part = line.split("\t", -1);
            if (part[0].equals("c")) classes.put(part[1], part[3]);
        }
        Map<String, String[]> fields = new HashMap<>();
        String owner = null;
        for (String line : tiny) {
            String[] part = line.split("\t", -1);
            if (part[0].equals("c")) {
                owner = part[3];
            } else if (part.length == 6 && part[0].isEmpty() && part[1].equals("f")) {
                String type = Pattern.compile("L([^;]+);").matcher(part[2])
                        .replaceAll(m -> "L" + classes.getOrDefault(m.group(1), m.group(1)).replace("$", "\\$") + ";");
                fields.put(owner + " " + part[5], new String[] {part[4], type});
            }
        }
        return fields;
    }

    static List<String> check(List<String> tiny, List<Path> classes, List<String> checked) throws IOException {
        Map<String, String[]> fields = fields(tiny);
        List<String> problems = new ArrayList<>();
        for (Path root : classes) {
            try (var files = Files.walk(root)) {
                for (Path file : files.filter(f -> f.toString().endsWith(".class")).sorted().toList()) {
                    var model = ClassFile.of().parse(file);
                    String self = model.thisClass().asInternalName();
                    for (var method : model.methods()) {
                        boolean lookup = self.equals(STORAGE) && method.methodName().equalsString("field");
                        List<Instruction> code = method.code().map(c -> c.elementStream()
                                .filter(Instruction.class::isInstance).map(Instruction.class::cast).toList()).orElse(List.of());
                        for (int i = 0; i < code.size(); i++) {
                            if (!(code.get(i) instanceof InvokeInstruction call)) continue;
                            String target = call.owner().asInternalName() + "." + call.name().stringValue();
                            if (BY_NAME.contains(target) && !lookup) {
                                problems.add(self + "." + method.methodName() + " looks up a name with " + target);
                            } else if (target.equals(STORAGE + ".field")) {
                                String problem = lookup(code, i, fields, checked);
                                if (problem != null) problems.add(self + ": " + problem);
                            }
                        }
                    }
                }
            }
        }
        if (checked.isEmpty() && problems.isEmpty()) problems.add("no lookup found in " + classes);
        return problems;
    }

    /** One call, whose four arguments must be constants; the problem, or null. */
    private static String lookup(List<Instruction> code, int call, Map<String, String[]> fields, List<String> checked) {
        Object[] constants = new Object[4];
        for (int i = 0; i < 4; i++) {
            if (call < 4 || !(code.get(call - 4 + i) instanceof ConstantInstruction constant)) return "a lookup without constant arguments";
            constants[i] = constant.constantValue();
        }
        if (!(constants[0] instanceof ClassDesc owner && constants[1] instanceof String name
                && constants[2] instanceof String fabricName && constants[3] instanceof ClassDesc type)) {
            return "a lookup with unexpected arguments";
        }
        String descriptor = owner.descriptorString();
        String where = descriptor.substring(1, descriptor.length() - 1) + " " + name;
        String[] field = fields.get(where);
        if (field == null) return where + " is not a field of that class";
        if (!field[1].equals(type.descriptorString())) return where + " has the type " + field[1] + ", not " + type.descriptorString();
        if (!field[0].equals(fabricName)) return where + " is " + field[0] + " on Fabric, not " + fabricName;
        checked.add(where);
        return null;
    }
}
