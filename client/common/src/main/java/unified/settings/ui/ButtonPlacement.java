package unified.settings.ui;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Where the Options-screen button goes (Q-US4): the first free spot, in the screen's own footer or header bands, that
 * overlaps no existing widget and not the title, at the current size and GUI scale. Pure, so every scale is
 * unit-tested; null if nothing fits (then no button is added rather than covering something).
 */
public final class ButtonPlacement {
    private static final int MARGIN = 5;

    private ButtonPlacement() {
    }

    public static @Nullable Rect choose(int screenWidth, int screenHeight, @Nullable Rect footer, @Nullable Rect title,
            List<Rect> occupied, int width, int height) {
        List<Rect> candidates = new ArrayList<>(4);
        if (footer != null) {
            // Beside the footer's Done button: left first, then right.
            candidates.add(new Rect(footer.x() - MARGIN - width, footer.y(), width, height));
            candidates.add(new Rect(footer.right() + MARGIN, footer.y(), width, height));
        }
        int headerY = Math.max(0, title != null ? title.y() + (title.height() - height) / 2 : MARGIN);
        candidates.add(new Rect(MARGIN, headerY, width, height));
        candidates.add(new Rect(screenWidth - MARGIN - width, headerY, width, height));
        Rect titleBand = title == null ? null
                : new Rect(title.x() - MARGIN, title.y(), title.width() + 2 * MARGIN, title.height());
        for (Rect c : candidates) {
            if (c.x() >= 0 && c.y() >= 0 && c.right() <= screenWidth && c.bottom() <= screenHeight
                    && !overlaps(c, occupied) && (titleBand == null || !titleBand.intersects(c))) {
                return c;
            }
        }
        return null;
    }

    private static boolean overlaps(Rect candidate, List<Rect> occupied) {
        for (Rect r : occupied) {
            if (r.intersects(candidate)) {
                return true;
            }
        }
        return false;
    }
}
