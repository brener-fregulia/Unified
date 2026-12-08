package unified.mlspike.mixinplugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/**
 * Records, per Mixin configuration, the targets Mixin accepted, every Mixin actually applied and, for each injector
 * handler, how many call sites to it exist in the transformed target class, so the spike can verify at run time
 * that each declared Mixin was applied <em>and</em> injected (MDA1b). "Applied" alone is not enough: with
 * {@code require = 0} an injector whose method or injection point is missing is applied with zero call sites. It never changes what is applied, except that
 * the self-test configuration is skipped unless -Dunified_mlspike.mixinSelfTest=true.
 *
 * <p>State lives in a JDK map stored in the system properties: Mixin may load this plugin in a different class
 * loader from the mod code that reads it (loader-dependent), and JDK types are shared by all of them.
 */
public final class SpikeMixinPlugin implements IMixinConfigPlugin {
    public static final String STATE_KEY = "unified_mlspike.mixinState";
    private static final String SELF_TEST_PACKAGE = "unified.mlspike.selftest";

    private String mixinPackage = "";

    @SuppressWarnings("unchecked")
    public static Map<String, Set<String>> state() {
        synchronized (System.getProperties()) {
            Object existing = System.getProperties().get(STATE_KEY);
            if (existing == null) {
                existing = new ConcurrentHashMap<String, Set<String>>();
                System.getProperties().put(STATE_KEY, existing);
            }
            return (Map<String, Set<String>>) existing;
        }
    }

    private static Set<String> set(String name) {
        return state().computeIfAbsent(name, k -> ConcurrentHashMap.newKeySet());
    }

    @Override
    public void onLoad(String mixinPackage) {
        this.mixinPackage = mixinPackage;
        set("configs").add(mixinPackage);
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (mixinClassName.startsWith(SELF_TEST_PACKAGE + ".")) {
            return Boolean.getBoolean("unified_mlspike.mixinSelfTest");
        }
        return true;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
        set("targets:" + mixinPackage).addAll(myTargets);
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        set("applied").add(mixinClassName + " -> " + targetClassName);
        for (String handler : injectorHandlers(mixinInfo.getClassNode(0))) {
            set("injections").add(mixinClassName + "#" + handler + "=" + callSites(targetClass, handler));
        }
    }

    /** Names of the mixin's methods annotated with an injector annotation (@Inject, @Redirect, @ModifyArg, ...). */
    private static List<String> injectorHandlers(ClassNode mixin) {
        List<String> handlers = new ArrayList<>();
        for (MethodNode method : mixin.methods) {
            if (method.visibleAnnotations == null) continue;
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (annotation.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/")
                        || annotation.desc.startsWith("Lcom/llamalad7/mixinextras/injector/")) {
                    handlers.add(method.name);
                }
            }
        }
        return handlers;
    }

    /** Call sites in the target class that invoke the merged handler (Mixin renames it to handler$...$name). */
    private static int callSites(ClassNode target, String handler) {
        int count = 0;
        for (MethodNode method : target.methods) {
            for (AbstractInsnNode insn : method.instructions) {
                if (insn instanceof MethodInsnNode call && call.owner.equals(target.name)
                        && (call.name.equals(handler) || call.name.endsWith("$" + handler))) {
                    count++;
                }
            }
        }
        return count;
    }
}
