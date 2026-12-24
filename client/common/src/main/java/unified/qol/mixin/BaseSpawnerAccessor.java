package unified.qol.mixin;

import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.SpawnData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Target Info Mixin TI-4 (target-info-v1.md §21): read-only access to a mob spawner's next spawn data, which the client
 * receives as {@code SpawnData} in the block entity update. Read directly rather than through
 * {@code getOrCreateDisplayEntity}, which creates spawn data when it is missing. No setter and no injection.
 */
@Mixin(BaseSpawner.class)
public interface BaseSpawnerAccessor {
    /** May be null when no spawn data was received. */
    @Accessor("nextSpawnData")
    SpawnData qolUnified$nextSpawnData();
}
