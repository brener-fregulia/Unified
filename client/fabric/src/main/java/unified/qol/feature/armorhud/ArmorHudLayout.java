package unified.qol.feature.armorhud;

/**
 * Where Armor HUD's four slots and their numbers go (armor-hud-v1.md §6, §10). Minecraft-free and self-contained, so a
 * future customizable HUD can replace it without touching the renderer.
 *
 * <p>Vanilla 26.3 ({@code Hud.extractItemHotbar}): the hotbar is 182 × 22 at {@code (center − 91, height − 22)}; the
 * offhand slot is a 22-wide slot 7 px outside it, on the side of the player's off arm: left
 * ({@code center − 120 … center − 98}) for a right-handed player, right ({@code center + 98 … center + 120}) for a
 * left-handed one. The strip (4 slots, 82 × 22, the hotbar's own look) goes the same 7 px further out, on the offhand's
 * side, whether the offhand slot is drawn or not, so positions never move. The attack indicator, hearts, armor, food
 * and experience stay inside the hotbar's width or on the other side. If the strip would leave the screen (less than
 * {@link #MARGIN} px), it is not drawn: there is no other free place near the hotbar.
 *
 * <p>Numbers (FR1.1) sit above or below the box that is drawn: the strip with slot backgrounds, the item icons without.
 * Below the pieces, the strip is raised just enough for the numbers to end at the screen's bottom edge; the lift
 * depends only on the style, never on which pieces are worn, so the slots do not move as armor changes.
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
    /** The font's line height (vanilla {@code Font.lineHeight}); a number's box is this tall at scale 1. */
    public static final int LINE = 9;
    /** Item icons inside a slot: 16 px, 3 px below the strip's top. */
    public static final int ITEM_INSET = 3;
    public static final int ITEM = 16;

    /**
     * How the strip is drawn: slot backgrounds, numbers shown, numbers below (else above) and their scale (0.5, 0.75 or
     * 1).
     */
    public record Style(boolean backgrounds, boolean numbers, boolean below, float scale) {
        /** The look of FR1 (backgrounds, numbers above at full size), for callers that only need the strip. */
        public static final Style FR1 = new Style(true, false, false, 1f);
    }

    /** The strip's top-left corner, or {@code null} when it does not fit. */
    public record Origin(int x, int y) {
        /** Top-left of the 16 × 16 item in slot {@code i} (0 helmet … 3 boots). */
        public int itemX(int i) {
            return x + ITEM_INSET + i * SLOT;
        }

        public int itemY() {
            return y + ITEM_INSET;
        }
    }

    private ArmorHudLayout() {
    }

    /** As {@link #place(int, int, boolean, Style)} with the FR1 look (numbers, when any, above). */
    public static Origin place(int guiWidth, int guiHeight, boolean offhandOnLeft) {
        return place(guiWidth, guiHeight, offhandOnLeft, Style.FR1);
    }

    /**
     * @param offhandOnLeft whether the offhand slot is left of the hotbar (the player's main arm is the right one)
     */
    public static Origin place(int guiWidth, int guiHeight, boolean offhandOnLeft, Style style) {
        int center = guiWidth / 2;
        int x = offhandOnLeft ? center - OFFHAND_OUTER - GAP - WIDTH : center + OFFHAND_OUTER + GAP;
        int y = guiHeight - HEIGHT - lift(style);
        if (x < MARGIN || x + WIDTH > guiWidth - MARGIN || y < 0) {
            return null;
        }
        return new Origin(x, y);
    }

    /** How far the strip is raised so numbers below the pieces end at the bottom edge (0 for numbers above). */
    public static int lift(Style style) {
        if (!style.numbers() || !style.below()) {
            return 0;
        }
        // Numbers start 1 px under the box: the strip's bottom (y + 22) or the icons' (y + 19).
        int boxBottom = style.backgrounds() ? HEIGHT : ITEM_INSET + ITEM;
        return Math.max(0, boxBottom + 1 + numberHeight(style.scale()) - HEIGHT);
    }

    /** A number's box height at {@code scale}, rounded up to whole GUI pixels. */
    public static int numberHeight(float scale) {
        return (int) Math.ceil(LINE * scale - 1e-4f);
    }

    /** The top of a number's box for the strip at {@code origin}: above or below the drawn box (strip or icons). */
    public static float numberTop(Origin origin, Style style, float scale) {
        int boxTop = style.backgrounds() ? origin.y() : origin.itemY();
        int boxBottom = style.backgrounds() ? origin.y() + HEIGHT : origin.itemY() + ITEM;
        return style.below() ? boxBottom + 1 : boxTop - LINE * scale;
    }

    /** Widest a durability number may be: a slot's width minus a 5 px gap, so neighbouring numbers stay apart. */
    public static final int NUMBER_ROOM = SLOT - 5;

    /** Scale for a durability number of {@code textWidth} px so it fits {@link #NUMBER_ROOM}. */
    public static float numberScale(int textWidth) {
        return numberScale(textWidth, 1f);
    }

    /** The chosen {@code scale}, smaller still when the number at that scale would not fit {@link #NUMBER_ROOM}. */
    public static float numberScale(int textWidth, float scale) {
        return textWidth * scale <= NUMBER_ROOM ? scale : (float) NUMBER_ROOM / textWidth;
    }
}
