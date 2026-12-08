package unified.qol.feature.inventorytabs;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Nameable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.Vec3;

/**
 * Finds the containers the player could open by hand right now (inventory-tabs-v1.md §7): supported block entities in
 * the loaded chunks around the player, within the client's block interaction reach (the same check vanilla's client
 * makes, without the server's 1-block buffer). Only positions, block types and names are read; never contents, never
 * Shulker Preview or Target Info data, and nothing is kept after the call.
 */
final class TabDiscovery {
    private TabDiscovery() {
    }

    /** The supported containers in reach, in world-position order ({@link TabOrder#POSITION}); a double chest once. */
    static List<TabTarget> scan(ClientLevel level, LocalPlayer player) {
        double reach = player.blockInteractionRange();
        Vec3 eye = player.getEyePosition();
        int r = (int) Math.ceil(reach) + 1;
        int minCx = ((int) Math.floor(eye.x) - r) >> 4;
        int maxCx = ((int) Math.floor(eye.x) + r) >> 4;
        int minCz = ((int) Math.floor(eye.z) - r) >> 4;
        int maxCz = ((int) Math.floor(eye.z) + r) >> 4;
        Map<BlockPos, TabTarget> byKey = new LinkedHashMap<>();
        for (int cx = minCx; cx <= maxCx; cx++) {
            for (int cz = minCz; cz <= maxCz; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunk(cx, cz, ChunkStatus.FULL, false);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity be : chunk.getBlockEntities().values()) {
                    if (be.isRemoved() || !supported(be)) {
                        continue;
                    }
                    BlockPos pos = be.getBlockPos();
                    if (!player.isWithinBlockInteractionRange(pos, 0)) {
                        continue;
                    }
                    TabTarget target = target(level, be, pos, eye);
                    TabTarget previous = byKey.get(target.key());
                    if (previous == null || target.distance() < previous.distance()) {
                        byKey.put(target.key(), target);
                    }
                }
            }
        }
        List<TabTarget> result = new ArrayList<>(byKey.values());
        result.sort(Comparator.comparing(TabTarget::key, TabOrder.POSITION));
        return result;
    }

    /**
     * Chests (all kinds, including trapped and copper chests, which share {@link ChestBlockEntity}), barrels, Ender
     * Chests and placed Shulker Boxes (§5). Everything else is left out.
     */
    static boolean supported(BlockEntity be) {
        if (be instanceof ChestBlockEntity) {
            return be.getBlockState().getBlock() instanceof ChestBlock;
        }
        return be instanceof BarrelBlockEntity || be instanceof EnderChestBlockEntity
                || be instanceof ShulkerBoxBlockEntity;
    }

    /** The current target with this {@code key} in this level, or null when it is gone, changed or out of reach. */
    static TabTarget find(ClientLevel level, LocalPlayer player, BlockPos key) {
        for (TabTarget target : scan(level, player)) {
            if (target.key().equals(key)) {
                return target;
            }
        }
        return null;
    }

    /** The tab key for the block at {@code pos}, or null if it is not a supported container. */
    static BlockPos keyAt(ClientLevel level, BlockPos pos) {
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || be.isRemoved() || !supported(be)) {
            return null;
        }
        return key(be.getBlockState(), pos);
    }

    private static TabTarget target(ClientLevel level, BlockEntity be, BlockPos pos, Vec3 eye) {
        BlockState state = be.getBlockState();
        BlockPos key = key(state, pos);
        boolean isDouble = !key.equals(pos) || partner(state, pos) != null;
        Component name = null;
        if (be instanceof Nameable nameable && nameable.hasCustomName()) {
            name = nameable.getCustomName();
        }
        if (name == null && isDouble) {
            BlockPos other = partner(state, pos);
            if (other != null && level.getBlockEntity(other) instanceof Nameable n && n.hasCustomName()) {
                name = n.getCustomName();
            }
        }
        if (name == null) {
            name = isDouble ? Component.translatable("container.chestDouble") : state.getBlock().getName();
        }
        return new TabTarget(key, pos.immutable(), new ItemStack(state.getBlock().asItem()), name,
                Math.sqrt(eye.distanceToSqr(Vec3.atCenterOf(pos))));
    }

    /** A double chest is identified by the smaller of its two positions; every other block by its own. */
    static BlockPos key(BlockState state, BlockPos pos) {
        BlockPos other = partner(state, pos);
        if (other == null) {
            return pos.immutable();
        }
        return canonical(pos, other);
    }

    /** The identity of a two-block container: the smaller position, whichever half it is read from. */
    static BlockPos canonical(BlockPos a, BlockPos b) {
        return a.compareTo(b) <= 0 ? a.immutable() : b.immutable();
    }

    private static BlockPos partner(BlockState state, BlockPos pos) {
        if (!(state.getBlock() instanceof ChestBlock) || !state.hasProperty(ChestBlock.TYPE)
                || state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) {
            return null;
        }
        return pos.relative(ChestBlock.getConnectedDirection(state));
    }
}
