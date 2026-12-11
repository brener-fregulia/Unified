package unified.settings.ui;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * Where the Options-screen button goes (Q-US4), pure so every size and GUI scale is unit-tested.
 *
 * <p>{@link #betweenRows} is the preferred spot (FR1.1): centered in the free band between the screen's top controls
 * and its main grid, as wide as the grid's first row (the combined vanilla columns), all derived from the screen's
 * actual widgets. {@link #choose} is the fallback: the first free spot in the footer or header bands that overlaps no
 * widget and not the title. Both give null rather than covering something.
 */
public final class ButtonPlacement {
    private static final int MARGIN = 5;
    /** The least free space kept above and below the button inside the band. */
    static final int MIN_GAP = 4;

    private ButtonPlacement() {
    }

    /**
     * The preferred spot: the first free horizontal band, from the top, between two rows of widgets that is tall
     * enough for the button with {@link #MIN_GAP} above and below. The button is centered in that band and takes the
     * horizontal extent of the row just below it (on the vanilla Options screen: between the FOV/Online row and the
     * two-column grid, as wide as both columns). The {@code footer} widget (Done) never starts the row below, so a
     * screen whose grid is missing gives null. Null too when the row is narrower than {@code minWidth}, wider than the
     * screen allows, or the result would overlap any widget.
     */
    public static @Nullable Rect betweenRows(int screenWidth, int screenHeight, @Nullable Rect footer,
            List<Rect> widgets, int minWidth, int height) {
        List<Rect> rows = rows(widgets, footer);
        for (int i = 0; i + 1 < rows.size(); i++) {
            Rect above = rows.get(i);
            Rect below = rows.get(i + 1);
            int gap = below.y() - above.bottom();
            if (gap < height + 2 * MIN_GAP) {
                continue;
            }
            Rect spot = new Rect(below.x(), above.bottom() + (gap - height) / 2, below.width(), height);
            boolean fits = spot.width() >= minWidth && spot.x() >= 0 && spot.right() <= screenWidth
                    && spot.bottom() <= screenHeight && (footer == null || spot.bottom() <= footer.y());
            return fits && !overlaps(spot, widgets) ? spot : null;
        }
        return null;
    }

    /**
     * Rows of widgets, top to bottom: widgets whose vertical extents overlap are merged into one row, whose rectangle is
     * their union. The footer widget is left out; so is anything at or below it.
     */
    static List<Rect> rows(List<Rect> widgets, @Nullable Rect footer) {
        List<Rect> sorted = new ArrayList<>();
        for (Rect r : widgets) {
            if (r.width() > 0 && r.height() > 0 && !r.equals(footer) && (footer == null || r.y() < footer.y())) {
                sorted.add(r);
            }
        }
        sorted.sort(Comparator.comparingInt(Rect::y));
        List<Rect> rows = new ArrayList<>();
        for (Rect r : sorted) {
            Rect last = rows.isEmpty() ? null : rows.getLast();
            if (last != null && r.y() < last.bottom()) {
                int x = Math.min(last.x(), r.x());
                int right = Math.max(last.right(), r.right());
                int bottom = Math.max(last.bottom(), r.bottom());
                rows.set(rows.size() - 1, new Rect(x, last.y(), right - x, bottom - last.y()));
            } else {
                rows.add(r);
            }
        }
        return rows;
    }

    /** The fallback: beside the footer's Done button, then the header corners. */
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

    /**
     * Where the button goes in the screen's widget list so Tab reaches it in reading order: before the first widget
     * (in list order) that starts below it, or on its row to its right; at the end when there is none.
     */
    public static int tabIndex(List<Rect> widgets, Rect button) {
        for (int i = 0; i < widgets.size(); i++) {
            Rect w = widgets.get(i);
            if (w.y() >= button.bottom() || (w.y() < button.bottom() && w.bottom() > button.y() && w.x() >= button.right())) {
                return i;
            }
        }
        return widgets.size();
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
