package unified.server.runtimetest.sa1;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import unified.qol.core.gui.GuiAllocation;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.mixin.ContainerScreenLayoutAccessor;

/**
 * SA1 DEVELOPMENT-ONLY UI prototype (docs/qol/specifications/shulker-access-v1.md §10): draws the 9×3 contextual panel
 * or the quick-access selector for one Shulker Box slot of an open container screen, so placements can be screenshot
 * and compared. Read-only: it never clicks, sends or changes anything. Original drawing in the vanilla slot convention
 * (no copied texture); 18 px slots; the box's own (vanilla-localized) name is the only text. Placement uses the modular
 * GUI coordinator's snapshot: its obstacles and its placed rows (Inventory Search) are avoided like the container.
 */
public final class PanelPrototype {
    public enum Mode { OFF, RIGHT, LEFT, ABOVE, BELOW, POPOVER, QUICK, AUTO }

    public static volatile Mode mode = Mode.OFF;
    /** Menu slot index of the box to show. */
    public static volatile int boxSlot = 0;
    /** Quick-access selection (0–26), changed by the mouse wheel over the box like a bundle's. */
    public static volatile int selected = 0;
    /** The placement actually drawn last frame (AUTO resolves to one of the others). */
    public static volatile Mode drawn = Mode.OFF;

    static final net.minecraft.resources.Identifier EARLY =
            net.minecraft.resources.Identifier.fromNamespaceAndPath("unified_sa1", "quick_access");
    static final int SLOT = 18;
    static final int PAD = 7;
    static final int TITLE = 11;
    static final int W = PAD * 2 + 9 * SLOT;
    static final int H = PAD + TITLE + 3 * SLOT + PAD;
    static final int GAP = 2;
    private static final InventoryLayouts.Provider PROBE = new InventoryLayouts.Provider() {
        @Override
        public GuiContribution contribution(AbstractContainerScreen<?> screen) {
            return null;
        }

        @Override
        public void layoutChanged(AbstractContainerScreen<?> screen) {
        }
    };

    private PanelPrototype() {
    }

    public static void install() {
        ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
            if (screen instanceof AbstractContainerScreen<?> container) {
                unified.client.LoaderHooks.get().screen(screen).afterExtract(g -> draw(container, g));
                // Finding U2: Mouse Tweaks' wheel transfer (and Inventory Sort) listen on the same short-circuiting event
                // and would move the hovered box first. Quick access must run in an earlier phase, and only when it
                // consumes the wheel (hovering an accessible box); otherwise every other listener runs as before.
                var event = ScreenMouseEvents.allowMouseScroll(screen);
                event.addPhaseOrdering(EARLY, net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
                event.register(EARLY, (s, x, y, h2, v) -> scroll(container, v));
            }
        });
    }

    private static boolean scroll(AbstractContainerScreen<?> screen, double vertical) {
        if (mode != Mode.QUICK || !overBox(screen)) {
            return true;
        }
        int n = Math.max(1, filled(contents(screen)).size());
        selected = Math.floorMod(selected + (vertical < 0 ? 1 : -1), n);
        return false; // consumed, like the bundle's scroll
    }

    static ItemStack box(AbstractContainerScreen<?> screen) {
        var slots = screen.getMenu().slots;
        return boxSlot < slots.size() ? slots.get(boxSlot).getItem() : ItemStack.EMPTY;
    }

    static NonNullList<ItemStack> contents(AbstractContainerScreen<?> screen) {
        NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
        box(screen).getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
        return list;
    }

    static List<Integer> filled(NonNullList<ItemStack> items) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            if (!items.get(i).isEmpty()) out.add(i);
        }
        return out;
    }

    static int imageHeight(AbstractContainerScreen<?> screen) {
        if (screen.getMenu() instanceof ChestMenu chest) return 114 + chest.getRowCount() * SLOT;
        return 166;
    }

    /** The cursor in GUI coordinates (both eras: MouseHandler#getScaledXPos). */
    static int[] mouse(AbstractContainerScreen<?> screen) {
        Minecraft mc = Minecraft.getInstance();
        return new int[] {(int) mc.mouseHandler.getScaledXPos(mc.getWindow()),
                (int) mc.mouseHandler.getScaledYPos(mc.getWindow())};
    }

    static boolean overBox(AbstractContainerScreen<?> screen) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        Slot slot = screen.getMenu().slots.get(boxSlot);
        int[] m = mouse(screen);
        int x = acc.qolUnified$layoutLeft() + slot.x;
        int y = acc.qolUnified$layoutTop() + slot.y;
        return m[0] >= x && m[0] < x + 16 && m[1] >= y && m[1] < y + 16;
    }

    /** Everything the panel must not cover in a side placement: container, coordinator rows, other widgets. */
    static List<GuiRect> blocked(AbstractContainerScreen<?> screen) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        var snap = InventoryLayouts.snapshot(screen, PROBE);
        List<GuiRect> out = new ArrayList<>(snap.input().obstacles());
        for (GuiAllocation a : snap.layout().allocations()) {
            if (a.rect() != null) out.add(a.rect());
        }
        out.add(new GuiRect(acc.qolUnified$layoutLeft(), acc.qolUnified$layoutTop(),
                acc.qolUnified$layoutImageWidth(), imageHeight(screen)));
        return out;
    }

    /** The panel rectangle for a placement, or null when it does not fit without covering anything. */
    static GuiRect place(AbstractContainerScreen<?> screen, Mode m) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        int left = acc.qolUnified$layoutLeft();
        int top = acc.qolUnified$layoutTop();
        int width = acc.qolUnified$layoutImageWidth();
        int height = imageHeight(screen);
        List<GuiRect> blocked = blocked(screen);
        int highest = top;
        for (GuiRect r : blocked) highest = Math.min(highest, r.y());
        // The recipe book (or anything else) pushed the container right of centre: its space is on the left.
        boolean leftTaken = left > (screen.width - width) / 2 + 1;
        GuiRect r = switch (m) {
            case RIGHT -> new GuiRect(left + width + GAP, top, W, H);
            case LEFT -> leftTaken ? null : new GuiRect(left - W - GAP, top, W, H);
            case ABOVE -> new GuiRect(left + (width - W) / 2, highest - H - GAP, W, H);
            case BELOW -> new GuiRect(left + (width - W) / 2, top + height + GAP, W, H);
            default -> null;
        };
        if (r == null || r.x() < 0 || r.y() < 0 || r.x() + r.width() > screen.width
                || r.y() + r.height() > screen.height) {
            return null;
        }
        for (GuiRect b : blocked) {
            if (b.intersects(r)) return null;
        }
        return r;
    }

    /** Popover: next to the box slot, clamped to the screen; it may cover parent slots (that is its cost). */
    static GuiRect popover(AbstractContainerScreen<?> screen) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        Slot slot = screen.getMenu().slots.get(boxSlot);
        int x = acc.qolUnified$layoutLeft() + slot.x + SLOT + GAP;
        int y = acc.qolUnified$layoutTop() + slot.y - H / 2;
        if (x + W > screen.width) x = acc.qolUnified$layoutLeft() + slot.x - W - GAP;
        x = Math.clamp(x, 0, Math.max(0, screen.width - W));
        y = Math.clamp(y, 0, Math.max(0, screen.height - H));
        return new GuiRect(x, y, W, H);
    }

    static Mode resolve(AbstractContainerScreen<?> screen) {
        for (Mode m : new Mode[] {Mode.RIGHT, Mode.LEFT, Mode.BELOW, Mode.ABOVE}) {
            if (place(screen, m) != null) return m;
        }
        return screen.width >= W && screen.height >= H ? Mode.POPOVER : Mode.QUICK;
    }

    private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        Mode m = mode;
        if (m == Mode.OFF || boxSlot >= screen.getMenu().slots.size() || box(screen).isEmpty()) {
            drawn = Mode.OFF;
            return;
        }
        if (m == Mode.AUTO) m = resolve(screen);
        unified.test.era.Strata.next(g);
        if (m == Mode.QUICK) {
            quick(screen, g);
            drawn = m;
            return;
        }
        GuiRect r = m == Mode.POPOVER ? popover(screen) : place(screen, m);
        if (r == null) {
            drawn = Mode.OFF;
            return;
        }
        panel(screen, g, r);
        drawn = m;
    }

    private static void panel(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, GuiRect r) {
        Minecraft mc = Minecraft.getInstance();
        int x = r.x();
        int y = r.y();
        // Vanilla container convention: light grey body, white top-left bevel, dark bottom-right bevel, black rim.
        g.fill(x, y, x + W, y + H, 0xFF000000);
        g.fill(x + 1, y + 1, x + W - 1, y + H - 1, 0xFFFFFFFF);
        g.fill(x + 2, y + 2, x + W - 1, y + H - 1, 0xFF555555);
        g.fill(x + 2, y + 2, x + W - 2, y + H - 2, 0xFFC6C6C6);
        g.text(mc.font, box(screen).getHoverName(), x + PAD + 1, y + PAD - 1, 0xFF404040, false);
        NonNullList<ItemStack> items = contents(screen);
        for (int i = 0; i < 27; i++) {
            int sx = x + PAD + (i % 9) * SLOT;
            int sy = y + PAD + TITLE + (i / 9) * SLOT;
            slot(g, sx, sy);
            ItemStack s = items.get(i);
            if (!s.isEmpty()) {
                g.item(s, sx + 1, sy + 1);
                g.itemDecorations(mc.font, s, sx + 1, sy + 1);
            }
        }
        source(screen, g);
    }

    /** Bundle-like quick access: a tooltip-style strip of the filled slots at the cursor, one selected. */
    private static void quick(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        Minecraft mc = Minecraft.getInstance();
        NonNullList<ItemStack> items = contents(screen);
        List<Integer> filled = filled(items);
        if (filled.isEmpty()) return;
        int cols = Math.min(9, filled.size());
        int rows = (filled.size() + 8) / 9;
        int w = cols * SLOT + 6;
        int h = rows * SLOT + 6 + 12;
        int[] m = mouse(screen);
        int x = Math.clamp(m[0] + 12, 0, Math.max(0, screen.width - w));
        int y = Math.clamp(m[1] - h - 4, 0, Math.max(0, screen.height - h));
        // Vanilla tooltip convention: near-black body, violet gradient rim.
        g.fill(x, y, x + w, y + h, 0xF0100010);
        g.outline(x, y, w, h, 0xFF5000FF);
        int sel = Math.floorMod(selected, filled.size());
        for (int k = 0; k < filled.size(); k++) {
            int sx = x + 3 + (k % 9) * SLOT;
            int sy = y + 3 + (k / 9) * SLOT;
            ItemStack s = items.get(filled.get(k));
            if (k == sel) {
                g.fill(sx, sy, sx + SLOT, sy + SLOT, 0x80FFFFFF);
                g.outline(sx, sy, SLOT, SLOT, 0xFFFFFFFF);
            }
            g.item(s, sx + 1, sy + 1);
            g.itemDecorations(mc.font, s, sx + 1, sy + 1);
        }
        g.text(mc.font, items.get(filled.get(sel)).getHoverName(), x + 3, y + h - 11, 0xFFFFFFFF, true);
        source(screen, g);
    }

    private static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + SLOT, y + SLOT, 0xFFFFFFFF);
        g.fill(x, y, x + SLOT - 1, y + SLOT - 1, 0xFF373737);
        g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0xFF8B8B8B);
    }

    /** Marks the source box slot in the parent so the panel's owner is unambiguous. */
    private static void source(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        Slot slot = screen.getMenu().slots.get(boxSlot);
        int x = acc.qolUnified$layoutLeft() + slot.x - 1;
        int y = acc.qolUnified$layoutTop() + slot.y - 1;
        g.outline(x, y, SLOT, SLOT, 0xFFFFD24A);
    }

    static boolean inventoryScreen(AbstractContainerScreen<?> screen) {
        return screen instanceof InventoryScreen;
    }
}
