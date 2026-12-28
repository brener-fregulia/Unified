package unified.server.mixin;

import net.minecraft.world.inventory.AbstractContainerMenu;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.server.common.shulker.ShulkerEngine;

/** Track actual menu publication, including predicted clicks and carried updates without state-id advances (1.21.4). */
@Mixin(AbstractContainerMenu.class)
abstract class ObservedMenuMixin implements ShulkerEngine.ObservedMenu {
    @Unique private long unified$changes;

    @Override
    public long unified$observationGeneration() {
        return unified$changes;
    }

    @Inject(method = "triggerSlotListeners", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/NonNullList;set(ILjava/lang/Object;)Ljava/lang/Object;"))
    private void unified$slotChanged(CallbackInfo ci) {
        unified$changes++;
    }

    @Inject(method = "synchronizeCarriedToRemote", at = @At(value = "FIELD",
            opcode = Opcodes.PUTFIELD,
            target = "Lnet/minecraft/world/inventory/AbstractContainerMenu;remoteCarried:Lnet/minecraft/world/item/ItemStack;"))
    private void unified$cursorChanged(CallbackInfo ci) {
        unified$changes++;
    }

    @Inject(method = {"setRemoteCarried", "sendAllDataToRemote"}, at = @At("HEAD"))
    private void unified$predictionOrSync(CallbackInfo ci) {
        unified$changes++;
    }
}
