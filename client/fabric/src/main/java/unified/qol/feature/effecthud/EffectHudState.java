package unified.qol.feature.effecthud;

/** The client's tracked effect durations; Minecraft-free so the feature can clear it without loading game classes. */
final class EffectHudState {
    /** Keyed by the effect's registry holder. Client thread only. */
    static final EffectDurationTracker<Object> TRACKER = new EffectDurationTracker<>();

    private EffectHudState() {
    }
}
