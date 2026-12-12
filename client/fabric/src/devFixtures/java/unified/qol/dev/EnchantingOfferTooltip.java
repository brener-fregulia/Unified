package unified.qol.dev;

import java.util.List;
import net.minecraft.network.chat.Component;

/** Development-only holder for the last enchanting table offer tooltip ({@code EnchantmentScreenTooltipCapture}). */
public final class EnchantingOfferTooltip {
    private static volatile List<Component> last;

    private EnchantingOfferTooltip() {
    }

    public static void record(List<Component> lines) {
        last = List.copyOf(lines);
    }

    public static void reset() {
        last = null;
    }

    /** The last tooltip handed to the renderer since {@link #reset()}, or {@code null}. */
    public static List<Component> last() {
        return last;
    }
}
