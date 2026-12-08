package unified.qol.feature.inventorytabs;

import org.jspecify.annotations.Nullable;

/** Why a tab click is refused (§6.2), checked before any packet is sent; null means it may be sent. */
public enum Refusal {
    PENDING("pending"),
    CURSOR("cursor"),
    DRAG("drag"),
    SNEAK("sneak"),
    SPECTATOR("spectator"),
    UNAVAILABLE("unavailable");

    private final String key;

    Refusal(String key) {
        this.key = key;
    }

    /** The translation key suffix. */
    public String getKey() {
        return key;
    }

    /**
     * The first reason that applies, in order of the player's ability to fix it. {@code inReach} covers a target that
     * is gone, replaced, in another level or out of the client's block reach. Null when the click may be sent.
     */
    public static @Nullable Refusal check(boolean pending, boolean cursorEmpty, boolean dragging, boolean sneaking,
            boolean spectator, boolean inReach) {
        if (pending) {
            return PENDING;
        }
        if (spectator) {
            return SPECTATOR;
        }
        if (!cursorEmpty) {
            return CURSOR;
        }
        if (dragging) {
            return DRAG;
        }
        if (sneaking) {
            return SNEAK;
        }
        return inReach ? null : UNAVAILABLE;
    }
}
