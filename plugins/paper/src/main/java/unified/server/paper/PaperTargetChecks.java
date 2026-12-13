package unified.server.paper;

import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.util.BoundingBox;
import org.bukkit.Location;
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
 * Steps 4–9 of the validation order for one query of one player on Paper, on the main thread, through the public
 * Bukkit/Paper API only. Never loads a chunk: {@link World#isChunkLoaded(int, int)} is checked first and every later
 * read is a block of that loaded chunk. Entity targets (TI-O1) are looked up among loaded entities only
 * ({@link World#getEntity(java.util.UUID)}) and must match the network id and type. Capabilities: trial spawner
 * cooldown, entity owner and, when the administrator opts in, Shulker summary (SC8).
 */
final class PaperTargetChecks implements TargetChecks {
    /** Horizontal world limit, as Minecraft's {@code Level.isInWorldBounds}. */
    static final int MAX_HORIZONTAL = 30_000_000;

    private final Player player;
    private final CompanionConfig config;
    private Block block;
    private Entity entity;

    PaperTargetChecks(Player player, CompanionConfig config) {
        this.player = player;
        this.config = config;
    }

    private World world() {
        return player.getWorld();
    }

    @Override
    public boolean inPlayerDimension(NamespacedId dimension) {
        return world().getKey().toString().equals(dimension.toString());
    }

    @Override
    public boolean isLoaded(Target target) {
        if (target instanceof Target.Entity e) {
            Entity found = world().getEntity(e.uuid());
            entity = found != null && found.isValid() && found.getEntityId() == e.networkId() ? found : null;
            return entity != null;
        }
        if (!(target instanceof Target.Block b)) {
            return false;
        }
        World world = world();
        if (b.y() < world.getMinHeight() || b.y() >= world.getMaxHeight()
                || Math.abs(b.x()) >= MAX_HORIZONTAL || Math.abs(b.z()) >= MAX_HORIZONTAL
                || !world.isChunkLoaded(b.x() >> 4, b.z() >> 4)) {
            return false;
        }
        block = world.getBlockAt(b.x(), b.y(), b.z());
        return true;
    }

    @Override
    public boolean withinReach(Target target) {
        if (target instanceof Target.Entity) {
            AttributeInstance range = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE);
            if (entity == null || range == null) {
                return false;
            }
            Location eye = player.getEyeLocation();
            BoundingBox box = entity.getBoundingBox();
            return Reach.withinBox(eye.getX(), eye.getY(), eye.getZ(), box.getMinX(), box.getMinY(), box.getMinZ(),
                    box.getMaxX(), box.getMaxY(), box.getMaxZ(), range.getValue());
        }
        if (!(target instanceof Target.Block b)) {
            return false;
        }
        AttributeInstance range = player.getAttribute(Attribute.BLOCK_INTERACTION_RANGE);
        if (range == null) {
            return false;
        }
        Location eye = player.getEyeLocation();
        return Reach.withinBlock(eye.getX(), eye.getY(), eye.getZ(), b.x(), b.y(), b.z(), range.getValue());
    }

    @Override
    public boolean typeMatches(Target target, Grant capability) {
        if (target instanceof Target.Entity e) {
            if (entity == null || !entity.getType().getKey().toString().equals(e.entityType().toString())) {
                return false;
            }
            return capability.id().equals(EntityOwner.ID) ? EntityOwnerReader.eligible(entity)
                    : capability.id().equals(EntityTimers.ID) && EntityTimersReader.eligible(entity);
        }
        if (!(target instanceof Target.Block b) || block == null) {
            return false;
        }
        Material type = block.getType();
        if (!type.getKey().toString().equals(b.blockType().toString())) {
            return false;
        }
        if (capability.id().equals(TrialSpawnerCooldown.ID)) {
            return type == Material.TRIAL_SPAWNER;
        }
        if (capability.id().equals(BlockProgress.ID)) {
            return BlockProgressReader.eligible(block);
        }
        return capability.id().equals(ShulkerBoxSummary.ID) && ShulkerSummaryReader.isShulkerBox(block);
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
        return capability.id().equals(ShulkerBoxSummary.ID) && config.shulkerSummary() && block != null
                && ShulkerSummaryReader.mayView(player, block);
    }

    @Override
    public Extracted extract(Target target, Grant capability, CapabilityQuery query) {
        if (capability.id().equals(EntityOwner.ID)) {
            return entity == null ? null : EntityOwnerReader.read(player.getServer(), entity, config.entityOwnerNames());
        }
        if (capability.id().equals(EntityTimers.ID)) {
            return entity == null ? null : EntityTimersReader.read(entity, player.getServer().getServerTickManager());
        }
        if (block == null) {
            return null;
        }
        if (capability.id().equals(BlockProgress.ID)) {
            return BlockProgressReader.read(block, player.getServer().getServerTickManager());
        }
        return capability.id().equals(ShulkerBoxSummary.ID) ? ShulkerSummaryReader.read(block)
                : TrialSpawnerReader.read(block, player.getServer().getServerTickManager());
    }
}
