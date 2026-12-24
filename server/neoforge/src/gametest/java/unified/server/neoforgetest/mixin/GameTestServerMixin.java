package unified.server.neoforgetest.mixin;

import net.minecraft.gametest.framework.GameTestServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The suite tests the dedicated-server policy; Fabric's game-test module makes its server answer the same. */
@Mixin(GameTestServer.class)
abstract class GameTestServerMixin {
    @Inject(method = "isDedicatedServer", at = @At("HEAD"), cancellable = true)
    private void unified$dedicated(CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(true);
    }
}
