package unified.server.common;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import unified.protocol.NamespacedId;
import unified.protocol.Target;
import unified.protocol.capability.BlockProgress;
import unified.protocol.capability.EntityOwner;
import unified.protocol.capability.EntityTimers;
import unified.protocol.capability.ShulkerBoxSummary;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.message.CapabilityQuery;
import unified.protocol.message.Grant;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.Extracted;
import unified.protocol.server.TargetChecks;

/**
 * Steps 4–9 of the validation order for one query of one player, on the server thread, with vanilla classes only
 * (shared by Unified Server Fabric and Unified Client's integrated-server host, SC8). Never loads a chunk: the chunk is
 * taken with {@code getChunkNow} and every later read goes through that chunk. Entity targets (TI-O1) are found by
 * network id among the entities already loaded in the player's level, then must match the UUID and type exactly.
 */
public final class VanillaTargetChecks implements TargetChecks {
    /** Extra reach beyond the player's block interaction range, for movement between targeting and handling. */
    public static final double REACH_BUFFER = 1.0;

    private final ServerPlayer player;
    private final CompanionConfig config;
    private LevelChunk chunk;
    private BlockState state;
    private BlockEntity blockEntity;
    private Entity entity;

    /**
     * @param config the companion's own policy file: {@code shulker_summary} there governs every player but the owner
     *     of an integrated server, who is always answered (the host owns the world, SC8)
     */
    public VanillaTargetChecks(ServerPlayer player, CompanionConfig config) {
        this.player = player;
        this.config = config;
    }

    private ServerLevel level() {
        return Players.level(player);
    }

    private static BlockPos pos(Target.Block block) {
        return new BlockPos(block.x(), block.y(), block.z());
    }

    /** Whether the player is the owner of the integrated server it plays on; never on a dedicated server. */
    static boolean isHost(ServerPlayer player) {
        return Players.ownsWorld(Players.level(player).getServer(), player);
    }

    @Override
    public boolean inPlayerDimension(NamespacedId dimension) {
        return level().dimension().identifier().toString().equals(dimension.toString());
    }

    @Override
    public boolean isLoaded(Target target) {
        if (target instanceof Target.Entity e) {
            // A lookup among loaded entities only; it never loads a chunk.
            Entity found = level().getEntity(e.networkId());
            entity = found != null && !found.isRemoved() && found.getUUID().equals(e.uuid()) ? found : null;
            return entity != null;
        }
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
        if (target instanceof Target.Entity) {
            return entity != null && player.isWithinEntityInteractionRange(entity, REACH_BUFFER);
        }
        return target instanceof Target.Block block
                && player.isWithinBlockInteractionRange(pos(block), REACH_BUFFER);
    }

    @Override
    public boolean typeMatches(Target target, Grant capability) {
        if (target instanceof Target.Entity e) {
            if (entity == null || !BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString()
                    .equals(e.entityType().toString())) {
                return false;
            }
            return capability.id().equals(EntityOwner.ID) ? EntityOwnerProvider.eligible(entity)
                    : capability.id().equals(EntityTimers.ID) && EntityTimersProvider.eligible(entity);
        }
        if (!(target instanceof Target.Block block) || chunk == null) {
            return false;
        }
        state = chunk.getBlockState(pos(block));
        boolean expected = BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString()
                .equals(block.blockType().toString());
        if (!expected) {
            return false;
        }
        blockEntity = chunk.getBlockEntity(pos(block));
        if (capability.id().equals(TrialSpawnerCooldown.ID)) {
            return state.getBlock() instanceof TrialSpawnerBlock && blockEntity instanceof TrialSpawnerBlockEntity;
        }
        if (capability.id().equals(ShulkerBoxSummary.ID)) {
            return state.getBlock() instanceof ShulkerBoxBlock && blockEntity instanceof ShulkerBoxBlockEntity;
        }
        if (capability.id().equals(BlockProgress.ID)) {
            return BlockProgressProvider.eligible(state, blockEntity);
        }
        return false;
    }

    @Override
    public boolean permitted(Grant capability) {
        if (capability.id().equals(EntityOwner.ID)) {
            return config.entityOwner();
        }
        if (capability.id().equals(EntityTimers.ID)) {
            return config.entityTimers();
        }
        if (capability.id().equals(TrialSpawnerCooldown.ID)) {
            return config.trialSpawnerCooldown();
        }
        if (capability.id().equals(BlockProgress.ID)) {
            return config.blockProgress();
        }
        if (capability.id().equals(ShulkerBoxSummary.ID) && blockEntity instanceof ShulkerBoxBlockEntity box) {
            return (config.shulkerSummary() || isHost(player)) && ShulkerSummaryProvider.mayView(level(), player, box);
        }
        return false;
    }

    @Override
    public Extracted extract(Target target, Grant capability, CapabilityQuery query) {
        if (capability.id().equals(EntityOwner.ID) && entity != null) {
            return EntityOwnerProvider.read(level().getServer(), entity, config.entityOwnerNames());
        }
        if (capability.id().equals(EntityTimers.ID) && entity != null) {
            return EntityTimersProvider.read(level(), entity);
        }
        if (capability.id().equals(TrialSpawnerCooldown.ID) && blockEntity instanceof TrialSpawnerBlockEntity spawner) {
            return TrialSpawnerProvider.read(level(), state, spawner);
        }
        if (capability.id().equals(ShulkerBoxSummary.ID) && blockEntity instanceof ShulkerBoxBlockEntity box) {
            return ShulkerSummaryProvider.read(box);
        }
        if (capability.id().equals(BlockProgress.ID) && blockEntity != null) {
            return BlockProgressProvider.read(level(), blockEntity);
        }
        return null;
    }
}
