package unified.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * Every Mixin of the client finds its class, methods, call sites, accessors and shadows in the Minecraft release this
 * build is for (MV2.3). Mixin targets are text, so the compiler accepts one that exists only in another release and the
 * game would stop at start; a loader that patches Minecraft may move one too, so each loader's module runs this against
 * its own Minecraft. This checks names and descriptors only; the game tests still prove that they work.
 */
class MixinTargetsTest {
    private final List<String> problems = new ArrayList<>();
    private final Map<String, Boolean> groups = new TreeMap<>();
    private int checked;

    @Test
    void everyMixinTargetExists() throws IOException {
        for (String config : System.getProperty("unified.mixinConfigs").split(",")) {
            try (InputStream in = open(config)) {
                var json = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                String pkg = json.get("package").getAsString().replace('.', '/') + "/";
                for (var name : json.getAsJsonArray("client")) {
                    mixin(read(pkg + name.getAsString().replace('.', '/')));
                }
            }
        }
        groups.forEach((group, found) -> {
            if (!found) problems.add(group);
        });
        assertEquals(List.of(), problems);
        assertTrue(checked > 120, "checked only " + checked);
    }

    private void mixin(ClassNode mixin) {
        AnnotationNode annotation = find(mixin.invisibleAnnotations, "/Mixin;");
        List<String> targets = new ArrayList<>();
        for (Object type : list(annotation, "value")) {
            targets.add(((Type) type).getInternalName());
        }
        for (Object name : list(annotation, "targets")) {
            targets.add(((String) name).replace('.', '/'));
        }
        for (String name : targets) {
            ClassNode target = read(name);
            if (target == null) {
                problem(mixin, "class " + name);
                continue;
            }
            for (var field : mixin.fields) {
                if (find(field.visibleAnnotations, "/Shadow;") != null) {
                    check(inherits(target, c -> c.fields.stream().anyMatch(f -> f.name.equals(field.name)
                            && f.desc.equals(field.desc))), mixin, "field " + field.name + " " + field.desc);
                }
            }
            for (MethodNode method : mixin.methods) {
                List<AnnotationNode> annotations = new ArrayList<>();
                if (method.visibleAnnotations != null) annotations.addAll(method.visibleAnnotations);
                if (method.invisibleAnnotations != null) annotations.addAll(method.invisibleAnnotations);
                for (AnnotationNode a : annotations) {
                    member(mixin, target, method, a);
                }
            }
        }
    }

    private void member(ClassNode mixin, ClassNode target, MethodNode method, AnnotationNode a) {
        if (a.desc.endsWith("/Shadow;")) {
            check(inherits(target, c -> c.methods.stream().anyMatch(m -> m.name.equals(method.name)
                    && m.desc.equals(method.desc))), mixin, "method " + method.name + method.desc);
        } else if (a.desc.endsWith("/Accessor;")) {
            String name = named(a, method);
            Type type = Type.getReturnType(method.desc);
            String desc = type == Type.VOID_TYPE ? Type.getArgumentTypes(method.desc)[0].getDescriptor() : type.getDescriptor();
            check(target.fields.stream().anyMatch(f -> f.name.equals(name) && f.desc.equals(desc)), mixin,
                    "accessor " + name + " " + desc);
        } else if (a.desc.endsWith("/Invoker;")) {
            String name = named(a, method);
            check(target.methods.stream().anyMatch(m -> m.name.equals(name) && (name.equals("<init>")
                    || m.desc.equals(method.desc))), mixin, "invoker " + name + method.desc);
        } else {
            List<Object> selectors = list(a, "method");
            if (selectors.isEmpty()) return;
            List<MethodNode> into = new ArrayList<>();
            for (Object selector : selectors) {
                into.addAll(target.methods.stream()
                        .filter(m -> matches((String) selector, target.name, m.name, m.desc)).toList());
            }
            check(!into.isEmpty(), mixin, method.name + ": method " + selectors);
            for (Object at : list(a, "at")) {
                String site = (String) value((AnnotationNode) at, "target");
                if (site != null && !into.isEmpty()) {
                    boolean found = into.stream().anyMatch(m -> calls(m, site));
                    AnnotationNode group = find(method.invisibleAnnotations, "/Group;");
                    if (group == null) {
                        check(found, mixin, method.name + ": call " + site);
                    } else { // alternatives: one of the group is enough
                        groups.merge(mixin.name.substring(mixin.name.lastIndexOf('/') + 1) + ": no call of group "
                                + value(group, "name"), found, Boolean::logicalOr);
                    }
                }
            }
        }
    }

    private static boolean calls(MethodNode method, String site) {
        for (AbstractInsnNode i : method.instructions) {
            if (i instanceof MethodInsnNode m && matches(site, m.owner, m.name, m.desc)
                    || i instanceof FieldInsnNode f && matches(site.replace(":", "("), f.owner, f.name, "(" + f.desc)
                    || i instanceof TypeInsnNode t && (site.equals(t.desc) || site.equals("L" + t.desc + ";"))) {
                return true;
            }
        }
        return false;
    }

    /** Mixin's text selector: {@code [Lowner;]name[descriptor]}. */
    private static boolean matches(String selector, String owner, String name, String desc) {
        String rest = selector;
        int paren = selector.indexOf('(');
        int end = selector.indexOf(';');
        if (selector.startsWith("L") && end > 0 && (paren < 0 || end < paren)) {
            if (!selector.substring(1, end).equals(owner)) return false;
            rest = selector.substring(end + 1);
            paren = rest.indexOf('(');
        }
        return paren < 0 ? sameName(rest, name)
                : sameName(rest.substring(0, paren), name) && rest.substring(paren).equals(desc);
    }

    /** NeoForge's development game is compiled on this machine, and each compiler numbers lambdas its own way. */
    private static boolean sameName(String selector, String name) {
        return selector.startsWith("lambda$") && name.startsWith("lambda$")
                ? selector.replaceFirst("\\d+$", "").equals(name.replaceFirst("\\d+$", "")) : selector.equals(name);
    }

    /** The named member, or Mixin's inference: the text after the prefix and get, set, is, call or invoke. */
    private static String named(AnnotationNode a, MethodNode method) {
        Object value = value(a, "value");
        if (value instanceof String name && !name.isEmpty()) {
            return name;
        }
        String name = method.name.substring(method.name.lastIndexOf('$') + 1)
                .replaceFirst("^(get|set|is|call|invoke)(?=[A-Z])", "");
        return Character.toLowerCase(name.charAt(0)) + name.substring(1);
    }

    private static boolean inherits(ClassNode node, java.util.function.Predicate<ClassNode> test) {
        for (ClassNode c = node; c != null; c = c.superName == null ? null : read(c.superName)) {
            if (test.test(c)) return true;
        }
        return false;
    }

    private void check(boolean found, ClassNode mixin, String what) {
        checked++;
        if (!found) problem(mixin, what);
    }

    private void problem(ClassNode mixin, String what) {
        problems.add(mixin.name.substring(mixin.name.lastIndexOf('/') + 1) + ": no " + what);
    }

    private static @Nullable AnnotationNode find(@Nullable List<AnnotationNode> annotations, String suffix) {
        return annotations == null ? null
                : annotations.stream().filter(a -> a.desc.endsWith(suffix)).findFirst().orElse(null);
    }

    private static @Nullable Object value(AnnotationNode a, String key) {
        for (int i = 0; a.values != null && i < a.values.size(); i += 2) {
            if (a.values.get(i).equals(key)) return a.values.get(i + 1);
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> list(AnnotationNode a, String key) {
        Object value = value(a, key);
        return value == null ? List.of() : value instanceof List<?> l ? (List<Object>) l : List.of(value);
    }

    private static @Nullable ClassNode read(String name) {
        try (InputStream in = open(name + ".class")) {
            if (in == null) return null;
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static InputStream open(String resource) {
        return MixinTargetsTest.class.getClassLoader().getResourceAsStream(resource);
    }
}
