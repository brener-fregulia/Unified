package unified.qol.feature.inventorytabs;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;
import unified.client.LoaderHooks;
import unified.client.era.ClientEra;
import unified.qol.core.era.EraCalls;
import unified.qol.core.era.EraWidgets;
import unified.qol.core.gui.ContainerViews;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.core.item.ContainerSearch;
import unified.qol.mixin.ContainerScreenTabsAccessor;

/**
 * Inventory Tabs for one open parent container (inventory-tabs-v1.md SA3.1). The first tab is the parent itself; one
 * tab follows for each Shulker Box stored directly in the parent's storage, in storage order. Boxes in the player's
 * inventory never get a tab. Selecting a box tab shows that box in place of the parent's grid through
 * {@link ContainerViews}; the parent menu stays the open, authoritative menu and nothing is written here. The row comes
 * from the shared layout snapshot ({@link InventoryLayouts}, MG3); the parent tab is pinned in slot 0 and the box tabs
 * page in the rest of the row.
 */
public final class InventoryTabsSession {
    /** A box tab: its parent menu slot and the exact stack object vanilla synchronized there. */
    public record BoxTab(int slot, ItemStack stack) {
    }

    private final AbstractContainerScreen<?> screen;
    private final ItemStack parentIcon;
    private List<BoxTab> boxes = List.of();
    private TabButton parentButton;
    private final List<TabButton> buttons = new ArrayList<>();
    private TabButton previousButton;
    private TabButton nextButton;
    private TabLayout.Placement placement = TabLayout.HIDDEN_PLACEMENT;
    private int page;
    private int lastSelected = -1;
    private boolean shown;
    /** Whether interactive access was available at the last refresh (a loss is explained once). */
    private boolean available;

    InventoryTabsSession(AbstractContainerScreen<?> screen, ItemStack parentIcon) {
        this.screen = screen;
        this.parentIcon = parentIcon;
    }

    // ---- Lifecycle ----

    /** After every init (open and resize): the screen dropped its widgets, so they are added again. */
    void attach() {
        buttons.clear();
        parentButton = new TabButton(Component.empty(), b -> {
            ContainerViews.clear(screen);
            layout();
        });
        parentButton.slot = TabButton.PARENT;
        parentButton.selection = () -> ContainerViews.active(screen) == null;
        previousButton = new TabButton(Component.translatable(InventoryTabsTexts.PREVIOUS_PAGE), b -> turnPage(-1));
        previousButton.label = "‹";
        nextButton = new TabButton(Component.translatable(InventoryTabsTexts.NEXT_PAGE), b -> turnPage(1));
        nextButton.label = "›";
        add(parentButton);
        add(previousButton);
        add(nextButton);
        refresh();
    }

    /** Whether this session's widgets belong to the screen's current init (see InventoryLayouts' relayout). */
    boolean attachedTo(AbstractContainerScreen<?> screen) {
        return parentButton != null && LoaderHooks.get().widgets(screen).contains(parentButton);
    }

    void tick() {
        refresh();
    }

    /**
     * The parent's direct boxes, in storage order, when interactive Shulker Access is available here (SA3.3); then
     * layout. At most 54 slots read, once per tick. Without access, without an eligible box or with the feature off
     * there is no tab at all (no lone parent tab); Shulker Preview stays as it is. Access lost while a box is shown
     * returns to the parent and says why.
     */
    void refresh() {
        List<BoxTab> next = new ArrayList<>();
        boolean active = InventoryTabsFeature.isActive();
        if (active && screen.getMenu() instanceof ChestMenu menu) {
            for (int i = 0; i < menu.getRowCount() * 9; i++) {
                if (ContainerViews.interactive(screen, i)) next.add(new BoxTab(i, menu.getSlot(i).getItem()));
            }
        }
        ContainerViews.Availability availability = next.isEmpty() ? ContainerViews.Availability.UNAVAILABLE
                : ContainerViews.availability(screen, next.getFirst().slot());
        boolean lost = available && availability == ContainerViews.Availability.UNAVAILABLE && !next.isEmpty();
        available = availability == ContainerViews.Availability.AVAILABLE;
        boxes = available ? List.copyOf(next) : List.of();
        var view = ContainerViews.active(screen);
        if (view != null && boxes.stream().noneMatch(b -> b.slot() == view.boxSlot())) {
            ContainerViews.clear(screen); // the shown box is no longer offered: the parent's own slots, layout, title
            Minecraft mc = Minecraft.getInstance();
            if (lost && mc.player != null) {
                EraCalls.overlayMessage(mc.player, Component.translatable(InventoryTabsTexts.UNAVAILABLE));
            }
        }
        layout();
    }

    // ---- Layout ----

    /** This screen's contribution to the shared layout: visible only while the parent holds a box. */
    GuiContribution contribution() {
        var acc = (ContainerScreenTabsAccessor) screen;
        return TabLayout.contribution(acc.qolUnified$tabsImageWidth(), boxes.size(),
                InventoryTabsFeature.isActive() && !boxes.isEmpty());
    }

    /** Places the tabs in the row the shared snapshot allocated; hidden when it has none (HIDDEN or COLLAPSED). */
    public void layout() {
        if (parentButton == null) {
            return;
        }
        var acc = (ContainerScreenTabsAccessor) screen;
        var snapshot = InventoryLayouts.snapshot(screen, InventoryTabsHooks.PROVIDER);
        boolean wanted = InventoryTabsFeature.isActive() && !boxes.isEmpty();
        placement = wanted ? TabLayout.inRow(snapshot.of(TabLayout.ID), boxes.size()) : TabLayout.HIDDEN_PLACEMENT;
        if (wanted && placement.side() == TabLayout.Side.HIDDEN && unified.qol.core.gui.RecipeViewers.sidesFree()) {
            // No room above (a double chest at a high GUI scale): a column beside the container (SA3.2). With a recipe
            // viewer only when it keeps its side panels clear of the column (RV3); else the row above or nothing.
            placement = TabLayout.beside(acc.qolUnified$tabsLeft(), acc.qolUnified$tabsTop(), parentHeight(),
                    boxes.size());
        }
        shown = placement.side() != TabLayout.Side.HIDDEN;
        if (!shown) {
            ContainerViews.clear(screen); // no tab row, no way back: the parent's own grid
        }
        int capacity = Math.max(0, placement.capacity() - 1);
        boolean paged = shown && TabLayout.paged(boxes.size(), capacity);
        int perPage = shown ? TabLayout.perPage(boxes.size(), capacity) : 0;
        int pages = shown ? TabLayout.pages(boxes.size(), capacity) : 1;
        var view = ContainerViews.active(screen);
        int selected = -1;
        for (int i = 0; view != null && i < boxes.size(); i++) {
            if (boxes.get(i).slot() == view.boxSlot()) selected = i;
        }
        if (shown) {
            // Follow a newly selected box to its page; otherwise keep the page the player turned to.
            page = selected != lastSelected ? TabLayout.pageFor(selected, Math.min(page, pages - 1), boxes.size(),
                    capacity) : Math.max(0, Math.min(page, pages - 1));
            lastSelected = selected;
        }
        boolean joined = shown && placement.side() == TabLayout.Side.ABOVE
                && placement.y() + placement.height() + TabLayout.GAP == acc.qolUnified$tabsTop();
        int from = shown ? page * perPage : 0;
        int visible = shown ? Math.min(perPage, boxes.size() - from) : 0;
        int first = 1 + (paged ? 1 : 0); // slot 0 is the parent, then Previous on a paged row
        while (buttons.size() < visible) {
            TabButton b = new TabButton(Component.empty(), this::press);
            b.selection = () -> {
                var shownView = ContainerViews.active(screen);
                return shownView != null && shownView.boxSlot() == b.slot;
            };
            buttons.add(b);
            add(b);
        }
        int total = boxes.size() + 1;
        EraWidgets.setVisible(parentButton, shown);
        if (shown) {
            parentButton.icon = parentIcon;
            parentButton.joined = joined;
            parentButton.setRectangle(TabLayout.TAB, placement.height(), placement.slotX(0), placement.slotY(0));
            Component title = parentTitle();
            parentButton.setMessage(title);
            parentButton.narration = narration(1, total, title, parentButton.isSelected());
            parentButton.setTooltip(Tooltip.create(title));
        }
        for (int i = 0; i < buttons.size(); i++) {
            TabButton b = buttons.get(i);
            EraWidgets.setVisible(b, i < visible);
            if (!EraWidgets.visible(b)) {
                continue;
            }
            BoxTab t = boxes.get(from + i);
            b.slot = t.slot();
            b.icon = t.stack();
            b.joined = joined;
            b.setRectangle(TabLayout.TAB, placement.height(), placement.slotX(first + i), placement.slotY(first + i));
            ContainerSearch.View search = ContainerSearch.of(t.stack());
            b.matched = search != null && search.hasMatches();
            Component name = t.stack().getHoverName();
            b.setMessage(name);
            b.narration = narration(from + i + 2, total, name, b.isSelected());
            b.setTooltip(null); // the box's own item tooltip is drawn instead
        }
        EraWidgets.setVisible(previousButton, paged);
        EraWidgets.setVisible(nextButton, paged);
        if (paged) {
            Component pageText = Component.translatable(InventoryTabsTexts.PAGE, page + 1, pages);
            pageButton(previousButton, InventoryTabsTexts.PREVIOUS_PAGE, pageText, 1, page > 0);
            pageButton(nextButton, InventoryTabsTexts.NEXT_PAGE, pageText, placement.capacity() - 1,
                    page < pages - 1);
        }
    }

    private static Component narration(int index, int total, Component name, boolean selected) {
        return Component.translatable(InventoryTabsTexts.NARRATION, index, total, name,
                Component.translatable(selected ? InventoryTabsTexts.SELECTED : InventoryTabsTexts.NOT_SELECTED));
    }

    private void pageButton(TabButton b, String key, Component pageText, int slot, boolean active) {
        b.joined = false;
        b.setRectangle(TabLayout.TAB, placement.height(), placement.slotX(slot), placement.slotY(slot));
        b.active = active;
        b.narration = Component.translatable(key).append(", ").append(pageText);
        b.setTooltip(Tooltip.create(Component.translatable(key).append("\n")
                .append(pageText.copy().withStyle(net.minecraft.ChatFormatting.GRAY))));
    }

    /** The parent's actual title (also while a box's title replaces it on screen), readable (SA3.3). */
    public Component parentTitle() {
        Component own = ContainerViews.parentTitle(screen);
        return TabTitles.parent(own != null ? own : screen.getTitle(), parentIcon);
    }

    /** The parent's own image height (a shown box's compact layout keeps the parent's top and placement). */
    private int parentHeight() {
        var rows = ((ChestMenu) screen.getMenu()).getRowCount();
        return 114 + rows * 18;
    }

    /** Adds a tab widget to the screen, marked as a layout row so it is never an obstacle to any row. */
    private void add(TabButton b) {
        InventoryLayouts.own(b);
        LoaderHooks.get().widgets(screen).add(b);
    }

    // ---- Input ----

    private void press(TabButton button) {
        if (!EraWidgets.visible(button) || button.slot < 0) {
            return;
        }
        ContainerViews.show(screen, button.slot);
        Minecraft mc = Minecraft.getInstance();
        if (ClientEra.screen(mc) == screen) {
            layout();
        }
    }

    /** Previous (-1) or Next (+1); stops at either end, never wraps, never reorders. */
    private void turnPage(int delta) {
        int pages = TabLayout.pages(boxes.size(), Math.max(0, placement.capacity() - 1));
        page = Math.max(0, Math.min(pages - 1, page + delta));
        layout();
    }

    // ---- Development tests ----

    public List<BoxTab> boxes() {
        return boxes;
    }

    public boolean shown() {
        return shown;
    }

    public TabLayout.Placement placement() {
        return placement;
    }

    public TabButton parentButton() {
        return parentButton;
    }

    public List<TabButton> visibleButtons() {
        return buttons.stream().filter(b -> EraWidgets.visible(b)).toList();
    }

    public TabButton previousButton() {
        return previousButton;
    }

    public TabButton nextButton() {
        return nextButton;
    }

    public int page() {
        return page;
    }
}
