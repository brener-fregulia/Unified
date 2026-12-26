package unified.test.background.mixin;

import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;
import unified.test.background.BackgroundWindow;

/**
 * Creates automated test windows so the window manager never activates them, as WindowFlagsMixin does since 26.3. The
 * injection is required: a target whose window creation changed fails at startup instead of silently taking focus.
 * 26.1 and 26.2 create the window in {@code createGlfwWindow}, 1.21.11 in the constructor.
 */
@Mixin(targets = "com.mojang.blaze3d.platform.Window")
public abstract class GlfwWindowMixin {
    @Redirect(method = {"createGlfwWindow", "<init>"}, at = @At(value = "INVOKE",
            target = "Lorg/lwjgl/glfw/GLFW;glfwCreateWindow(IILjava/lang/CharSequence;JJ)J", remap = false))
    private static long unifiedTest$create(int width, int height, CharSequence title, long monitor, long share) {
        if (BackgroundWindow.ENABLED) {
            BackgroundWindow.hints();
        }
        long window = GLFW.glfwCreateWindow(width, height, title, monitor, share);
        if (BackgroundWindow.ENABLED && window != 0L) {
            BackgroundWindow.prepare(window);
        }
        return window;
    }
}
