package unified.qol.mixin;

import net.minecraft.client.multiplayer.ClientCommonPacketListenerImpl;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.gui.ContainerViews;

/**
 * Inventory Tabs SA3.2, the last line: a container click packet sent without {@code handleContainerInput} (a mod
 * writing packets itself) that addresses a hidden parent slot while a Shulker Box view is shown is not sent. Every
 * container click sent while a view is shown is recorded for diagnostics and the development acceptance tests.
 */
@Mixin(ClientCommonPacketListenerImpl.class)
abstract class ContainerClickPacketGuardMixin {
    @Inject(method = "send(Lnet/minecraft/network/protocol/Packet;)V", at = @At("HEAD"), cancellable = true)
    private void qolUnified$guardContainerClick(Packet<?> packet, CallbackInfo ci) {
        if (packet instanceof ServerboundContainerClickPacket click && !ContainerViews.allowPacket(click)) {
            ci.cancel();
        }
    }
}
