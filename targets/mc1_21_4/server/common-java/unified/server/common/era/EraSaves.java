package unified.server.common.era;

import java.util.Optional;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawner;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerData;

/** Copies of what the game would save, only to read a value from (1.21.4). Nothing is written. */
public final class EraSaves {
    private EraSaves() {
    }

    public static CompoundTag entity(ServerLevel level, Entity entity) {
        return entity.saveWithoutId(new CompoundTag());
    }

    /** The game time at which the spawner's cooldown ends. */
    public static long cooldownEndsAt(TrialSpawner spawner) {
        return TrialSpawnerData.MAP_CODEC.codec().encodeStart(NbtOps.INSTANCE, spawner.getData()).result()
                .map(saved -> ((CompoundTag) saved).getLong("cooldown_ends_at")).orElse(0L);
    }

    /** The spawner's state, whose class differs between versions. */
    public static Object trialState(TrialSpawner spawner) {
        return spawner.getData();
    }

    /** The number saved under this name, or the fallback when there is none. */
    public static int intOr(CompoundTag saved, String name, int fallback) {
        return saved.contains(name, Tag.TAG_ANY_NUMERIC) ? saved.getInt(name) : fallback;
    }

    /** The text saved under this name, if any. */
    public static Optional<String> string(CompoundTag saved, String name) {
        return saved.contains(name, Tag.TAG_STRING) ? Optional.of(saved.getString(name)) : Optional.empty();
    }
}
