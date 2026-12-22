package unified.qol.core.gui;

import unified.qol.core.era.EraWidgets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import unified.qol.mixin.ContainerScreenLayoutAccessor;

/**
 * The screen side of the modular inventory layout (modular-inventory-gui-v1.md §18, MG3): one coordinated layout per
 * container screen state, shared by every contribution. Features register a {@link Provider} once at client start and
 * never see each other; each reads its own allocation from the same {@link Snapshot}. The snapshot is recomputed only
 * when its inputs change (container origin and width, screen size, obstacles, contributions); when it changes, the
 * other providers are told to place their widgets again, so no two features ever act on different layouts for long.
 *
 * <p>Client thread only. Reads screen geometry and widget bounds; never touches slots, menus, items or packets.
 */
public final class InventoryLayouts {
    /** One feature's part in the layout. */
    public interface Provider {
        /** This feature's contribution on the screen, or null when the feature does not attach to it at all. */
        GuiContribution contribution(AbstractContainerScreen<?> screen);

        /** The screen's snapshot changed: place the widgets again from it. Not called on the provider that asked. */
        void layoutChanged(AbstractContainerScreen<?> screen);
    }

    /** The layout and the facts it was computed from; equal inputs give an equal snapshot. */
    public record Snapshot(GuiLayoutInput input, List<GuiContribution> contributions, GuiLayout layout) {
        /** The allocation of [id], or null when that feature contributed nothing to this screen. */
        public GuiAllocation of(String id) {
            return layout.of(id);
        }

        /** Visible widgets that are not Unified contributions (other mods, vanilla), in screen GUI pixels. */
        public List<GuiRect> obstacles() {
            return input.obstacles();
        }
    }

    private static final List<Provider> PROVIDERS = new ArrayList<>();
    private static final Map<Screen, Snapshot> SNAPSHOTS = new WeakHashMap<>();
    /** Widgets the coordinator places; they are never obstacles to any row (they are rows). */
    private static final Set<AbstractWidget> OWNED = Collections.newSetFromMap(new WeakHashMap<>());
    private static boolean notifying;

    private InventoryLayouts() {
    }

    /** Once per feature at client start. */
    public static void register(Provider provider) {
        Objects.requireNonNull(provider, "provider");
        if (!PROVIDERS.contains(provider)) {
            PROVIDERS.add(provider);
        }
    }

    /** Marks a widget a feature draws inside its allocated row (or its own fallback): not an obstacle. */
    public static void own(AbstractWidget widget) {
        OWNED.add(widget);
    }

    /** Whether a point is over a visible Unified-owned control (MV2.1: such a press is never an outside drop). */
    public static boolean overControl(Screen screen, double x, double y) {
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget w && OWNED.contains(w) && EraWidgets.visible(w)
                    && x >= w.getX() && x < w.getX() + w.getWidth()
                    && y >= w.getY() && y < w.getY() + w.getHeight()) {
                return true;
            }
        }
        return false;
    }

    /**
     * Where a Unified control stands beside the container (Inventory Tabs' column), in screen GUI pixels: the areas a
     * recipe viewer must keep its side panels clear of (RV3). Rows above the container stay within its width, where
     * no viewer draws a panel, and are not reported.
     */
    public static List<GuiRect> sideAreas(AbstractContainerScreen<?> screen) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        int left = acc.qolUnified$layoutLeft();
        int right = left + acc.qolUnified$layoutImageWidth();
        List<GuiRect> out = List.of();
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget w && OWNED.contains(w) && EraWidgets.visible(w)
                    && (w.getX() < left || w.getX() + w.getWidth() > right)) {
                if (out.isEmpty()) {
                    out = new ArrayList<>();
                }
                out.add(new GuiRect(w.getX(), w.getY(), w.getWidth(), w.getHeight()));
            }
        }
        return out;
    }

    /**
     * The screen's current snapshot, recomputed if anything it depends on changed. When it changed, every provider but
     * [requester] is asked to place its widgets again before this returns.
     */
    public static Snapshot snapshot(AbstractContainerScreen<?> screen, Provider requester) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        GuiLayoutInput input = new GuiLayoutInput(screen.width, screen.height, acc.qolUnified$layoutLeft(),
                acc.qolUnified$layoutTop(), acc.qolUnified$layoutImageWidth(), obstacles(screen));
        List<GuiContribution> contributions = new ArrayList<>(PROVIDERS.size());
        for (Provider p : PROVIDERS) {
            GuiContribution c = p.contribution(screen);
            if (c != null) {
                contributions.add(c);
            }
        }
        Snapshot last = SNAPSHOTS.get(screen);
        if (last != null && last.input().equals(input) && last.contributions().equals(contributions)) {
            return last;
        }
        Snapshot next = new Snapshot(input, List.copyOf(contributions),
                InventoryLayoutCoordinator.layout(input, contributions));
        SNAPSHOTS.put(screen, next);
        if (last != null && !last.layout().equals(next.layout()) && !notifying) {
            notifying = true;
            try {
                for (Provider p : PROVIDERS) {
                    if (p != requester) {
                        p.layoutChanged(screen);
                    }
                }
            } finally {
                notifying = false;
            }
        }
        return SNAPSHOTS.get(screen);
    }

    /** Visible screen children that are not owned by a contribution (spec §4: obstacles). */
    private static List<GuiRect> obstacles(Screen screen) {
        List<GuiRect> out = new ArrayList<>();
        for (var child : screen.children()) {
            // 26.4 makes slot groups screen widgets. Their bounding box spans empty space (the player model), and slots
            // were never obstacles: the container geometry keeps contributions out of the slot area, as on 26.3.
            if (child instanceof AbstractWidget w && EraWidgets.visible(w) && w.getWidth() > 0 && w.getHeight() > 0
                    && !EraWidgets.slotGroup(w) && !OWNED.contains(w)) {
                out.add(new GuiRect(w.getX(), w.getY(), w.getWidth(), w.getHeight()));
            }
        }
        return out;
    }
}
