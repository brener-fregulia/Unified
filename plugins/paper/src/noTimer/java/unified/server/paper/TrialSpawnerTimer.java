package unified.server.paper;

import org.bukkit.block.TrialSpawner;

/**
 * Paper 1.21.3 and earlier: the public API does not tell when a trial spawner's cooldown ends (src/timer is the form
 * for later releases). The companion then never offers {@code unified:trial_spawner_cooldown}, so the client shows what
 * it shows without a companion; no time is estimated [PO, 2026-12-29].
 */
final class TrialSpawnerTimer {
    static final boolean AVAILABLE = false;

    private TrialSpawnerTimer() {
    }

    static long end(TrialSpawner spawner) {
        throw new UnsupportedOperationException("no trial spawner timer in this Paper API");
    }
}
