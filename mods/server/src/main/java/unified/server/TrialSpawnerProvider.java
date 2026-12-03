package unified.server;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.TrialSpawnerBlock;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.trialspawner.TrialSpawnerState;
import net.minecraft.world.level.block.state.BlockState;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.server.mixin.TrialSpawnerCooldownAccessor;
import unified.protocol.server.Extracted;

/**
 * {@code unified:trial_spawner_cooldown} on Fabric: reads the block state and the authoritative
 * {@code TrialSpawnerStateData.cooldownEndsAt} (absolute game time, set to {@code gameTime + targetCooldownLength}
 * when a trial completes) of one already validated, loaded trial spawner. Read-only; server thread only.
 */
final class TrialSpawnerProvider {
    private TrialSpawnerProvider() {
    }

    static Extracted read(ServerLevel level, BlockState state, TrialSpawnerBlockEntity spawner) {
        if (state.getValue(TrialSpawnerBlock.STATE) != TrialSpawnerState.COOLDOWN) {
            return new Extracted(TrialSpawnerCooldown.revision(false, 0, false),
                    TrialSpawnerCooldown.notCoolingDown().encode());
        }
        long endsAt = ((TrialSpawnerCooldownAccessor) spawner.getTrialSpawner().getStateData())
                .unifiedServer$cooldownEndsAt();
        // Frozen and not stepping: game time does not advance, so the client must not count down. Read from the flags
        // (not runsNormally(), which is only recomputed on the next tick).
        boolean frozen = level.tickRateManager().isFrozen() && !level.tickRateManager().isSteppingForward();
        return new Extracted(TrialSpawnerCooldown.revision(true, endsAt, frozen),
                TrialSpawnerCooldown.coolingDown(level.getGameTime(), endsAt, frozen).encode());
    }
}
