package unified.server;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import unified.protocol.NamespacedId;
import unified.protocol.Target;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Grant;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.Extracted;
import unified.protocol.server.TargetChecks;

/**
 * Steps 4–9 of the validation order for one query of one player, on the server thread. Never loads a chunk: the chunk
 * is taken with {@code getChunkNow} and every later read goes through that chunk. Entities are not supported by any
 * SC2 capability, so entity targets are always unavailable.
 */
final class FabricTargetChecks implements TargetChecks {
    /** Extra reach beyond the player's block interaction range, for movement between targeting and handling. */
    static final double REACH_BUFFER = 1.0;

    private final ServerPlayer player;
    private final CompanionConfig config;
    private LevelChunk chunk;
    private BlockState state;

    FabricTargetChecks(ServerPlayer player, CompanionConfig config) {
        this.player = player;
        this.config = config;
    }

    private ServerLevel level() {
        return player.level();
    }

    private static BlockPos pos(Target.Block block) {
        return new BlockPos(block.x(), block.y(), block.z());
    }

    @Override
    public boolean inPlayerDimension(NamespacedId dimension) {
        return level().dimension().identifier().toString().equals(dimension.toString());
    }

    @Override
    public boolean isLoaded(Target target) {
        if (!(target instanceof Target.Block block)) {
            return false;
        }
        BlockPos pos = pos(block);
        if (!level().isInWorldBounds(pos)) {
            return false;
        }
        chunk = level().getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk != null;
    }

    @Override
    public boolean withinReach(Target target) {
        return target instanceof Target.Block block
                && player.isWithinBlockInteractionRange(pos(block), REACH_BUFFER);
    }

    @Override
    public boolean typeMatches(Target target, Grant capability) {
        if (!(target instanceof Target.Block block) || chunk == null) {
            return false;
        }
        state = chunk.getBlockState(pos(block));
        boolean expected = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()
                .equals(block.blockType().toString());
        return expected && capability.id().equals(TrialSpawnerCooldown.ID)
                && state.getBlock() instanceof TrialSpawnerBlock;
    }

    @Override
    public boolean permitted(Grant capability) {
        return capability.id().equals(TrialSpawnerCooldown.ID) && config.trialSpawnerCooldown();
    }

    @Override
    public Extracted extract(Target target, Grant capability, CapabilityQuery query) {
        if (!(target instanceof Target.Block block)
                || !(chunk.getBlockEntity(pos(block)) instanceof TrialSpawnerBlockEntity spawner)) {
            return null;
        }
        return TrialSpawnerProvider.read(level(), state, spawner);
    }
}
