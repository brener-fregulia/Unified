package unified.uspike.client.mixinplugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import unified.uspike.shared.MixinCheck;

/**
 * Config plugin of every universal-client Mixin configuration (shared, Fabric-only, NeoForge-only). It records which
 * configurations the running loader loaded, the targets it accepted, every applied Mixin and the call sites of each
 * injector (MDA1b method); it never changes what is applied.
 */
public final class ClientMixinPlugin implements IMixinConfigPlugin {
    public static final String STATE_KEY = "unified_uspike.mixinState";
    public static final String FABRIC_PACKAGE = "unified.uspike.client.fabric.mixin";
    public static final String NEOFORGE_PACKAGE = "unified.uspike.client.neoforge.mixin";

    private String mixinPackage = "";

    private static Set<String> set(String name) {
        return MixinCheck.state(STATE_KEY).computeIfAbsent(name, k -> ConcurrentHashMap.newKeySet());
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

    static List<String> injectorHandlers(ClassNode mixin) {
        List<String> handlers = new ArrayList<>();
        for (MethodNode method : mixin.methods) {
            if (method.visibleAnnotations == null) {
                continue;
            }
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (annotation.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/")) {
                    handlers.add(method.name);
                }
            }
        }
        return handlers;
    }

    static int callSites(ClassNode target, String handler) {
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
