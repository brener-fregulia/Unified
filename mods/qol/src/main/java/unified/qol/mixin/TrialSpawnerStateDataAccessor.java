package unified.qol.mixin;

import java.util.Optional;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerStateData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * Target Info Mixin TI-3 (target-info-v1.md §20): read-only access to a trial spawner's next spawn data, which the
 * client receives as {@code spawn_data} in the block entity update. Read directly rather than through
 * {@code getOrCreateDisplayEntity}, which would create spawn data from the client's unsynced config. No setter and no
 * injection: spawner behavior is unchanged.
 */
@Mixin(TrialSpawnerStateData.class)
public interface TrialSpawnerStateDataAccessor {
    @Accessor("nextSpawnData")
    Optional<SpawnData> qolUnified$nextSpawnData();
}
