package unified.qol.feature.effecthud;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Duration baselines (effect-hud-v1.md §3): the lifecycle cases of Minecraft 26.3 effects, tick by tick. */
class EffectDurationTrackerTest {
    private final EffectDurationTracker<String> tracker = new EffectDurationTracker<>();

    /** {@code ticks} client ticks of countdown, observed each tick; returns the last duration. */
    private int tickDown(String key, int from, int ticks, int amplifier) {
        int d = from;
        for (int i = 0; i < ticks; i++) {
            d--;
            tracker.observe(key, d, amplifier);
        }
        return d;
    }

    @Test
    void newEffectStartsFullAndDecreases() {
        tracker.observe("speed", 600, 0);
        assertEquals(1f, tracker.remaining("speed", 600, 0));
        int d = tickDown("speed", 600, 300, 0);
        assertEquals(600, tracker.baseline("speed"), "ordinary decrements keep the baseline");
        assertEquals(0.5f, tracker.remaining("speed", d, 0), 1e-6);
    }

    @Test
    void alreadyActiveWhenJoiningUsesTheFirstObservation() {
        tracker.observe("speed", 240, 0); // applied earlier with 600; the client cannot know
        assertEquals(240, tracker.baseline("speed"));
        assertEquals(1f, tracker.remaining("speed", 240, 0));
    }

    @Test
    void refreshAndExtensionResetTheBaseline() {
        tracker.observe("speed", 600, 0);
        int d = tickDown("speed", 600, 400, 0);
        tracker.observe("speed", 1200, 0); // extended past the original
        assertEquals(1200, tracker.baseline("speed"));
        d = tickDown("speed", 1200, 1000, 0);
        tracker.observe("speed", 400, 0); // refreshed to less than the old baseline, more than what was left
        assertEquals(400, tracker.baseline("speed"));
        assertEquals(1f, tracker.remaining("speed", 400, 0));
    }

    @Test
    void reductionsKeepTheBaseline() {
        tracker.observe("speed", 600, 0);
        tracker.observe("speed", 150, 0);
        assertEquals(600, tracker.baseline("speed"));
        assertEquals(0.25f, tracker.remaining("speed", 150, 0), 1e-6);
    }

    @Test
    void smallIncreasesAreDriftNotRefreshes() {
        tracker.observe("speed", 600, 0);
        tickDown("speed", 600, 300, 0);
        tracker.observe("speed", 302, 0); // a server update 2 ticks behind the client's countdown
        assertEquals(600, tracker.baseline("speed"));
        tracker.observe("speed", 302 + EffectDurationTracker.REFRESH_TOLERANCE + 1, 0);
        assertEquals(323, tracker.baseline("speed"), "more than the tolerance is a refresh");
    }

    @Test
    void driftAboveTheBaselineGrowsIt() {
        tracker.observe("speed", 100, 0);
        tracker.observe("speed", 110, 0);
        assertEquals(110, tracker.baseline("speed"));
        assertEquals(1f, tracker.remaining("speed", 110, 0));
    }

    @Test
    void amplifierChangesStartANewBaseline() {
        tracker.observe("strength", 600, 0);
        tickDown("strength", 600, 200, 0);
        tracker.observe("strength", 300, 1); // replaced by a stronger, shorter effect
        assertEquals(300, tracker.baseline("strength"));
        tickDown("strength", 300, 300 - 1, 1);
        tracker.observe("strength", 100, 0); // the hidden weaker instance takes over with what it had left
        assertEquals(100, tracker.baseline("strength"));
        assertEquals(1f, tracker.remaining("strength", 100, 0));
    }

    @Test
    void beaconRefreshesMakeASawtooth() {
        tracker.observe("haste", 220, 0); // beacon level 1: 11 s, reapplied every 4 s
        for (int cycle = 0; cycle < 3; cycle++) {
            int d = tickDown("haste", 220, 80, 0);
            assertEquals(140f / 220, tracker.remaining("haste", d, 0), 1e-6);
            tracker.observe("haste", 220, 0);
            assertEquals(220, tracker.baseline("haste"));
        }
    }

    @Test
    void infiniteEffectsHaveNoBaseline() {
        tracker.observe("night_vision", EffectDurationTracker.INFINITE, 0);
        assertTrue(EffectDurationTracker.isInfinite(EffectDurationTracker.INFINITE));
        assertEquals(EffectDurationTracker.INFINITE, tracker.baseline("night_vision"));
        tracker.observe("night_vision", 600, 0); // replaced by a finite one
        assertEquals(600, tracker.baseline("night_vision"));
    }

    @Test
    void expiredAndInvalidDurations() {
        tracker.observe("speed", 600, 0);
        assertEquals(0f, tracker.remaining("speed", 0, 0));
        assertEquals(0f, tracker.remaining("speed", -7, 0));
        tracker.observe("speed", 0, 0);
        assertEquals(0, tracker.size(), "an expired effect is forgotten");
        tracker.observe("speed", -5, 0);
        assertEquals(0, tracker.size(), "invalid durations are never tracked");
        assertEquals(1f, tracker.remaining("unseen", 40, 0), "not observed yet: just applied");
    }

    @Test
    void fractionIsClampedAndNeverDividesByZero() {
        assertEquals(0f, EffectDurationTracker.fraction(10, 0));
        assertEquals(0f, EffectDurationTracker.fraction(10, -1));
        assertEquals(1f, EffectDurationTracker.fraction(50, 10));
        assertEquals(0f, EffectDurationTracker.fraction(-3, 10));
    }

    @Test
    void cleanupForgetsRemovedEffectsAndEverythingOnClear() {
        tracker.observe("speed", 600, 0);
        tracker.observe("poison", 300, 0);
        tracker.observe("regeneration", 300, 1);
        tracker.retain(List.of("speed")); // milk, death or /effect clear removed the others
        assertEquals(1, tracker.size());
        assertEquals(0, tracker.baseline("poison"));
        tracker.clear(); // disconnect, world change, feature disabled
        assertEquals(0, tracker.size());
        tracker.observe("speed", 200, 0);
        assertEquals(200, tracker.baseline("speed"), "after re-enabling, the first observation again");
    }
}
