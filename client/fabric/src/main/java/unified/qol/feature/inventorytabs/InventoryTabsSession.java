package unified.qol.feature.inventorytabs;

import unified.qol.core.era.EraWidgets;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.mixin.ContainerScreenTabsAccessor;

/**
 * Inventory Tabs for one open screen (inventory-tabs-v1.md §7, §8). Lives as long as the screen object, so tab order
 * and the active tab survive a resize and are dropped when the screen closes. Discovery runs when the screen opens and
 * every {@link #REFRESH_TICKS} ticks, never per frame. The row comes from the screen's shared layout snapshot
 * ({@link InventoryLayouts}, MG3), checked every tick because the recipe book and other mods' widgets can move it; the
 * snapshot is only recomputed when its inputs change.
 */
public final class InventoryTabsSession {
    /** Discovery interval while a screen is open (Q-IT7). */
    public static final int REFRESH_TICKS = 10;

    private final AbstractContainerScreen<?> screen;
    /** The container this screen shows, or null (the player inventory, or a container not opened from a block). */
    private final BlockPos activeKey;
    private final boolean inventory;
    private List<TabTarget> tabs = List.of();
    private final List<TabButton> buttons = new ArrayList<>();
    private TabButton previousButton;
    private TabButton nextButton;
    /** The page last shown on any container screen, so switching keeps the row where it was (§8.1). */
    private static int rememberedPage = -1;
    private TabLayout.Placement placement = TabLayout.HIDDEN_PLACEMENT;
    private int page = -1;
    /** The capacity the current page was chosen for; a resize or another row changes it (§22). */
    private int pageCapacity = -1;
    private int ticks;
    private boolean shown;
    private Refusal lastRefusal;
    private BlockPos lastRefusalKey;
    private long lastScanNanos;

    InventoryTabsSession(AbstractContainerScreen<?> screen, BlockPos activeKey) {
        this.screen = screen;
        this.activeKey = activeKey;
        this.inventory = screen instanceof InventoryScreen;
    }

    // ---- Lifecycle ----

    /** After every init (open and resize): the screen dropped its widgets, so they are added again. */
    void attach() {
        buttons.clear();
        previousButton = new TabButton(Component.translatable(InventoryTabsTexts.PREVIOUS_PAGE), b -> turnPage(-1));
        previousButton.label = "‹";
        nextButton = new TabButton(Component.translatable(InventoryTabsTexts.NEXT_PAGE), b -> turnPage(1));
        nextButton.label = "›";
        add(previousButton);
        add(nextButton);
        refresh();
    }

    /**
     * Whether this session's widgets belong to the screen's current init: during a resize another feature can ask for a
     * relayout before {@link #attach} made the new widgets, and the old ones must not be placed or added again.
     */
    boolean attachedTo(AbstractContainerScreen<?> screen) {
        return previousButton != null && Screens.getWidgets(screen).contains(previousButton);
    }

    void tick() {
        if (++ticks % REFRESH_TICKS == 0 || shown != InventoryTabsFeature.isActive()) {
            refresh();
        } else {
            layout();
        }
    }

    /** Discovery, then layout. */
    void refresh() {
        Minecraft mc = Screens.getMinecraft(screen);
        List<TabTarget> next = new ArrayList<>();
        if (InventoryTabsFeature.isActive() && mc.player != null && mc.level != null && !mc.player.isSpectator()
                && (inventory || activeKey != null)) {
            long start = System.nanoTime();
            List<TabTarget> found = TabDiscovery.scan(mc.level, mc.player);
            lastScanNanos = System.nanoTime() - start;
            // The player tab first, except in creative, whose inventory is another screen; then the containers in
            // world-position order, which does not depend on the open container (§8.1).
            if (!mc.player.isCreative()) {
                next.add(TabTarget.PLAYER);
            }
            next.addAll(found);
        }
        // A bar needs somewhere to go: at least one container besides the current screen.
        boolean anyOther = next.stream().anyMatch(t -> !t.isPlayer() && !t.key().equals(activeKey));
        tabs = anyOther ? List.copyOf(next) : List.of();
        layout();
    }

    // ---- Layout ----

    /** This screen's contribution to the shared layout: visible only while the tabs have somewhere to go. */
    GuiContribution contribution() {
        var acc = (ContainerScreenTabsAccessor) screen;
        return TabLayout.contribution(acc.qolUnified$tabsImageWidth(), tabs.size(),
                InventoryTabsFeature.isActive() && !tabs.isEmpty());
    }

    /** Places the tabs in the row the shared snapshot allocated; hidden when it has none (HIDDEN or COLLAPSED). */
    public void layout() {
        var acc = (ContainerScreenTabsAccessor) screen;
        var snapshot = InventoryLayouts.snapshot(screen, InventoryTabsHooks.PROVIDER);
        boolean wanted = InventoryTabsFeature.isActive() && !tabs.isEmpty();
        placement = wanted ? TabLayout.inRow(snapshot.of(TabLayout.ID), tabs.size()) : TabLayout.HIDDEN_PLACEMENT;
        shown = placement.side() != TabLayout.Side.HIDDEN;
        int capacity = placement.capacity();
        boolean paged = shown && TabLayout.paged(tabs.size(), capacity);
        int perPage = shown ? TabLayout.perPage(tabs.size(), capacity) : 0;
        int pages = shown ? TabLayout.pages(tabs.size(), capacity) : 1;
        if (shown && page < 0) {
            // A new screen: keep the page the last screen showed when it holds this screen's tab.
            page = TabLayout.pageFor(indexOfActive(), rememberedPage, tabs.size(), capacity);
        } else if (shown && capacity != pageCapacity) {
            // Resized, another GUI scale, or a row came or went: keep the same tabs in view where possible.
            page = TabLayout.repage(indexOfActive(), page, pageCapacity, capacity, tabs.size());
        } else if (shown && page >= pages) {
            page = TabLayout.pageFor(indexOfActive(), page, tabs.size(), capacity);
        }
        if (shown) {
            pageCapacity = capacity;
            rememberedPage = page;
        }
        // The selected tab joins the container only when nothing (Inventory Search's row) is between them (Q-GUI4).
        boolean joined = shown && placement.y() + placement.height() + TabLayout.GAP
                == acc.qolUnified$tabsTop();
        int from = shown ? page * perPage : 0;
        int visible = shown ? Math.min(perPage, tabs.size() - from) : 0;
        int first = paged ? 1 : 0; // slot 0 is Previous on a paged row
        while (buttons.size() < visible) {
            TabButton b = new TabButton(Component.empty(), this::press);
            buttons.add(b);
            add(b);
        }
        Minecraft mc = Screens.getMinecraft(screen);
        for (int i = 0; i < buttons.size(); i++) {
            TabButton b = buttons.get(i);
            EraWidgets.setVisible(b, i < visible);
            if (!EraWidgets.visible(b)) {
                continue;
            }
            TabTarget t = tabs.get(from + i);
            b.target = t;
            b.joined = joined;
            b.setRectangle(TabLayout.TAB, placement.height(), placement.slotX(first + i), placement.slotY(0));
            b.icon = t.isPlayer() ? new ItemStack(Items.PLAYER_HEAD) : t.icon();
            b.selected = t.isPlayer() ? inventory : t.key().equals(activeKey);
            b.busy = !t.isPlayer() && t.key().equals(TabSwitcher.pendingKey());
            Component name = name(t);
            b.setMessage(name);
            b.narration = Component.translatable(InventoryTabsTexts.NARRATION, from + i + 1, tabs.size(), name,
                    Component.translatable(b.selected ? InventoryTabsTexts.SELECTED : InventoryTabsTexts.NOT_SELECTED));
            b.setTooltip(Tooltip.create(tooltip(mc, t, name, b.selected)));
        }
        EraWidgets.setVisible(previousButton, paged);
        EraWidgets.setVisible(nextButton, paged);
        if (paged) {
            Component pageText = Component.translatable(InventoryTabsTexts.PAGE, page + 1, pages);
            pageButton(previousButton, InventoryTabsTexts.PREVIOUS_PAGE, pageText, 0, page > 0);
            pageButton(nextButton, InventoryTabsTexts.NEXT_PAGE, pageText, capacity - 1, page < pages - 1);
        }
    }

    private void pageButton(TabButton b, String key, Component pageText, int slot, boolean active) {
        b.joined = false;
        b.setRectangle(TabLayout.TAB, placement.height(), placement.slotX(slot), placement.slotY(0));
        b.active = active;
        b.narration = Component.translatable(key).append(", ").append(pageText);
        b.setTooltip(Tooltip.create(Component.translatable(key).append("\n")
                .append(pageText.copy().withStyle(ChatFormatting.GRAY))));
    }

    /** Adds a tab widget to the screen, marked as a layout row so it is never an obstacle to any row. */
    private void add(TabButton b) {
        InventoryLayouts.own(b);
        Screens.getWidgets(screen).add(b);
    }

    private int indexOfActive() {
        for (int i = 0; i < tabs.size(); i++) {
            TabTarget t = tabs.get(i);
            if (t.isPlayer() ? inventory : t.key().equals(activeKey)) {
                return i;
            }
        }
        return -1;
    }

    private Component name(TabTarget t) {
        return t.isPlayer() ? Component.translatable("container.inventory") : t.name();
    }

    private Component tooltip(Minecraft mc, TabTarget t, Component name, boolean selected) {
        MutableComponent text = name.copy();
        if (!t.isPlayer()) {
            text.append("\n").append(Component.translatable(InventoryTabsTexts.DISTANCE,
                    String.format(java.util.Locale.ROOT, "%.1f", t.distance())).withStyle(ChatFormatting.GRAY));
        }
        if (selected) {
            text.append("\n").append(Component.translatable(InventoryTabsTexts.OPEN_NOW)
                    .withStyle(ChatFormatting.GRAY));
            return text;
        }
        Refusal now = TabSwitcher.quickRefusal(mc, screen);
        if (now == null && lastRefusal != null && java.util.Objects.equals(lastRefusalKey, t.key())) {
            now = lastRefusal;
        }
        if (now != null) {
            text.append("\n").append(Component.translatable(InventoryTabsTexts.refusal(now))
                    .withStyle(ChatFormatting.RED));
        }
        return text;
    }

    // ---- Input ----

    private void press(TabButton button) {
        TabTarget t = button.target;
        if (t == null || !EraWidgets.visible(button)) {
            return;
        }
        boolean selected = t.isPlayer() ? inventory : t.key().equals(activeKey);
        if (selected) {
            return;
        }
        Minecraft mc = Screens.getMinecraft(screen);
        Refusal refusal = TabSwitcher.activate(mc, screen, t);
        lastRefusal = refusal;
        lastRefusalKey = refusal == null ? null : t.key();
        if (refusal == null && !t.isPlayer()) {
            button.busy = true;
        }
        if (mc.gui.screen() == screen) {
            layout();
        }
    }

    /** Previous (-1) or Next (+1); stops at either end, never wraps, never reorders. */
    private void turnPage(int delta) {
        int pages = TabLayout.pages(tabs.size(), placement.capacity());
        page = Math.max(0, Math.min(pages - 1, page + delta));
        rememberedPage = page;
        layout();
    }

    // ---- Development tests ----

    public List<TabTarget> tabs() {
        return tabs;
    }

    public BlockPos activeKey() {
        return activeKey;
    }

    public boolean shown() {
        return shown;
    }

    public TabLayout.Placement placement() {
        return placement;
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

    public long lastScanNanos() {
        return lastScanNanos;
    }

    public Refusal lastRefusal() {
        return lastRefusal;
    }
}
