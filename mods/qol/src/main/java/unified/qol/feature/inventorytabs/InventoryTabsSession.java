package unified.qol.feature.inventorytabs;

import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import unified.qol.mixin.ContainerScreenTabsAccessor;

/**
 * Inventory Tabs for one open screen (inventory-tabs-v1.md §7, §8). Lives as long as the screen object, so tab order
 * and the active tab survive a resize and are dropped when the screen closes. Discovery runs when the screen opens and
 * every {@link #REFRESH_TICKS} ticks, never per frame; layout runs every tick because other widgets (the recipe book,
 * the Inventory Search field) can move.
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
    private TabButton pageButton;
    private TabLayout.Placement placement = TabLayout.HIDDEN_PLACEMENT;
    private int page = -1;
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
        pageButton = new TabButton(Component.translatable(InventoryTabsTexts.NEXT_PAGE), b -> nextPage());
        pageButton.label = "›";
        Screens.getWidgets(screen).add(pageButton);
        refresh();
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
            List<BlockPos> order = TabOrder.merge(tabs.stream().filter(t -> !t.isPlayer()).map(TabTarget::key)
                    .toList(), found.stream().map(TabTarget::key).toList());
            // The player tab first, except in creative, whose inventory is another screen.
            if (!mc.player.isCreative()) {
                next.add(TabTarget.PLAYER);
            }
            for (BlockPos key : order) {
                found.stream().filter(t -> t.key().equals(key)).findFirst().ifPresent(next::add);
            }
        }
        // A bar needs somewhere to go: at least one container besides the current screen.
        boolean anyOther = next.stream().anyMatch(t -> !t.isPlayer() && !t.key().equals(activeKey));
        tabs = anyOther ? List.copyOf(next) : List.of();
        layout();
    }

    // ---- Layout ----

    public void layout() {
        var acc = (ContainerScreenTabsAccessor) screen;
        int left = acc.qolUnified$tabsLeft();
        int top = acc.qolUnified$tabsTop();
        int width = acc.qolUnified$tabsImageWidth();
        int height = acc.qolUnified$tabsImageHeight();
        shown = InventoryTabsFeature.isActive() && !tabs.isEmpty();
        boolean bookOpen = inventory && left != (screen.width - width) / 2;
        placement = shown ? TabLayout.place(screen.width, screen.height, left, top, width, height,
                rowEnd(left, top, width), bookOpen, tabs.size()) : TabLayout.HIDDEN_PLACEMENT;
        shown = placement.getSide() != TabLayout.Side.HIDDEN;
        int perPage = shown ? TabLayout.perPage(tabs.size(), placement.getCapacity()) : 0;
        int pages = shown ? TabLayout.pages(tabs.size(), placement.getCapacity()) : 1;
        if (page < 0 || page >= pages) {
            int activeIndex = indexOfActive();
            page = perPage > 0 && activeIndex >= 0 ? Math.min(activeIndex / perPage, pages - 1) : 0;
        }
        int from = page * perPage;
        int visible = shown ? Math.min(perPage, tabs.size() - from) : 0;
        while (buttons.size() < visible) {
            TabButton b = new TabButton(Component.empty(), this::press);
            buttons.add(b);
            Screens.getWidgets(screen).add(b);
        }
        Minecraft mc = Screens.getMinecraft(screen);
        for (int i = 0; i < buttons.size(); i++) {
            TabButton b = buttons.get(i);
            b.visible = i < visible;
            if (!b.visible) {
                continue;
            }
            TabTarget t = tabs.get(from + i);
            b.target = t;
            b.side = placement.getSide();
            b.setPosition(placement.slotX(i), placement.slotY(i));
            b.icon = t.isPlayer() ? new ItemStack(Items.PLAYER_HEAD) : t.icon();
            b.selected = t.isPlayer() ? inventory : t.key().equals(activeKey);
            b.busy = !t.isPlayer() && t.key().equals(TabSwitcher.pendingKey());
            Component name = name(t);
            b.setMessage(name);
            b.narration = Component.translatable(InventoryTabsTexts.NARRATION, from + i + 1, tabs.size(), name,
                    Component.translatable(b.selected ? InventoryTabsTexts.SELECTED : InventoryTabsTexts.NOT_SELECTED));
            b.setTooltip(Tooltip.create(tooltip(mc, t, name, b.selected)));
        }
        pageButton.visible = shown && pages > 1;
        if (pageButton.visible) {
            pageButton.setPosition(placement.slotX(visible), placement.slotY(visible));
            Component pageText = Component.translatable(InventoryTabsTexts.PAGE, page + 1, pages);
            pageButton.narration = pageText;
            pageButton.setTooltip(Tooltip.create(Component.translatable(InventoryTabsTexts.NEXT_PAGE).append("\n")
                    .append(pageText.copy().withStyle(ChatFormatting.GRAY))));
        }
    }

    /** The left end of the first other visible widget in the band above the container (e.g. Inventory Search). */
    private int rowEnd(int left, int top, int width) {
        int end = left + width;
        for (var child : screen.children()) {
            if (child instanceof AbstractWidget w && w.visible && !(w instanceof TabButton)
                    && w.getY() < top && w.getY() + w.getHeight() > top - TabLayout.TAB
                    && w.getX() + w.getWidth() > left && w.getX() < end) {
                end = Math.max(left, w.getX() - TabLayout.GAP);
            }
        }
        return end;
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
        if (t == null || !button.visible) {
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

    private void nextPage() {
        int pages = TabLayout.pages(tabs.size(), placement.getCapacity());
        page = (page + 1) % Math.max(1, pages);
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
        return buttons.stream().filter(b -> b.visible).toList();
    }

    public TabButton pageButton() {
        return pageButton;
    }

    public long lastScanNanos() {
        return lastScanNanos;
    }

    public Refusal lastRefusal() {
        return lastRefusal;
    }
}
