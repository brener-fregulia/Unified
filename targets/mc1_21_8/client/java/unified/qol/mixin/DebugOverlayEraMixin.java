package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import net.minecraft.client.gui.components.DebugScreenOverlay;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.debug.DebugTint;
import unified.qol.feature.enhanceddebug.DebugScreens;

/**
 * Enhanced Debug in the F3 overlay before 1.21.9 (enhanced-debug-v1.md, legacy adapter): the text of both columns
 * passes through {@link DebugScreens}, which returns it unchanged while the feature is inactive.
 */
@Mixin(DebugScreenOverlay.class)
abstract class DebugOverlayEraMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void qolUnified$beginDebugFrame(CallbackInfo ci) {
        DebugTint.beginFrame();
    }

    @ModifyReturnValue(method = "getGameInformation", at = @At("RETURN"))
    private List<String> qolUnified$gameLines(List<String> lines) {
        return DebugScreens.game(lines);
    }

    @ModifyReturnValue(method = "getSystemInformation", at = @At("RETURN"))
    private List<String> qolUnified$systemLines(List<String> lines) {
        return DebugScreens.system(lines);
    }
}
