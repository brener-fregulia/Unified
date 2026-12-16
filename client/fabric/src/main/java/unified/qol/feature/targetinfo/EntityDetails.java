package unified.qol.feature.targetinfo;

import java.util.Locale;

/** Entity health rules (target-info-v1.md §0, §7). Owners: {@link TameOwnership}. Pure. */
public final class EntityDetails {
    /** Up to this maximum health (10 hearts) health is drawn as hearts; above it, as numbers. */
    public static final float MAX_HEART_HEALTH = 20.0f;

    private EntityDetails() {
    }

    /**
     * @param hearts whether to draw hearts (else numeric text)
     * @param halves health in half hearts, rounded up like the vanilla HUD (hearts mode)
     * @param maxHalves maximum health in half hearts, rounded up (hearts mode)
     */
    public record Health(boolean hearts, int halves, int maxHalves, String current, String max) {
    }

    public static Health health(float health, float maxHealth) {
        float current = Math.max(0.0f, health);
        float max = Math.max(current, maxHealth);
        boolean hearts = max <= MAX_HEART_HEALTH;
        return new Health(hearts, (int) Math.ceil(current), (int) Math.ceil(max), number(current), number(max));
    }

    /** One decimal at most, without a trailing ".0". */
    static String number(float value) {
        float rounded = Math.round(value * 10.0f) / 10.0f;
        return rounded == Math.rint(rounded) ? Integer.toString((int) rounded)
                : String.format(Locale.ROOT, "%.1f", rounded);
    }

    /** Whether {@code text} has at least one visible character (not empty, not only whitespace/control). */
    public static boolean hasVisibleText(String text) {
        return text != null && text.codePoints().anyMatch(c -> !Character.isWhitespace(c)
                && !Character.isSpaceChar(c) && !Character.isISOControl(c));
    }
}
