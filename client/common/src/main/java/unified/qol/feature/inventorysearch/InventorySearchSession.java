package unified.qol.feature.inventorysearch;

import unified.client.LoaderHooks;
import unified.client.era.EraControls;
import unified.client.era.TextBoxes;
import unified.qol.core.gui.ContainerViews;

import unified.qol.core.era.EraGui;
import unified.qol.core.era.EraWidgets;
import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.SpriteIconButton;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.inventory.ResultSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import org.slf4j.LoggerFactory;
import unified.qol.core.item.ClientItemContents;
import unified.qol.core.item.ContainerSearch;
import unified.qol.core.gui.GuiContribution;
import unified.qol.core.gui.GuiRect;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.search.item.ItemSearchResources;

/**
 * Inventory Search's state for one open container screen (inventory-search-v1.md §6): the field, the query, the slot
 * index and the current matches. It lives in the screen object itself ({@link InventorySearchHolder}), so it is
 * dropped with the screen and the query starts empty every time a container opens. Survives a resize (re-init).
 *
 * <p>It never clicks a slot, sends a packet or changes an item; it only draws over slots and reads keys while its own
 * field has focus.
 */
public final class InventorySearchSession {
    /** Non-matching occupied slots: about 55 % dark, so items stay recognizable. */
    static final int DIM = 0x8C101010;
    /** Matching slots: a 1 px frame inside the slot's 16 × 16 item area; slot borders stay untouched. */
    static final int FRAME = 0xFFFFD24A;
    /** Slots matching only through the items inside their container (US2.2): a turquoise frame. */
    static final int NESTED_FRAME = 0xFF3FD7E0;
    /** The depth digit's color, drawn with a shadow in the slot's top-left corner. */
    static final int DEPTH_TEXT = 0xFF8FF3F8;
    private static final Identifier SEARCH_ICON = Identifier.withDefaultNamespace("icon/search");

    private final AbstractContainerScreen<?> screen;
    private final SearchFieldLayout.Kind kind;
    /** The nested-search setting the index was last refreshed with; read while slots are prepared. */
    private boolean nested;
    private final SlotSearchIndex<ItemStack, SlotItem<ItemStack>> index = ItemSearchFields.newIndex(() -> nested);
    private final SlotItemMatcher<ItemStack> matcher = ItemSearchFields.newMatcher();
    private InventorySearchBox field;
    private SpriteIconButton toggle;
    private String text = "";
    private InventoryQuery query = InventoryQuery.EMPTY;
    private SlotMatches matches;
    private SearchQuantities numbers;
    private String language;
    private Preview[] previews = new Preview[0];
    private int[] previousAlias = new int[0];
    /** Opened from the collapsed icon; collapses again when focus leaves an empty field. */
    private boolean expanded;
    private boolean shown;
    /** What layout decided to show; the widgets' own {@code visible} is cleared only during the screen's widget pass. */
    private boolean fieldShown;
    private boolean toggleShown;
    private SearchFieldLayout.Placement placement = SearchFieldLayout.Placement.NONE;
    /** The inputs of the last layout; equal inputs give the same layout, so it is skipped. */
    private List<Object> lastLayoutKey;

    InventorySearchSession(AbstractContainerScreen<?> screen, SearchFieldLayout.Kind kind) {
        this.screen = screen;
        this.kind = kind;
    }

    // ---- Widgets ----

    /** Called after every init (open and resize): the screen dropped its widgets, so they are made again. */
    void attach() {
        Minecraft mc = Minecraft.getInstance();
        boolean wasFocused = field != null && field.isFocused();
        field = new InventorySearchBox(Minecraft.getInstance().font, Component.translatable(InventorySearchTexts.NARRATION));
        field.setHint(Component.translatable(InventorySearchTexts.HINT).withStyle(ChatFormatting.DARK_GRAY));
        field.setValue(text);
        TextBoxes.onText(field, this::onText);
        Component open = Component.translatable(InventorySearchTexts.OPEN);
        toggle = EraControls.named(SpriteIconButton.builder(open, b -> expandAndFocus(), true)
                .sprite(SEARCH_ICON, 10, 10).size(SearchFieldLayout.ICON_SIZE, SearchFieldLayout.ICON_SIZE), open);
        InventoryLayouts.own(field);
        InventoryLayouts.own(toggle);
        List<AbstractWidget> widgets = LoaderHooks.get().widgets(screen);
        widgets.add(field);
        widgets.add(toggle);
        indexBackingSlots(screen.getMenu().slots);
        refresh(mc);
        lastLayoutKey = null; // new widgets
        layout();
        if (wasFocused && shown) {
            focus();
        }
    }

    /** This screen's contribution to the shared layout: visible while the feature is on. */
    GuiContribution contribution() {
        return SearchFieldLayout.contribution(InventorySearchFeature.isActive());
    }

    /**
     * Places the field in its row of the screen's shared layout snapshot (MG3: the same snapshot Inventory Tabs reads),
     * or a collapsed fallback. The snapshot covers the container origin (the recipe book moves it), the screen size,
     * other visible widgets and every contribution; when it and the open-on-request state are unchanged, nothing is
     * recomputed.
     */
    void layout() {
        shown = InventorySearchFeature.isActive();
        var holder = (InventorySearchHolder) screen;
        var snapshot = InventoryLayouts.snapshot(screen, InventorySearchHooks.PROVIDER);
        boolean open = expanded || !text.isEmpty();
        List<Object> key = List.of(snapshot, open, shown);
        if (key.equals(lastLayoutKey)) {
            return;
        }
        lastLayoutKey = key;
        if (!shown || snapshot.of(SearchFieldLayout.ID) == null) {
            fieldShown = false;
            toggleShown = false;
            EraWidgets.setVisible(field, false);
            EraWidgets.setVisible(toggle, false);
            if (field.isFocused()) {
                unfocus();
            }
            return;
        }
        int left = holder.qolUnified$leftPos();
        int top = holder.qolUnified$topPos();
        int width = holder.qolUnified$imageWidth();
        List<GuiRect> obstacles = snapshot.obstacles();
        int titleWidth = kind == SearchFieldLayout.Kind.CONTAINER ? Minecraft.getInstance().font.width(screen.getTitle()) : 0;
        var box = SearchFieldLayout.plan(snapshot.of(SearchFieldLayout.ID), left, top, width, obstacles,
                holder.qolUnified$titleLabelX(), titleWidth);
        placement = box.placement();
        boolean inRow = placement == SearchFieldLayout.Placement.ROW;
        GuiRect onRequest = inRow || !open ? null : SearchFieldLayout.expanded(left, top, width, obstacles,
                holder.qolUnified$titleLabelX(), titleWidth);
        if (inRow) {
            field.setRectangle(box.width(), box.height(), box.x(), box.y());
        } else if (onRequest != null) {
            field.setRectangle(onRequest.width(), onRequest.height(), onRequest.x(), onRequest.y());
        }
        toggle.setPosition(box.x(), box.y());
        fieldShown = shown && (inRow || onRequest != null);
        toggleShown = shown && !fieldShown && placement == SearchFieldLayout.Placement.ICON;
        EraWidgets.setVisible(field, fieldShown);
        EraWidgets.setVisible(toggle, toggleShown);
        if (!fieldShown && field.isFocused()) {
            unfocus();
        }
    }

    /** Whether this session's widgets belong to the screen's current init (see {@link InventorySearchHooks}). */
    boolean attachedTo(AbstractContainerScreen<?> screen) {
        return field != null && LoaderHooks.get().widgets(screen).contains(field);
    }

    // ---- Index ----

    /**
     * Once per client tick: follows slot changes, the language, resource reloads and tag updates (the shared item search
     * generation) and the feature switch.
     */
    void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (shown != InventorySearchFeature.isActive()) {
            layout();
        }
        if (shown) {
            refresh(mc);
            layout(); // the recipe book can move the container between ticks
        }
    }

    // Menu positions that refer to the same storage slot form a chain. Equal items in separate slots still count.
    private void indexBackingSlots(List<Slot> slots) {
        previousAlias = new int[slots.size()];
        java.util.Arrays.fill(previousAlias, -1);
        for (int i = 0; i < slots.size(); i++) {
            Slot slot = slots.get(i);
            for (int j = i - 1; j >= 0; j--) {
                Slot other = slots.get(j);
                if (slot.container == other.container && slot.getContainerSlot() == other.getContainerSlot()) {
                    previousAlias[i] = j;
                    break;
                }
            }
        }
    }

    private void refresh(Minecraft mc) {
        if (!InventorySearchFeature.isActive()) {
            return;
        }
        List<Slot> slots = screen.getMenu().slots;
        nested = InventorySearchFeature.searchInsideContainers();
        if (slots.size() != previousAlias.length) indexBackingSlots(slots);
        if (!mc.getLanguageManager().getSelected().equals(language)) {
            language = mc.getLanguageManager().getSelected();
            numbers = new SearchQuantities(language);
        }
        var context = new Context(language, ItemSearchResources.generation(), nested);
        index.refresh(slots.size(), context, i -> {
            Slot slot = slots.get(i);
            // A parent slot behind a Shulker Box view still counts: one stable parent total (SA3.1).
            if (!ContainerViews.counted(slot) || slot instanceof ResultSlot) return null;
            for (int j = previousAlias[i]; j >= 0; j = previousAlias[j]) {
                if (ContainerViews.counted(slots.get(j))) return null;
            }
            ItemStack stack = slot.getItem();
            return stack.isEmpty() ? null : stack;
        });
        updateMatches();
    }

    private void onText(String value) {
        text = value;
        InventoryQuery next = InventoryQuery.of(value);
        if (!next.equals(query)) {
            query = next;
            refresh(Minecraft.getInstance());
        }
    }

    private void updateMatches() {
        SlotMatches previous = matches;
        try {
            matches = index.matches(query, query.isEmpty(), matcher);
        } catch (RuntimeException e) {
            // A failure in the shared item data leaves V1's own rule (inventory-search-v1.md §4).
            failed(e);
            matches = index.matches(query, query.isEmpty(), (slots, version, q) -> SlotItemMatcher.wordsOnly(slots, q, SlotMarks.forItems(slots)));
        }
        field.setCount(matches, numbers);
        if (matches == previous) return;
        previews = new Preview[index.size()];
        if (matches.active() && nested) {
            for (int i = 0; i < previews.length; i++) {
                var root = index.text(i);
                if (root != null && ClientItemContents.shulkerBox(root.stack()) != null) {
                    previews[i] = new Preview(matches, i, numbers.label(matches.inside(i), matches.partial(i)));
                }
            }
        }
    }

    ContainerSearch.View preview(ItemStack stack) {
        if (!nested || !InventorySearchFeature.searchInsideContainers() || matches == null || !matches.active()) return null;
        var slots = screen.getMenu().slots;
        for (int i = 0; i < previews.length && i < slots.size(); i++) {
            if (previews[i] != null && slots.get(i).getItem() == stack
                    && ItemStack.isSameItemSameComponents(index.text(i).stack(), stack)) return previews[i];
        }
        return null;
    }

    private record Preview(SlotMatches matches, int slot, Component label) implements ContainerSearch.View {
        @Override
        public boolean hasMatches() {
            return matches.inside(slot) > 0;
        }

        @Override
        public void draw(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font, int ordinal, int x, int y) {
            int depth = matches.branchDepth(slot, ordinal);
            mark(graphics, font, x, y, depth == SlotMarks.NONE, depth == 0, depth);
        }
    }

    /**
     * What makes every slot's prepared data stale: the game language, the shared item search generation and the
     * "Search inside containers" setting.
     */
    private record Context(String language, long generation, boolean nested) {
    }

    private static boolean reported;

    private static void failed(RuntimeException e) {
        if (!reported) {
            reported = true;
            LoggerFactory.getLogger("qol_unified").error("Feature {}: item matching failed; using the V1 rule only "
                    + "(logged once)", InventorySearchSettings.ID, e);
        }
    }

    // ---- Input ----

    /** ScreenHooks.allowKey: false consumes the key, so vanilla never sees it. */
    boolean allowKey(KeyEvent event) {
        if (!shown) {
            return true;
        }
        if (field.isFocused()) {
            int key = event.key();
            if (event.isEscape() || key == InputConstants.KEY_RETURN || key == InputConstants.KEY_NUMPADENTER) {
                unfocus();
                return false;
            }
            field.keyPressed(event); // editing keys; printable text arrives through charTyped
            return false; // E, Q, F, 1–9 and every other hotkey type text instead of acting
        }
        if (event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
            switch (RecipeViewers.pressSearchKey()) {
                case INVENTORY_SEARCH -> expandAndFocus();
                case VIEWER_FOCUSED -> { }
                case VIEWER -> {
                    return true;
                }
            }
            return false; // never reaches vanilla's offhand swap (KeyMapping.matches ignores modifiers)
        }
        return true;
    }

    /** ScreenHooks.beforeClick: a click anywhere but the field gives the keyboard back to the inventory. */
    void beforeClick(MouseButtonEvent event) {
        if (field.isFocused() && !field.isMouseOver(event.x(), event.y())) {
            unfocus();
        }
    }

    private void expandAndFocus() {
        expanded = true;
        layout();
        focus();
    }

    private void focus() {
        if (!EraWidgets.visible(field)) {
            return;
        }
        screen.setFocused(field);
        field.setFocused(true);
    }

    private void unfocus() {
        field.setFocused(false);
        if (screen.getFocused() == field) {
            screen.setFocused(null);
        }
        if (text.isEmpty() && expanded) {
            expanded = false;
            layout();
        }
    }

    // ---- Drawing ----

    /**
     * Before the screen draws: vanilla draws container labels after its widgets, so a field over the title row (the
     * expanded icon) would be written over. The two widgets skip the screen's widget pass and are drawn by
     * {@link #drawWidgets} after the labels and slots instead. They are visible again for input right after.
     */
    void beforeScreenDraw() {
        EraWidgets.setVisible(field, false);
        EraWidgets.setVisible(toggle, false);
    }

    /** From ContainerScreenSearchMixin at the end of extractContents: after labels and slots, before tooltips. */
    public void drawWidgets(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        EraWidgets.setVisible(field, fieldShown);
        EraWidgets.setVisible(toggle, toggleShown);
        EraGui.extract(field, graphics, mouseX, mouseY, a);
        EraGui.extract(toggle, graphics, mouseX, mouseY, a);
    }

    /**
     * From ContainerScreenSearchMixin, inside the container's translated pose, after vanilla drew the slots. Direct
     * matches get the yellow frame; slots matching only through their contents the turquoise frame and the smallest
     * matching depth in the top-left corner, clear of the count (bottom right), item bars (bottom) and Shulker
     * Preview's content icon (top right).
     */
    public void drawSlots(GuiGraphicsExtractor graphics, List<Slot> slots) {
        SlotMatches current = matches;
        if (!shown || current == null || !current.active()) {
            return;
        }
        for (int i = 0, n = slots.size(); i < n; i++) {
            Slot slot = slots.get(i);
            if (!slot.isActive()) {
                continue;
            }
            if (current.isDimmed(i)) {
                mark(graphics, null, slot.x, slot.y, true, false, 0);
            } else if (current.isDirect(i)) {
                mark(graphics, null, slot.x, slot.y, false, true, 0);
            } else if (current.isMatch(i)) {
                mark(graphics, Minecraft.getInstance().font, slot.x, slot.y, false, false, current.nestedDepth(i));
            }
        }
    }

    /**
     * One slot's mark at its 16 × 16 item area: dimmed, a direct-match frame, or a nested-match frame with the depth.
     * Also used by the settings comparison.
     */
    static void mark(GuiGraphicsExtractor graphics, net.minecraft.client.gui.Font font, int x, int y, boolean dimmed,
            boolean direct, int depth) {
        if (dimmed) {
            graphics.fill(x, y, x + 16, y + 16, DIM);
        } else if (direct) {
            frame(graphics, x, y, FRAME);
        } else {
            frame(graphics, x, y, NESTED_FRAME);
            graphics.text(font, Integer.toString(depth), x + 1, y + 1, DEPTH_TEXT, true);
        }
    }

    private static void frame(GuiGraphicsExtractor graphics, int x, int y, int color) {
        graphics.fill(x, y, x + 16, y + 1, color);
        graphics.fill(x, y + 15, x + 16, y + 16, color);
        graphics.fill(x, y + 1, x + 1, y + 15, color);
        graphics.fill(x + 15, y + 1, x + 16, y + 15, color);
    }

    // ---- State for tests ----

    public String text() {
        return text;
    }

    public boolean focused() {
        return field.isFocused();
    }

    public boolean fieldVisible() {
        return EraWidgets.visible(field);
    }

    public boolean iconVisible() {
        return EraWidgets.visible(toggle);
    }

    public SearchFieldLayout.Placement placement() {
        return placement;
    }

    public AbstractWidget fieldWidget() {
        return field;
    }

    /** The current matches; null before the first refresh or while the feature is off. */
    public SlotMatches matches() {
        return matches;
    }

    public SlotSearchIndex<ItemStack, SlotItem<ItemStack>> index() {
        return index;
    }
}
