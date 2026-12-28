package unified.qol.feature.shulkeraccess;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import unified.qol.core.era.EraPose;
import unified.qol.core.era.EraTooltip;
import unified.qol.core.gui.GuiAllocation;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.mixin.ContainerScreenLayoutAccessor;

/**
 * The full 9×3 panel (shulker-access-v1.md §10.3, SA2): its placement, drawing and hit testing. Vanilla slot size
 * (18 px) and the vanilla container look, drawn in code (no copied texture); the only text is the box's own name.
 *
 * <p>Automatic placement, first that fits: right, left (not when the recipe book or another element took it), below,
 * above (above the coordinator's rows), then a popover anchored beside the box. Side placements never cover the
 * parent, its coordinator rows (Inventory Search, Inventory Sort) or other widgets. A popover may cover parent slots;
 * then every input inside it belongs to the panel (Q-SA15). When not even the popover fits, the panel does not open
 * and quick access remains.
 */
final class ShulkerPanel {
    enum Placement {
        RIGHT, LEFT, BELOW, ABOVE, POPOVER
    }

    static final int SLOT = 18;
    static final int PAD = 7;
    static final int TITLE = 11;
    static final int W = PAD * 2 + 9 * SLOT;
    static final int H = PAD + TITLE + 3 * SLOT + PAD;
    static final int GAP = 2;
    private static final int PENDING = 0x80FFD24A;
    private static final int SOURCE = 0xFFFFD24A;

    /** Reads the coordinator's layout without contributing anything. */
    private static final InventoryLayouts.Provider PROBE = new InventoryLayouts.Provider() {
        @Override
        public GuiContribution contribution(AbstractContainerScreen<?> screen) {
            return null;
        }

        @Override
        public void layoutChanged(AbstractContainerScreen<?> screen) {
        }
    };

    final AbstractContainerScreen<?> screen;
    final int boxSlot;
    final Placement placement;
    final GuiRect rect;

    private ShulkerPanel(AbstractContainerScreen<?> screen, int boxSlot, Placement placement, GuiRect rect) {
        this.screen = screen;
        this.boxSlot = boxSlot;
        this.placement = placement;
        this.rect = rect;
    }

    /** The panel for the box at {@code boxSlot}, or {@code null} when not even a popover fits. */
    static ShulkerPanel open(AbstractContainerScreen<?> screen, int boxSlot) {
        for (Placement p : List.of(Placement.RIGHT, Placement.LEFT, Placement.BELOW, Placement.ABOVE)) {
            GuiRect r = side(screen, p);
            if (r != null) {
                return new ShulkerPanel(screen, boxSlot, p, r);
            }
        }
        GuiRect r = popover(screen, boxSlot);
        return r == null ? null : new ShulkerPanel(screen, boxSlot, Placement.POPOVER, r);
    }

    /** The same panel placed again (after a resize or a layout change), or {@code null} if it no longer fits. */
    ShulkerPanel replace() {
        return open(screen, boxSlot);
    }

    static int imageHeight(AbstractContainerScreen<?> screen) {
        if (screen.getMenu() instanceof ChestMenu chest) {
            return 114 + chest.getRowCount() * SLOT;
        }
        return 166;
    }

    /** Everything a side placement must not cover: the container, the coordinator's rows, other obstacles. */
    private static List<GuiRect> blocked(AbstractContainerScreen<?> screen) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        var snap = InventoryLayouts.snapshot(screen, PROBE);
        List<GuiRect> out = new ArrayList<>(snap.input().obstacles());
        for (GuiAllocation a : snap.layout().allocations()) {
            if (a.rect() != null) {
                out.add(a.rect());
            }
        }
        out.add(new GuiRect(acc.qolUnified$layoutLeft(), acc.qolUnified$layoutTop(),
                acc.qolUnified$layoutImageWidth(), imageHeight(screen)));
        return out;
    }

    private static GuiRect side(AbstractContainerScreen<?> screen, Placement p) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        int left = acc.qolUnified$layoutLeft();
        int top = acc.qolUnified$layoutTop();
        int width = acc.qolUnified$layoutImageWidth();
        int height = imageHeight(screen);
        List<GuiRect> blocked = blocked(screen);
        int highest = top;
        for (GuiRect r : blocked) {
            highest = Math.min(highest, r.y());
        }
        // The recipe book (or anything else) pushed the container right of centre: the left is taken (SA1 F8).
        boolean leftTaken = left > (screen.width - width) / 2 + 1;
        GuiRect r = switch (p) {
            case RIGHT -> new GuiRect(left + width + GAP, top, W, H);
            case LEFT -> leftTaken ? null : new GuiRect(left - W - GAP, top, W, H);
            case BELOW -> new GuiRect(left + (width - W) / 2, top + height + GAP, W, H);
            case ABOVE -> new GuiRect(left + (width - W) / 2, highest - H - GAP, W, H);
            default -> null;
        };
        if (r == null || r.x() < 0 || r.y() < 0 || r.x() + r.width() > screen.width
                || r.y() + r.height() > screen.height) {
            return null;
        }
        for (GuiRect b : blocked) {
            if (b.intersects(r)) {
                return null;
            }
        }
        return r;
    }

    /** Beside the box slot, clamped to the window; never over the box itself. */
    private static GuiRect popover(AbstractContainerScreen<?> screen, int boxSlot) {
        if (screen.width < W || screen.height < H) {
            return null;
        }
        var acc = (ContainerScreenLayoutAccessor) screen;
        Slot slot = screen.getMenu().getSlot(boxSlot);
        int bx = acc.qolUnified$layoutLeft() + slot.x;
        int by = acc.qolUnified$layoutTop() + slot.y;
        GuiRect source = new GuiRect(bx - 1, by - 1, SLOT, SLOT);
        int y = Math.clamp(by - H / 2, 0, screen.height - H);
        for (int x : new int[] {bx + SLOT + GAP, bx - W - GAP}) {
            int cx = Math.clamp(x, 0, screen.width - W);
            GuiRect r = new GuiRect(cx, y, W, H);
            if (!r.intersects(source)) {
                return r;
            }
        }
        return null;
    }

    boolean covers(double x, double y) {
        return x >= rect.x() && x < rect.x() + rect.width() && y >= rect.y() && y < rect.y() + rect.height();
    }

    /** The inner slot (0–26) under the point, or -1. */
    int innerAt(double x, double y) {
        int gx = (int) Math.floor(x) - rect.x() - PAD;
        int gy = (int) Math.floor(y) - rect.y() - PAD - TITLE;
        if (gx < 0 || gy < 0 || gx >= 9 * SLOT || gy >= 3 * SLOT) {
            return -1;
        }
        return gy / SLOT * 9 + gx / SLOT;
    }

    ItemStack box() {
        var slots = screen.getMenu().slots;
        return boxSlot < slots.size() ? slots.get(boxSlot).getItem() : ItemStack.EMPTY;
    }

    static NonNullList<ItemStack> contents(ItemStack box) {
        NonNullList<ItemStack> list = NonNullList.withSize(27, ItemStack.EMPTY);
        box.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyInto(list);
        return list;
    }

    void draw(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        int x = rect.x();
        int y = rect.y();
        EraPose.nextLayer(g);
        // Vanilla container look: black rim, white top-left bevel, dark bottom-right bevel, light grey body.
        g.fill(x, y, x + W, y + H, 0xFF000000);
        g.fill(x + 1, y + 1, x + W - 1, y + H - 1, 0xFFFFFFFF);
        g.fill(x + 2, y + 2, x + W - 1, y + H - 1, 0xFF555555);
        g.fill(x + 2, y + 2, x + W - 2, y + H - 2, 0xFFC6C6C6);
        ItemStack box = box();
        g.text(mc.font, box.getHoverName(), x + PAD + 1, y + PAD - 1, 0xFF404040, false);
        NonNullList<ItemStack> items = contents(box);
        int hovered = covers(mouseX, mouseY) ? innerAt(mouseX, mouseY) : -1;
        boolean pending = ShulkerAccessClient.pendingFor(boxSlot);
        var search = unified.qol.core.item.ContainerSearch.of(box);
        int ordinal = 0;
        for (int i = 0; i < 27; i++) {
            int sx = x + PAD + (i % 9) * SLOT;
            int sy = y + PAD + TITLE + (i / 9) * SLOT;
            slot(g, sx, sy);
            ItemStack s = items.get(i);
            if (!s.isEmpty()) {
                g.item(s, sx + 1, sy + 1);
                if (search != null) search.draw(g, mc.font, ordinal++, sx + 1, sy + 1);
                g.itemDecorations(mc.font, s, sx + 1, sy + 1);
            }
            if (i == hovered) {
                g.fill(sx + 1, sy + 1, sx + SLOT - 1, sy + SLOT - 1, 0x80FFFFFF); // vanilla hover highlight
            }
        }
        if (pending) {
            g.fill(x + PAD, y + PAD + TITLE, x + PAD + 9 * SLOT, y + PAD + TITLE + 3 * SLOT, PENDING);
        }
        source(g);
        if (covers(mouseX, mouseY)) {
            // The panel owns the pointer: its item's tooltip, or none (never a covered parent slot's).
            if (hovered >= 0 && !items.get(hovered).isEmpty() && screen.getMenu().getCarried().isEmpty()) {
                EraTooltip.set(g, mc.font, items.get(hovered), mouseX, mouseY);
            } else {
                EraTooltip.none(g, mouseX, mouseY);
            }
        }
    }

    private static void slot(GuiGraphicsExtractor g, int x, int y) {
        g.fill(x, y, x + SLOT, y + SLOT, 0xFFFFFFFF);
        g.fill(x, y, x + SLOT - 1, y + SLOT - 1, 0xFF373737);
        g.fill(x + 1, y + 1, x + SLOT - 1, y + SLOT - 1, 0xFF8B8B8B);
    }

    /** Outlines the source box in the parent, so the panel's owner is unambiguous. */
    private void source(GuiGraphicsExtractor g) {
        var acc = (ContainerScreenLayoutAccessor) screen;
        Slot slot = screen.getMenu().getSlot(boxSlot);
        int x = acc.qolUnified$layoutLeft() + slot.x - 1;
        int y = acc.qolUnified$layoutTop() + slot.y - 1;
        g.outline(x, y, SLOT, SLOT, SOURCE);
    }
}
