package unified.qol.mixin;

import java.util.Collection;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.debug.DebugTint;

/**
 * Enhanced Debug's line tags in vanilla's own 1.21.10 F3 displayer (the overlay's anonymous {@code DebugScreenDisplayer},
 * enhanced-debug-v1.md §4.1): each line an entry adds is tagged with the color of the entry being displayed, if any.
 * The displayer object is never replaced, so mods that extend it (Sodium) still receive vanilla's instance.
 */
@Mixin(targets = "net.minecraft.client.gui.components.DebugScreenOverlay$1")
abstract class DebugDisplayerEraMixin {
    @Inject(method = "addPriorityLine", at = @At("HEAD"))
    private void qolUnified$priorityLine(String line, CallbackInfo ci) {
        DebugTint.tagCurrent(line);
    }

    @Inject(method = "addLine", at = @At("HEAD"))
    private void qolUnified$line(String line, CallbackInfo ci) {
        DebugTint.tagCurrent(line);
    }

    @Inject(method = "addToGroup(Lnet/minecraft/resources/ResourceLocation;Ljava/util/Collection;)V", at = @At("HEAD"))
    private void qolUnified$groupLines(ResourceLocation group, Collection<String> lines, CallbackInfo ci) {
        DebugTint.tagCurrentAll(lines);
    }

    @Inject(method = "addToGroup(Lnet/minecraft/resources/ResourceLocation;Ljava/lang/String;)V", at = @At("HEAD"))
    private void qolUnified$groupLine(ResourceLocation group, String line, CallbackInfo ci) {
        DebugTint.tagCurrent(line);
    }
}
