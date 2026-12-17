package unified.server.mixin;

import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.server.UnifiedServerFabric;

/** InventoryMenu survives close/reopen. Drop revisions at each vanilla lifecycle boundary, even within a tick. */
@Mixin(ServerPlayer.class)
abstract class ServerMenuMixin {
    @Inject(method = {"doCloseContainer", "initMenu"}, at = @At("HEAD"))
    private void unified$invalidateObservations(CallbackInfo ci) {
        var companion = UnifiedServerFabric.current();
        if (companion != null) companion.invalidateObservations(((ServerPlayer) (Object) this).getUUID());
    }
}
