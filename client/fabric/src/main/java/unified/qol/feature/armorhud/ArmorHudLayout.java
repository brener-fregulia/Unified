package unified.qol.feature.armorhud;

/**
 * Where Armor HUD's four slots go (armor-hud-v1.md §3). Minecraft-free and self-contained, so a future customizable
 * HUD can replace it without touching the renderer.
 *
 * <p>Vanilla 26.3 ({@code Hud.extractItemHotbar}): the hotbar is 182 × 22 at {@code (center − 91, height − 22)}; the
 * offhand slot is a 22-wide slot 7 px outside it, on the side of the player's off arm: left
 * ({@code center − 120 … center − 98}) for a right-handed player, right ({@code center + 98 … center + 120}) for a
 * left-handed one. The strip (4 slots, 82 × 22, the hotbar's own look) goes the same 7 px further out, on the offhand's
 * side, whether the offhand slot is drawn or not, so positions never move. The attack indicator, hearts, armor, food
 * and experience stay inside the hotbar's width or on the other side. If the strip would leave the screen (less than
 * {@link #MARGIN} px), it is not drawn: there is no other free place near the hotbar.
 */
public final class ArmorHudLayout {
    public static final int SLOTS = 4;
    public static final int SLOT = 20;
    public static final int WIDTH = 1 + SLOTS * SLOT + 1;
    public static final int HEIGHT = 22;
    /** The gap vanilla leaves between the hotbar and the offhand slot, reused outside the offhand slot. */
    public static final int GAP = 7;
    public static final int OFFHAND_OUTER = 91 + 29;
    public static final int MARGIN = 2;

    /** The strip's top-left corner, or {@code null} when it does not fit. */
    public record Origin(int x, int y) {
        /** Top-left of the 16 × 16 item in slot {@code i} (0 helmet … 3 boots). */
        public int itemX(int i) {
            return x + 3 + i * SLOT;
        }

        public int itemY() {
            return y + 3;
        }
    }

    private ArmorHudLayout() {
    }

    /**
     * @param offhandOnLeft whether the offhand slot is left of the hotbar (the player's main arm is the right one)
     */
    public static Origin place(int guiWidth, int guiHeight, boolean offhandOnLeft) {
        int center = guiWidth / 2;
        int x = offhandOnLeft ? center - OFFHAND_OUTER - GAP - WIDTH : center + OFFHAND_OUTER + GAP;
        if (x < MARGIN || x + WIDTH > guiWidth - MARGIN || guiHeight < HEIGHT) {
            return null;
        }
        return new Origin(x, guiHeight - HEIGHT);
    }

    /** Widest a durability number may be: a slot's width minus a 5 px gap, so neighbouring numbers stay apart. */
    public static final int NUMBER_ROOM = SLOT - 5;

    /** Scale for a durability number of {@code textWidth} px so it fits {@link #NUMBER_ROOM}. */
    public static float numberScale(int textWidth) {
        return textWidth <= NUMBER_ROOM ? 1f : (float) NUMBER_ROOM / textWidth;
    }
}
