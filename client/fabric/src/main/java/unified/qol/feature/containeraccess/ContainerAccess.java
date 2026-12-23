package unified.qol.feature.containeraccess;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SignApplicator;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignTextSlot;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import unified.qol.core.FeatureContext;

/**
 * Decides whether a right-click on a decoration means the container it is attached to (container-access-v1.md §2, §3).
 * Reads the client world only. Anything not recognized with certainty returns null: vanilla handles the click.
 */
public final class ContainerAccess {
    private ContainerAccess() {
    }

    /**
     * The hit on the attached container that replaces this click, or null to leave it to vanilla. Asked once per hand
     * by vanilla's own use loop; only the main hand is ever replaced, and its result ends the loop, so one click makes
     * one interaction.
     */
    public static BlockHitResult redirect(Player player, InteractionHand hand, HitResult hit) {
        FeatureContext context = ContainerAccessFeature.active();
        if (context == null || hand != InteractionHand.MAIN_HAND || player.isSecondaryUseActive()
                || player.isSpectator()) {
            return null;
        }
        Level level = player.level();
        if (hit instanceof EntityHitResult entityHit) {
            return context.settings().getBoolean(ContainerAccessSettings.FRAMES)
                    ? frame(player, level, entityHit) : null;
        }
        if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK) {
            return sign(player, level, blockHit, context);
        }
        return null;
    }

    private static BlockHitResult sign(Player player, Level level, BlockHitResult hit, FeatureContext context) {
        BlockPos pos = hit.getBlockPos();
        BlockState state = level.getBlockState(pos);
        // Exact classes: a subclass may attach differently.
        Class<? extends Block> type = state.getBlock().getClass();
        boolean wall = type == WallSignBlock.class;
        if (!context.settings().getBoolean(wall ? ContainerAccessSettings.SIGNS : ContainerAccessSettings.HANGING_SIGNS)
                || !wall && type != CeilingHangingSignBlock.class) {
            return null;
        }
        // Dyes, ink and honeycomb act on the sign; a sign with commands is a button.
        if (player.getMainHandItem().getItem() instanceof SignApplicator
                || player.getOffhandItem().getItem() instanceof SignApplicator
                || !(level.getBlockEntity(pos) instanceof SignBlockEntity sign) || hasCommands(sign)) {
            return null;
        }
        // A wall sign needs the block behind it, a ceiling hanging sign the block above it: vanilla's own support
        // rules. A wall hanging sign may hang from either side, so it is never resolved.
        BlockPos container = wall ? pos.relative(state.getValue(WallSignBlock.FACING).getOpposite()) : pos.above();
        Vec3 through = wall ? hit.getLocation() : Vec3.atBottomCenterOf(container).add(0, 0.25, 0);
        return visible(player, level, container, through, pos);
    }

    private static boolean hasCommands(SignBlockEntity sign) {
        for (SignTextSlot slot : SignTextSlot.values()) {
            if (sign.getText(slot).hasAnyClickCommands(false)) {
                return true;
            }
        }
        return false;
    }

    private static BlockHitResult frame(Player player, Level level, EntityHitResult hit) {
        if (!(hit.getEntity() instanceof ItemFrame frame)
                || frame.getType() != EntityTypes.ITEM_FRAME && frame.getType() != EntityTypes.GLOW_ITEM_FRAME) {
            return null;
        }
        // An empty frame takes the item in either hand.
        if (frame.getItem().isEmpty() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) {
            return null;
        }
        BlockPos container = frame.getPos().relative(frame.getDirection().getOpposite());
        return visible(player, level, container, hit.getLocation(), null);
    }

    /** Vanilla's containers of the approved scope (§3), copper chests included. */
    private static boolean isContainer(BlockState state) {
        Block block = state.getBlock();
        return (block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof EnderChestBlock
                || block instanceof ShulkerBoxBlock)
                && BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Identifier.DEFAULT_NAMESPACE);
    }

    /**
     * Follows the player's line of sight through a point, ignoring only the clicked sign: the first block it meets
     * within the normal block range must be the container (or the other half of the same double chest). Its real hit is
     * what vanilla would have sent without the decoration.
     */
    private static BlockHitResult visible(Player player, Level level, BlockPos container, Vec3 through, BlockPos sign) {
        BlockState expected = level.getBlockState(container);
        if (!isContainer(expected)) {
            return null;
        }
        Vec3 eye = player.getEyePosition();
        Vec3 sight = through.subtract(eye);
        if (sight.lengthSqr() < 1.0E-6) {
            return null;
        }
        Vec3 end = eye.add(sight.normalize().scale(player.blockInteractionRange()));
        CollisionContext shapes = CollisionContext.of(player);
        BlockHitResult hit = BlockGetter.traverseBlocks(eye, end, level, (world, pos) -> pos.equals(sign) ? null
                : world.getBlockState(pos).getShape(world, pos, shapes).clip(eye, end, pos.immutable()), world -> null);
        if (hit == null || !hit.getBlockPos().equals(container) && !otherHalf(level, container, expected,
                hit.getBlockPos())) {
            return null;
        }
        return hit;
    }

    private static boolean otherHalf(Level level, BlockPos pos, BlockState state, BlockPos other) {
        return state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE
                && ChestBlock.getConnectedBlockPos(pos, state).equals(other)
                && level.getBlockState(other).is(state.getBlock());
    }

    /** A redirected click never goes on to the held item or the other hand, whatever the container answered. */
    public static InteractionResult finish(InteractionResult result) {
        return result instanceof InteractionResult.Success ? result : InteractionResult.CONSUME;
    }
}
