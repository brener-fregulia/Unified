package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import java.util.Collection;
import net.minecraft.client.gui.components.debug.DebugGroup;
import net.minecraft.client.gui.components.debug.DebugGroupContents;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.debug.DebugTint;

/**
 * Enhanced Debug's tags in vanilla's own 26.4 F3 displayer (the overlay's anonymous {@code DebugScreenDisplayer},
 * enhanced-debug-v1.md §4.1, MV2.2 adapter): lines, fact names and fact values an entry adds are tagged with the color
 * of the entry being displayed, if any; custom renderers are untouched. The displayer object is never replaced, so
 * mods that extend it (Sodium) still receive vanilla's instance.
 */
@Mixin(targets = "net.minecraft.client.gui.components.DebugScreenOverlay$1")
abstract class DebugDisplayerEraMixin {
    @Inject(method = "addPriorityLine", at = @At("HEAD"))
    private void qolUnified$priorityLine(String line, CallbackInfo ci) {
        DebugTint.tagCurrent(line);
    }

    @Inject(method = "addToGroup(Lnet/minecraft/client/gui/components/debug/DebugGroup;Ljava/util/Collection;)V",
            at = @At("HEAD"))
    private void qolUnified$groupLines(DebugGroup group, Collection<String> lines, CallbackInfo ci) {
        DebugTint.tagCurrentAll(lines);
    }

    @Inject(method = "addToGroup(Lnet/minecraft/client/gui/components/debug/DebugGroup;Ljava/lang/String;)V",
            at = @At("HEAD"))
    private void qolUnified$groupLine(DebugGroup group, String line, CallbackInfo ci) {
        DebugTint.tagCurrent(line);
    }

    @WrapOperation(method = "addFactToGroup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/debug/DebugGroupContents;addFact(Ljava/lang/String;Lnet/minecraft/network/chat/Component;)V"))
    private void qolUnified$fact(DebugGroupContents contents, String name, Component value, Operation<Void> original) {
        DebugTint.tagCurrent(name);
        DebugTint.tagCurrent(value);
        original.call(contents, name, value);
    }
}
