package unified.test.background.mixin;

import java.util.function.LongSupplier;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import unified.test.background.BackgroundWindow;

/**
 * The Forge form of the test-only background-window Mixin (tests/background-window-glfw, where the rules are explained):
 * on 1.21.11 Forge passes the window's creation to its own handler. The injection is required too.
 */
@Mixin(targets = "com.mojang.blaze3d.platform.Window")
public abstract class GlfwWindowMixin {
    @ModifyArg(method = "<init>", index = 3, at = @At(value = "INVOKE", remap = false,
            target = "Lnet/minecraftforge/fml/loading/ImmediateWindowHandler;setupMinecraftWindow(Ljava/util/function/IntSupplier;Ljava/util/function/IntSupplier;Ljava/util/function/Supplier;Ljava/util/function/LongSupplier;)J"))
    private static LongSupplier unifiedTest$create(LongSupplier create) {
        if (!BackgroundWindow.ENABLED) {
            return create;
        }
        return () -> {
            BackgroundWindow.hints();
            long window = create.getAsLong();
            if (window != 0L) {
                BackgroundWindow.prepare(window);
            }
            return window;
        };
    }
}
