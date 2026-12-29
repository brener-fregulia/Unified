package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.client.ScreenDrags;
import unified.client.era.MouseButtonEvent;

/**
 * A drag asks {@link ScreenDrags} first. NeoForge and Forge have their own events around their own form of this call, so
 * nobody registers there and the injection may find nothing.
 * In 1.21.1 the call is in a lambda, which has no name of its own: these are Fabric's name of it, and the one in the
 * game files that NeoForge and Forge install (a development copy, compiled here, may number it differently).
 */
@Mixin(MouseHandler.class)
abstract class ScreenDragMixin {
    @WrapOperation(method = {"method_55795", "lambda$handleAccumulatedMovement$11"}, require = 0, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/screens/Screen;mouseDragged(DDIDD)Z"))
    private boolean unifiedClient$allowDrag(Screen screen, double x, double y, int button, double dx, double dy,
            Operation<Boolean> original) {
        return !ScreenDrags.allowed(screen, MouseButtonEvent.of(x, y, button))
                || original.call(screen, x, y, button, dx, dy);
    }
}
