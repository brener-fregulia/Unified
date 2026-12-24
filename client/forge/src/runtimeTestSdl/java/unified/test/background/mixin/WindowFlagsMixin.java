package unified.test.background.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.test.background.BackgroundWindow;

/**
 * The Forge form of the test-only background-window Mixin (tests/background-window, where the rules are explained):
 * Forge creates the window in a static method of its own. Its injections are required too.
 */
@Mixin(targets = "com.mojang.blaze3d.platform.Window")
public abstract class WindowFlagsMixin {
    @Unique
    private static boolean unifiedTest$shownByGame;

    @ModifyArg(method = "createWindowStatic", index = 3, at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private static long unifiedTest$flags(long flags) {
        if (!BackgroundWindow.ENABLED) {
            return flags;
        }
        unifiedTest$shownByGame = (flags & BackgroundWindow.HIDDEN) == 0;
        return flags | BackgroundWindow.HIDDEN | BackgroundWindow.NOT_FOCUSABLE;
    }

    @Inject(method = "createWindowStatic", at = @At("RETURN"))
    private static void unifiedTest$created(CallbackInfoReturnable<Long> cir) {
        if (BackgroundWindow.ENABLED) {
            BackgroundWindow.prepare(cir.getReturnValueJ(), unifiedTest$shownByGame);
        }
    }
}
