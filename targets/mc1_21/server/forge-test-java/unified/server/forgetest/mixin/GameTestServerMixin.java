package unified.server.forgetest.mixin;

import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The suite tests the dedicated-server policy; Fabric's game-test module makes its server answer the same. Forge 51's
 * game-test server also leaves out the event every other server starts with, on which Forge reads its own server
 * configuration and Unified Server starts; Forge 52 has it.
 */
@Mixin(GameTestServer.class)
abstract class GameTestServerMixin {
    @Inject(method = "isDedicatedServer", at = @At("HEAD"), cancellable = true)
    private void unified$dedicated(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }

    @Inject(method = "initServer", at = @At("HEAD"), cancellable = true)
    private void unified$aboutToStart(CallbackInfoReturnable<Boolean> cir) {
        if (!ServerLifecycleHooks.handleServerAboutToStart((MinecraftServer) (Object) this)) {
            cir.setReturnValue(false);
        }
    }
}
