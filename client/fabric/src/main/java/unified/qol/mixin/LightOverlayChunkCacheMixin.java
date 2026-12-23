package unified.qol.mixin;

import net.minecraft.client.multiplayer.ClientChunkCache;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.feature.lightoverlay.LightOverlayHooks;

/** Light Overlay (light-overlay-v1.md §5): the client light engine finished changing a section. Observes only. */
@Mixin(ClientChunkCache.class)
abstract class LightOverlayChunkCacheMixin {
    @Inject(method = "onLightUpdate", at = @At("HEAD"))
    private void qolUnified$lightChanged(LightLayer layer, SectionPos section, CallbackInfo ci) {
        LightOverlayHooks.lightChanged(section.x(), section.y(), section.z());
    }
}
