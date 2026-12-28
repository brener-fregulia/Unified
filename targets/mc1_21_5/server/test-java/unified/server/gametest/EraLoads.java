package unified.server.gametest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;

/** Loads and saves of the tests' own fixtures (1.21.5). */
final class EraLoads {
    private EraLoads() {
    }

    static CompoundTag saved(Entity entity) {
        return entity.saveWithoutId(new CompoundTag());
    }

    static void load(Entity entity, CompoundTag tag) {
        entity.load(tag);
    }

    static void load(BlockEntity block, CompoundTag tag) {
        block.loadCustomOnly(tag, block.getLevel().registryAccess());
    }
}
