package unified.uspike.server.mixin;

import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.uspike.server.ServerCore;

/** Shared, harmless server Mixin (Fabric and NeoForge; never Paper): counts MinecraftServer#stopServer calls. */
@Mixin(MinecraftServer.class)
abstract class MinecraftServerStopMixin {
    @Inject(method = "stopServer", at = @At("HEAD"))
    private void unified_userver$onStop(CallbackInfo ci) {
        ServerCore.onStopServer();
    }
}
