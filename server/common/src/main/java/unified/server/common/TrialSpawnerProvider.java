package unified.server.common;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.block.state.BlockState;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.server.Extracted;
import unified.server.common.era.EraSaves;

/**
 * {@code unified:trial_spawner_cooldown}: reads the block state and the authoritative
 * {@code TrialSpawnerStateData.cooldownEndsAt} (absolute game time, set to {@code gameTime + targetCooldownLength}
 * when a trial completes) of one already validated, loaded trial spawner, through the public
 * {@code TrialSpawnerStateData.pack()} copy (no Mixin, SC8). Read-only; server thread only.
 */
final class TrialSpawnerProvider {
    private TrialSpawnerProvider() {
    }

    static Extracted read(ServerLevel level, BlockState state, TrialSpawnerBlockEntity spawner) {
        if (state.getValue(TrialSpawnerBlock.STATE) != TrialSpawnerState.COOLDOWN) {
            return new Extracted(TrialSpawnerCooldown.revision(false, 0, false),
                    TrialSpawnerCooldown.notCoolingDown().encode());
        }
        long endsAt = EraSaves.cooldownEndsAt(spawner.getTrialSpawner());
        // Frozen and not stepping: game time does not advance, so the client must not count down. Read from the flags
        // (not runsNormally(), which is only recomputed on the next tick).
        boolean frozen = level.tickRateManager().isFrozen() && !level.tickRateManager().isSteppingForward();
        return new Extracted(TrialSpawnerCooldown.revision(true, endsAt, frozen),
                TrialSpawnerCooldown.coolingDown(level.getGameTime(), endsAt, frozen).encode());
    }
}
