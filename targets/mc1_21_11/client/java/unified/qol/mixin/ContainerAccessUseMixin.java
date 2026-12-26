package unified.qol.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.MultiPlayerGameMode;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import unified.qol.feature.containeraccess.ContainerAccess;

/**
 * Container Access (container-access-v1.md §5): inside the player's own right-click only, the click on a decoration
 * becomes vanilla's normal use of the container behind it. One vanilla call replaces one vanilla call. On
 * 1.21.11 the click on an entity is interactAt, then interact unless that was consumed; {@code finish} always consumes.
 */
@Mixin(Minecraft.class)
abstract class ContainerAccessUseMixin {
    @WrapOperation(method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;useItemOn(Lnet/minecraft/client/player/LocalPlayer;Lnet/minecraft/world/InteractionHand;Lnet/minecraft/world/phys/BlockHitResult;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult qolUnified$containerBehindSign(MultiPlayerGameMode mode, LocalPlayer player,
            InteractionHand hand, BlockHitResult hit, Operation<InteractionResult> original) {
        BlockHitResult container = ContainerAccess.redirect(player, hand, hit);
        return container == null ? original.call(mode, player, hand, hit)
                : ContainerAccess.finish(original.call(mode, player, hand, container));
    }

    @WrapOperation(method = "startUseItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/multiplayer/MultiPlayerGameMode;interactAt(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/EntityHitResult;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;"))
    private InteractionResult qolUnified$containerBehindFrame(MultiPlayerGameMode mode, Player player, Entity entity,
            EntityHitResult hit, InteractionHand hand, Operation<InteractionResult> original) {
        BlockHitResult container = ContainerAccess.redirect(player, hand, hit);
        return container == null ? original.call(mode, player, entity, hit, hand)
                : ContainerAccess.finish(mode.useItemOn((LocalPlayer) player, hand, container));
    }
}
