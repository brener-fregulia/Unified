package unified.server.paper.shulker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.InputStream;
import java.lang.classfile.ClassFile;
import java.lang.classfile.ClassModel;
import java.lang.classfile.constantpool.FieldRefEntry;
import java.lang.classfile.constantpool.InterfaceMethodRefEntry;
import java.lang.classfile.constantpool.MemberRefEntry;
import java.lang.classfile.constantpool.MethodRefEntry;
import java.lang.constant.ClassDesc;
import java.lang.constant.MethodTypeDesc;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import unified.server.common.shulker.ShulkerEngine;

/**
 * SA4 qualification, part 1 (docs/qa/sa4.md#qualifying-another-paper-build): every Minecraft, CraftBukkit and Paper
 * member that the shared engine (server/common, compiled against vanilla 26.3 by Loom) and this adapter reference
 * exists, with the same descriptor, in the Paper classes of the pinned development bundle. Those classes are
 * byte-identical to the runtime of the qualified build (checked when the build was qualified). A missing or changed
 * member would be a linkage error at run time; here it fails the build instead. The engine's private-field publication
 * primitives must resolve too.
 */
class LinkageAuditTest {
    private static final List<String> INTERNAL = List.of("net/minecraft/", "com/mojang/", "org/bukkit/craftbukkit/",
            "io/papermc/paper/");

    @Test
    void everyInternalMemberTheEngineAndAdapterUseExistsInTheQualifiedPaperClasses() throws Exception {
        List<Path> classes = new ArrayList<>();
        classes.addAll(classesOf(ShulkerEngine.class, "unified/server/common/shulker"));
        classes.addAll(classesOf(PaperShulkerAccess.class, "unified/server/paper/shulker"));
        assertTrue(classes.size() >= 10, "found the engine and adapter classes: " + classes);
        TreeSet<String> checked = new TreeSet<>();
        List<String> missing = new ArrayList<>();
        for (Path file : classes) {
            ClassModel model = ClassFile.of().parse(Files.readAllBytes(file));
            for (var entry : model.constantPool()) {
                if (!(entry instanceof MemberRefEntry ref)) continue;
                String owner = ref.owner().asInternalName();
                if (owner.startsWith("[") || INTERNAL.stream().noneMatch(owner::startsWith)) continue;
                String member = owner + "." + ref.name().stringValue() + ref.type().stringValue();
                if (!checked.add(member)) continue;
                boolean found = entry instanceof FieldRefEntry
                        ? field(owner, ref.name().stringValue(), ref.type().stringValue())
                        : method(owner, ref.name().stringValue(), ref.type().stringValue(),
                                entry instanceof InterfaceMethodRefEntry || entry instanceof MethodRefEntry);
                if (!found) missing.add(member);
            }
        }
        assertEquals(List.of(), missing, "members missing in the qualified Paper classes");
        assertTrue(checked.size() > 100, "audited " + checked.size() + " members");
    }

    @Test
    void theEnginesPublicationPrimitivesResolveOnPaper() {
        assertTrue(ShulkerEngine.storageAvailable(), "VanillaStorage's fields exist in Paper's patched classes");
    }

    private static List<Path> classesOf(Class<?> anchor, String pkg) throws IOException, URISyntaxException {
        Path root = Path.of(anchor.getProtectionDomain().getCodeSource().getLocation().toURI());
        if (Files.isDirectory(root)) {
            try (Stream<Path> files = Files.walk(root.resolve(pkg))) {
                return files.filter(f -> f.toString().endsWith(".class")).toList();
            }
        }
        // A JAR (Loom's server/common output): extract this package's classes.
        Path out = Files.createTempDirectory("linkage");
        try (var zip = new java.util.zip.ZipFile(root.toFile())) {
            List<Path> result = new ArrayList<>();
            for (var e : java.util.Collections.list(zip.entries())) {
                if (!e.getName().startsWith(pkg + "/") || !e.getName().endsWith(".class")) continue;
                Path target = out.resolve(e.getName().replace('/', '_'));
                try (InputStream in = zip.getInputStream(e)) {
                    Files.copy(in, target);
                }
                result.add(target);
            }
            return result;
        }
    }

    private static Class<?> load(String internal) {
        try {
            return Class.forName(internal.replace('/', '.'), false, LinkageAuditTest.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static Class<?> type(ClassDesc desc) {
        if (desc.isPrimitive()) {
            return switch (desc.descriptorString()) {
                case "Z" -> boolean.class;
                case "B" -> byte.class;
                case "C" -> char.class;
                case "S" -> short.class;
                case "I" -> int.class;
                case "J" -> long.class;
                case "F" -> float.class;
                case "D" -> double.class;
                default -> void.class;
            };
        }
        if (desc.isArray()) {
            Class<?> component = type(desc.componentType());
            return component == null ? null : component.arrayType();
        }
        String name = desc.descriptorString();
        return load(name.substring(1, name.length() - 1));
    }

    private static boolean field(String owner, String name, String descriptor) {
        Class<?> expected = type(ClassDesc.ofDescriptor(descriptor));
        for (Class<?> c : hierarchy(load(owner))) {
            for (Field f : c.getDeclaredFields()) {
                if (f.getName().equals(name) && f.getType() == expected) return true;
            }
        }
        return false;
    }

    private static boolean method(String owner, String name, String descriptor, boolean any) {
        MethodTypeDesc type = MethodTypeDesc.ofDescriptor(descriptor);
        Class<?> ret = type(type.returnType());
        List<Class<?>> params = type.parameterList().stream().<Class<?>>map(LinkageAuditTest::type).toList();
        for (Class<?> c : hierarchy(load(owner))) {
            if (name.equals("<init>")) {
                for (var k : c.getDeclaredConstructors()) {
                    if (List.of(k.getParameterTypes()).equals(params)) return true;
                }
                return false;
            }
            for (Method m : c.getDeclaredMethods()) {
                if (m.getName().equals(name) && m.getReturnType() == ret && List.of(m.getParameterTypes()).equals(params)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** The class, its superclasses and every interface they implement (resolution order is irrelevant here). */
    private static List<Class<?>> hierarchy(Class<?> start) {
        List<Class<?>> result = new ArrayList<>();
        if (start == null) return result;
        ArrayDeque<Class<?>> todo = new ArrayDeque<>(List.of(start));
        while (!todo.isEmpty()) {
            Class<?> c = todo.pop();
            if (result.contains(c)) continue;
            result.add(c);
            if (c.getSuperclass() != null) todo.add(c.getSuperclass());
            todo.addAll(List.of(c.getInterfaces()));
        }
        if (start.isInterface()) result.add(Object.class); // JVMS 5.4.3.4: interface method resolution includes Object
        return result;
    }
}
