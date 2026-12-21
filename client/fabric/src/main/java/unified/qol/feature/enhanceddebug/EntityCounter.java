package unified.qol.feature.enhanceddebug;

import java.util.IdentityHashMap;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import unified.qol.core.text.TranslationRecovery;

/**
 * The contextual entity count (enhanced-debug-v1.md §7). Counts the living mobs the client tracks whose block
 * position ({@link net.minecraft.world.entity.Entity#blockPosition()}: the floored coordinates of the entity's feet)
 * is the targeted mob's block, grouped by registered entity type. One bounded query of that one block per client
 * tick while the metric is shown, and again at once when the target changes; nothing runs while it is hidden.
 * Client thread only.
 */
final class EntityCounter {
    /** A counted block; {@code top} is the highest bounding-box top among the counted mobs, for the label. */
    record Result(Level level, BlockPos pos, int targetId, EntityType<?> targetType,
            List<MobCounts.Group<EntityType<?>>> groups, int total, double top) {
        int targetCount() {
            return MobCounts.countOf(groups, targetType);
        }

        boolean mixed() {
            return groups.size() > 1;
        }
    }

    private static Result current;
    /** The target the current result was computed for; -1 when there was none. */
    private static int countedTarget = -1;
    private static Level countedLevel;

    private EntityCounter() {
    }

    static void tick(Minecraft mc) {
        if (!EnhancedDebugHooks.active() || !EnhancedDebugHooks.metricShows(EntityCountMetric.INSTANCE)) {
            clear();
            return;
        }
        refresh(mc);
    }

    /** The current block count, recomputed first when the target changed since the last count; null for none. */
    static Result current() {
        Minecraft mc = Minecraft.getInstance();
        int target = mc.hitResult instanceof EntityHitResult hit ? hit.getEntity().getId() : -1;
        if (target != countedTarget || mc.level != countedLevel) {
            refresh(mc);
        }
        return current;
    }

    static void clear() {
        current = null;
        countedTarget = -1;
        countedLevel = null;
    }

    private static void refresh(Minecraft mc) {
        Level level = mc.level;
        countedLevel = level;
        if (level == null || mc.player == null || !(mc.hitResult instanceof EntityHitResult hit)) {
            current = null;
            countedTarget = -1;
            return;
        }
        countedTarget = hit.getEntity().getId();
        if (!(hit.getEntity() instanceof Mob target) || !target.isAlive()) {
            current = null;
            return;
        }
        current = count(level, target.blockPosition(), target);
    }

    /** Counts the living mobs whose block position is {@code pos}. */
    static Result count(Level level, BlockPos pos, Mob target) {
        // The block's own box: every mob whose feet are inside it intersects it, so nothing in the block is missed;
        // the predicate then keeps exactly the mobs whose feet are in it (a neighbour's box may overlap the block).
        List<Mob> mobs = level.getEntitiesOfClass(Mob.class, new AABB(pos),
                e -> e.isAlive() && e.blockPosition().equals(pos));
        IdentityHashMap<EntityType<?>, Integer> counts = new IdentityHashMap<>();
        double top = pos.getY() + 1;
        for (Mob mob : mobs) {
            counts.merge(mob.getType(), 1, Integer::sum);
            top = Math.max(top, mob.getBoundingBox().maxY);
        }
        if (counts.isEmpty()) { // the target was removed between the hit test and the query
            counts.put(target.getType(), 1);
        }
        var groups = MobCounts.order(counts, EntityCounter::name,
                type -> BuiltInRegistries.ENTITY_TYPE.getKey(type).toString());
        return new Result(level, pos, target.getId(), target.getType(), groups, MobCounts.total(groups), top);
    }

    /** The type's localized name; a name a resource pack blanked is recovered as Target Info does. */
    static String name(EntityType<?> type) {
        String text = type.getDescription().getString();
        if (TranslationRecovery.visible(text)) {
            return text;
        }
        TranslationRecovery.Result recovered = TranslationRecovery.resolve(type.getDescriptionId());
        return recovered.text() != null ? recovered.text() : BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath();
    }
}
