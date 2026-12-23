package unified.test.background.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import unified.test.background.BackgroundWindow;

/**
 * Creates automated test windows so the window manager never activates them, as WindowFlagsMixin does since 26.3. The
 * injections are required: a target whose window creation changed fails at startup instead of silently taking focus.
 */
@Mixin(targets = "com.mojang.blaze3d.platform.Window")
public abstract class GlfwWindowMixin {
    @Inject(method = "createGlfwWindow", at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false))
    private static void unifiedTest$hints(CallbackInfoReturnable<Long> cir) {
        if (BackgroundWindow.ENABLED) {
            BackgroundWindow.hints();
        }
    }

    @Inject(method = "createGlfwWindow", at = @At("RETURN"))
    private static void unifiedTest$created(CallbackInfoReturnable<Long> cir) {
        if (BackgroundWindow.ENABLED && cir.getReturnValueJ() != 0L) {
            BackgroundWindow.prepare(cir.getReturnValueJ());
        }
    }
}
