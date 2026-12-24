package unified.qol.core.debug;

import java.util.List;

/**
 * Visibility of a Unified debug metric, with vanilla's three mutually exclusive F3 + F6 modes (enhanced-debug-v1.md
 * §6.2): never, only while the F3 overlay is open, or always (also with the overlay closed).
 */
public enum MetricMode {
    OFF("off"),
    OVERLAY("overlay"),
    ALWAYS("always");

    public static final List<String> IDS = List.of("off", "overlay", "always");

    private final String id;

    MetricMode(String id) {
        this.id = id;
    }

    public String id() {
        return id;
    }

    /** The mode with this id; unknown ids are {@link #OFF}. */
    public static MetricMode of(String id) {
        for (MetricMode mode : values()) {
            if (mode.id.equals(id)) {
                return mode;
            }
        }
        return OFF;
    }

    /** Vanilla's rule: ALWAYS shows, OVERLAY shows only while the F3 overlay is open. */
    public boolean shows(boolean overlayOpen) {
        return this == ALWAYS || this == OVERLAY && overlayOpen;
    }
}
