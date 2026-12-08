package unified.uspike.server.mixinplugin;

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
import unified.uspike.server.ServerCore;
import unified.uspike.shared.MixinCheck;

/** Records loaded configurations, targets, applied Mixins and injector call sites (as ClientMixinPlugin). */
public final class ServerMixinPlugin implements IMixinConfigPlugin {
    private String mixinPackage = "";

    private static Set<String> set(String name) {
        return MixinCheck.state(ServerCore.MIXIN_STATE_KEY).computeIfAbsent(name, k -> ConcurrentHashMap.newKeySet());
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
        for (MethodNode method : mixinInfo.getClassNode(0).methods) {
            if (method.visibleAnnotations == null) {
                continue;
            }
            for (AnnotationNode annotation : method.visibleAnnotations) {
                if (annotation.desc.startsWith("Lorg/spongepowered/asm/mixin/injection/")) {
                    set("injections").add(mixinClassName + "#" + method.name + "=" + callSites(targetClass, method.name));
                }
            }
        }
    }

    private static int callSites(ClassNode target, String handler) {
        int count = 0;
        List<MethodNode> methods = new ArrayList<>(target.methods);
        for (MethodNode method : methods) {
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
