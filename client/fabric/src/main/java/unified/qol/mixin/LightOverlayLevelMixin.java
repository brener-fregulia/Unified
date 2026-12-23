package unified.qol.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.lightoverlay.LightOverlayHooks;

/** Light Overlay (light-overlay-v1.md §5): block changes and light received with a chunk. Observes only. */
@Mixin(ClientLevel.class)
abstract class LightOverlayLevelMixin {
    @Inject(method = "sendBlockUpdated", at = @At("HEAD"))
    private void qolUnified$lightBlockChanged(BlockPos pos, BlockState before, BlockState after, int flags,
            CallbackInfo ci) {
        LightOverlayHooks.blockChanged((ClientLevel) (Object) this, pos);
    }

    @Inject(method = "setSectionDirtyWithNeighbors", at = @At("HEAD"))
    private void qolUnified$lightReceived(int x, int y, int z, CallbackInfo ci) {
        LightOverlayHooks.lightChanged(x, y, z);
    }
}
