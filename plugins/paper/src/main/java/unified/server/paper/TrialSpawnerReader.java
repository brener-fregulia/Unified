package unified.server.paper;

import org.bukkit.ServerTickManager;
import org.bukkit.block.Block;
import org.bukkit.block.TrialSpawner;
import unified.protocol.capability.TrialSpawnerCooldown;
import unified.protocol.server.Extracted;

/**
 * {@code unified:trial_spawner_cooldown} on Paper, through the public API: the block data's trial spawner state and
 * {@link TrialSpawner#getCooldownEnd()}, which Paper 26.3 reads from the same authoritative field as Unified Server
 * Fabric ({@code TrialSpawnerStateData.cooldownEndsAt}, absolute game time; verified in CraftTrialSpawner). Both
 * platforms therefore produce the same revision and snapshot. Normal and ominous spawners are read alike.
 *
 * <p>Read-only: the block state is taken with {@code getState(false)}, a live view without copying the block entity's
 * data, and nothing is ever written back. Main thread only.
 */
final class TrialSpawnerReader {
    private TrialSpawnerReader() {
    }

    static Extracted read(Block block, ServerTickManager ticks) {
        if (!(block.getBlockData() instanceof org.bukkit.block.data.type.TrialSpawner data)) {
            return null;
        }
        if (data.getTrialSpawnerState() != org.bukkit.block.data.type.TrialSpawner.State.COOLDOWN) {
            return of(false, 0, 0, false);
        }
        if (!TrialSpawnerTimer.AVAILABLE) {
            return null; // never offered there (PaperCompanion.available); nothing is made up
        }
        if (!(block.getState(false) instanceof TrialSpawner spawner)) {
            return null;
        }
        // Frozen and not stepping: game time does not advance, so the client must not count down.
        boolean frozen = ticks.isFrozen() && !ticks.isStepping();
        return of(true, block.getWorld().getGameTime(), TrialSpawnerTimer.end(spawner), frozen);
    }

    /** The protocol answer, kept apart from the Bukkit reads so both platforms' encodings can be compared in tests. */
    static Extracted of(boolean coolingDown, long gameTime, long cooldownEndsAt, boolean frozen) {
        if (!coolingDown) {
            return new Extracted(TrialSpawnerCooldown.revision(false, 0, false),
                    TrialSpawnerCooldown.notCoolingDown().encode());
        }
        return new Extracted(TrialSpawnerCooldown.revision(true, cooldownEndsAt, frozen),
                TrialSpawnerCooldown.coolingDown(gameTime, cooldownEndsAt, frozen).encode());
    }
}
