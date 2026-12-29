package unified.server.paper;

import org.bukkit.block.TrialSpawner;

/** The trial spawner timer of Paper's public API, since 1.21.4 (src/noTimer is the form for earlier releases). */
final class TrialSpawnerTimer {
    static final boolean AVAILABLE = true;

    private TrialSpawnerTimer() {
    }

    /** Absolute game time at which the cooldown ends. */
    static long end(TrialSpawner spawner) {
        return spawner.getCooldownEnd();
    }
}
