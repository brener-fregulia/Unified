package unified.server.common.era;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import net.minecraft.world.level.storage.TagValueOutput;

/** Copies of what the game would save, only to read a value from (version adapter). Nothing is written. */
public final class EraSaves {
    private EraSaves() {
    }

    public static CompoundTag entity(ServerLevel level, Entity entity) {
        TagValueOutput out = TagValueOutput.createWithContext(ProblemReporter.DISCARDING, level.registryAccess());
        entity.saveWithoutId(out);
        return out.buildResult();
    }

    /** The game time at which the spawner's cooldown ends. */
    public static long cooldownEndsAt(TrialSpawner spawner) {
        return spawner.getStateData().pack().cooldownEndsAt();
    }

    /** The spawner's state, whose class differs between versions. */
    public static Object trialState(TrialSpawner spawner) {
        return spawner.getStateData();
    }

    /** The number saved under this name, or the fallback when there is none. */
    public static int intOr(CompoundTag saved, String name, int fallback) {
        return saved.getIntOr(name, fallback);
    }

    /** The text saved under this name, if any. */
    public static Optional<String> string(CompoundTag saved, String name) {
        return saved.getString(name);
    }
}
