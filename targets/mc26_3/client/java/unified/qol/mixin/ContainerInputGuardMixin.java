package unified.qol.mixin;

import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import unified.qol.core.gui.ContainerViews;

/**
 * Inventory Tabs SA3.2 input safety: every container click of the client, vanilla's or any mod's, passes here before
 * vanilla predicts it and sends it. While a Shulker Box view hides the parent's storage, a click that addresses a
 * hidden slot, or would move items into or out of it (quick move, collect-all), is dropped before prediction, so
 * nothing is predicted and nothing is sent. Shulker Access never uses this path.
 */
@Mixin(MultiPlayerGameMode.class)
abstract class ContainerInputGuardMixin {
    @Inject(method = "handleContainerInput", at = @At("HEAD"), cancellable = true)
    private void qolUnified$guardHiddenSlots(int containerId, int slot, int button, ContainerInput input,
            Player player, CallbackInfo ci) {
        if (!ContainerViews.allowInput(containerId, slot, input)) {
            ci.cancel();
        }
    }
}
