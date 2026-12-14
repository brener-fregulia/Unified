package unified.test.background.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.test.background.BackgroundWindow;

/**
 * Creates automated test windows so the window manager never activates them: the PO's foreground window keeps the
 * keyboard. The window is created hidden and not focusable; {@link BackgroundWindow} then marks it "do not activate
 * on map" and shows it if the game had not asked for a hidden window. Test input does not need focus: Fabric's client
 * game tests feed the game's own input handlers and drop real input. {@code -Dunified.test.visible=true} (the
 * runner's {@code --visible} debugging mode) leaves everything alone. The injections are required: a target whose
 * window creation changed fails at startup instead of silently stealing focus.
 */
@Mixin(targets = "com.mojang.blaze3d.platform.Window")
public abstract class WindowFlagsMixin {
    @Unique
    private static boolean unifiedTest$shownByGame;

    @ModifyArg(method = "createWindow", index = 3, at = @At(value = "INVOKE",
            target = "Lcom/mojang/renderpearl/api/device/GpuBackend;createWindow(Ljava/lang/String;IIJ)J"))
    private long unifiedTest$flags(long flags) {
        if (!BackgroundWindow.ENABLED) {
            return flags;
        }
        unifiedTest$shownByGame = (flags & BackgroundWindow.HIDDEN) == 0;
        return flags | BackgroundWindow.HIDDEN | BackgroundWindow.NOT_FOCUSABLE;
    }

    @Inject(method = "createWindow", at = @At("RETURN"))
    private void unifiedTest$created(CallbackInfoReturnable<Long> cir) {
        if (BackgroundWindow.ENABLED) {
            BackgroundWindow.prepare(cir.getReturnValueJ(), unifiedTest$shownByGame);
        }
    }
}
