package unified.server.gametest;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;

/** Loads and saves of the tests' own fixtures (version adapter). */
final class EraLoads {
    private EraLoads() {
    }

    static CompoundTag saved(Entity entity) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, entity.registryAccess());
        entity.saveWithoutId(out);
        return out.buildResult();
    }

    static void load(Entity entity, CompoundTag tag) {
        entity.load(TagValueInput.create(ProblemReporter.DISCARDING, entity.registryAccess(), tag));
    }

    static void load(BlockEntity block, CompoundTag tag) {
        block.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, block.getLevel().registryAccess(), tag));
    }
}
