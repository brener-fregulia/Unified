package unified.qol.feature.effecthud;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

/**
 * The duration baseline of each active effect, as Effect HUD's bar needs it (effect-hud-v1.md §3). Minecraft 26.3
 * keeps only an effect's remaining duration ({@code MobEffectInstance.getDuration()}, ticked down by the client every
 * game tick); the duration it was applied with is not kept, so the baseline is the largest duration observed since the
 * effect (at that amplifier) was first seen:
 * <ul>
 *   <li>first observation (newly applied, or already active when joining): the observed duration;</li>
 *   <li>ordinary decrements and reductions: unchanged;</li>
 *   <li>an increase of more than {@link #REFRESH_TOLERANCE} ticks (a refresh or extension, a beacon's periodic
 *       refresh): the new duration;</li>
 *   <li>a smaller increase (client and server tick drift on a packet): the baseline grows to it if needed;</li>
 *   <li>an amplifier change (replacement, or a hidden weaker instance taking over): the new duration;</li>
 *   <li>infinite ({@link #INFINITE}): no baseline.</li>
 * </ul>
 * Effects that are no longer active are forgotten ({@link #retain}). Minecraft-free; keyed by the effect type.
 * Client thread only.
 *
 * @param <K> the effect type (a registry holder in game)
 */
public final class EffectDurationTracker<K> {
    /** Minecraft's infinite duration ({@code MobEffectInstance.INFINITE_DURATION}). */
    public static final int INFINITE = -1;
    /** Increases up to this many ticks are drift between the client's countdown and a server update. */
    public static final int REFRESH_TOLERANCE = 20;

    private record Entry(int baseline, int last, int amplifier) {
    }

    private final Map<K, Entry> entries = new HashMap<>();

    /** Records the effect's current state: once per client tick from the player's active effects. */
    public void observe(K key, int duration, int amplifier) {
        if (duration == INFINITE) {
            entries.put(key, new Entry(INFINITE, INFINITE, amplifier));
            return;
        }
        if (duration <= 0) {
            entries.remove(key); // expired or invalid: nothing to measure against
            return;
        }
        Entry e = entries.get(key);
        int baseline;
        if (e == null || e.amplifier != amplifier || e.last == INFINITE || duration > e.last + REFRESH_TOLERANCE) {
            baseline = duration;
        } else {
            baseline = Math.max(e.baseline, duration);
        }
        entries.put(key, new Entry(baseline, duration, amplifier));
    }

    /**
     * The remaining fraction to draw, 0 to 1: {@code duration} over the baseline. An effect not observed yet, or
     * observed at another amplifier (the frame before the tick that records it), counts as just applied: 1. Invalid
     * durations give 0. Not for infinite effects ({@link #isInfinite}).
     */
    public float remaining(K key, int duration, int amplifier) {
        if (duration <= 0) {
            return 0f;
        }
        Entry e = entries.get(key);
        if (e == null || e.amplifier != amplifier || e.baseline <= 0) {
            return 1f;
        }
        return fraction(duration, e.baseline);
    }

    /** {@code remaining / baseline}, clamped to 0–1; 0 when the baseline is not positive. */
    public static float fraction(int remaining, int baseline) {
        if (baseline <= 0 || remaining <= 0) {
            return 0f;
        }
        return Math.min(1f, (float) remaining / baseline);
    }

    public static boolean isInfinite(int duration) {
        return duration == INFINITE;
    }

    /** The baseline of {@code key}, or 0 when it is not tracked (tests and diagnostics). */
    public int baseline(K key) {
        Entry e = entries.get(key);
        return e == null ? 0 : e.baseline;
    }

    /** Forgets every effect not in {@code active} (expired, removed, death, another player). */
    public void retain(Collection<K> active) {
        entries.keySet().retainAll(active);
    }

    /** Forgets everything (disconnect, world change, feature disabled). */
    public void clear() {
        entries.clear();
    }

    public int size() {
        return entries.size();
    }
}
