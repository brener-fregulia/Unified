package unified.qol.feature.enhancedstats;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.tabs.Tab;
import net.minecraft.client.gui.components.tabs.TabManager;
import net.minecraft.client.gui.components.tabs.TabNavigationBar;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.stats.StatsCounter;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import unified.client.SelectableRow;
import unified.client.era.EraControls;
import unified.client.era.TextBoxes;
import unified.qol.core.era.EraGui;
import unified.qol.core.era.EraTabs;
import unified.qol.core.era.EraTooltip;
import unified.qol.feature.unifiedsearch.UnifiedSearchFeature;
import unified.qol.search.SearchQuery;
import unified.qol.search.item.ItemSearchResources;

/**
 * The enhanced Statistics screen (enhanced-statistics-v1.md §4–§6). A subclass of vanilla's {@link StatsScreen}, so
 * vanilla's update notification ({@code ClientPacketListener.handleAwardStats} calls {@code onStatsUpdated()} on any
 * {@code StatsScreen}) and other mods' {@code instanceof} checks keep working. It keeps vanilla's title, tabs (the
 * same {@link MenuTabBar}, so Ctrl+Tab and Ctrl+1–3 still switch them), loading text and Done button, and adds a
 * toolbar: search, the General unit group, sort key and direction, hide zeros and refresh.
 *
 * <p>Data flow: the opening sends vanilla's single {@code REQUEST_STATS}, exactly as vanilla's {@code init()} does
 * (never again on resize). Each reply rebuilds the rows ({@link StatsReader}) once; search, sorting and filters only
 * rebuild the list's entries; drawing reads prepared strings. The refresh button sends the same request again, at most
 * one at a time and not within {@link #REFRESH_COOLDOWN_MS} of the last one.
 */
public final class EnhancedStatsScreen extends StatsScreen {
    static final String KEY = "qol_unified.enhanced_statistics.";
    static final long REFRESH_COOLDOWN_MS = 2_000;
    /** A request with no reply after this long no longer blocks the refresh button. */
    static final long REPLY_TIMEOUT_MS = 10_000;
    private static final int FOOTER = 33;
    private static final int GAP = 4;
    private static final int MAX_ROW_WIDTH = 420;
    private static final Identifier SORT_UP = Identifier.withDefaultNamespace("statistics/sort_up");
    private static final Identifier SORT_DOWN = Identifier.withDefaultNamespace("statistics/sort_down");
    private static final Identifier HEADER_SLOT = Identifier.withDefaultNamespace("statistics/header");
    private static final Identifier[] COLUMN_SPRITES = {
            Identifier.withDefaultNamespace("statistics/block_mined"),
            Identifier.withDefaultNamespace("statistics/item_broken"),
            Identifier.withDefaultNamespace("statistics/item_crafted"),
            Identifier.withDefaultNamespace("statistics/item_used"),
            Identifier.withDefaultNamespace("statistics/item_picked_up"),
            Identifier.withDefaultNamespace("statistics/item_dropped")};
    private static final int HEADER_COLOR = 0xFFFFD24A;
    private static final int ROW_COLOR = 0xFFFFFFFF;
    private static final int ROW_ALT_COLOR = 0xFFBABABA;
    private static final int MUTED = 0xFF808080;

    private final StatsCounter counter;
    private final StatsPrefs saved;
    private StatsPrefs prefs;
    private StatFormat format;
    private StatsData data;
    private String query = "";
    private SearchQuery typed = SearchQuery.EMPTY;
    /** The search of the current rows: Unified Search's matching while that feature is on (ES2). */
    private StatsSearch search = StatsSearch.EMPTY;
    private StatsSearchIndexes searchIndexes;
    private StatsData searchIndexesData;
    private long searchIndexesGeneration = -1;
    private boolean unifiedSearch = UnifiedSearchFeature.isActive();
    private long searchGeneration = ItemSearchResources.generation();
    private boolean requested;
    private boolean awaitingReply;
    private long lastRequest;
    private boolean initializing;

    private TabNavigationBar tabBar;
    private EditBox searchBox;
    private Button refreshButton;
    private StatsList list;
    private int listTop;
    private int listBottom;

    public EnhancedStatsScreen(Screen lastScreen, StatsCounter stats) {
        super(lastScreen, stats);
        this.counter = stats;
        this.saved = EnhancedStatsFeature.prefs();
        this.prefs = saved;
    }

    // ---- Layout ----

    @Override
    protected void init() {
        format = new StatFormat(StatFormat.locale(minecraft.getLanguageManager().getSelected()),
                (unit, number) -> I18n.get(KEY + "unit." + unit, number));
        TabManager tabManager = EraTabs.manager(this::addRenderableWidget, this::removeWidget, this::onTabSelected);
        tabBar = EraTabs.bar(tabManager, width, Component.translatable("stat.generalButton"),
                Component.translatable("stat.itemsButton"), Component.translatable("stat.mobsButton"));
        addRenderableWidget(tabBar);
        initializing = true;
        tabBar.selectTab(prefs.tab().ordinal(), false);
        initializing = false;

        int rowWidth = rowWidth();
        int x0 = (width - rowWidth) / 2;
        int y = tabBar.getRectangle().bottom() + GAP;
        StatsTab tab = prefs.tab();
        TabView view = prefs.view(tab);

        // Controls right of the search box, in order; widths fixed, search takes what is left.
        var controls = new ArrayList<AbstractWidget>();
        if (tab == StatsTab.GENERAL) {
            controls.add(EraControls.<UnitGroup>cycle(g -> Component.translatable(KEY + "group." + g.id()),
                            view.group(),
                        List.of(UnitGroup.values())).displayOnlyValue()
                    .withTooltip(g -> Tooltip.create(Component.translatable(KEY + "group")))
                    .create(0, 0, 82, 20, Component.translatable(KEY + "group"),
                            (b, g) -> update(prefs.withView(StatsTab.GENERAL, prefs.view(StatsTab.GENERAL)
                                    .withGroup(g)))));
        }
        controls.add(EraControls.<SortKey>cycle(k -> Component.translatable(KEY + "sort." + k.id()), view.sort(),
                        tab.sorts()).displayOnlyValue()
                .withTooltip(k -> Tooltip.create(Component.translatable(KEY + "sort")))
                .create(0, 0, 86, 20, Component.translatable(KEY + "sort"), (b, k) -> sortBy(k, view.descending())));
        controls.add(Button.builder(Component.literal(view.descending() ? "↓" : "↑"),
                        b -> sortBy(prefs.view(prefs.tab()).sort(), !prefs.view(prefs.tab()).descending()))
                .tooltip(Tooltip.create(Component.translatable(KEY + (view.descending() ? "descending" : "ascending"))))
                .bounds(0, 0, 20, 20).build());
        controls.add(EraControls.<Boolean>cycle(h -> Component.translatable(KEY + (h ? "zeros.hidden"
                        : "zeros.shown")), prefs.hideZeros(),
                        List.of(false, true)).displayOnlyValue()
                .withTooltip(h -> Tooltip.create(Component.translatable(KEY + "zeros.tooltip")))
                .create(0, 0, 76, 20, Component.translatable(KEY + "zeros.tooltip"),
                        (b, h) -> update(prefs.withHideZeros(h))));
        refreshButton = Button.builder(Component.literal("⟳"), b -> refresh())
                .tooltip(Tooltip.create(Component.translatable(KEY + "refresh")))
                .bounds(0, 0, 20, 20).build();
        controls.add(refreshButton);

        int controlsWidth = controls.stream().mapToInt(AbstractWidget::getWidth).sum() + GAP * controls.size();
        int searchWidth = rowWidth - controlsWidth;
        boolean twoRows = searchWidth < 110;
        if (twoRows) {
            searchWidth = rowWidth;
        }
        searchBox = new EditBox(font, x0, y, searchWidth, 20, Component.translatable(KEY + "search"));
        searchBox.setHint(Component.translatable(KEY + "search_hint").withStyle(ChatFormatting.DARK_GRAY));
        searchBox.setMaxLength(64);
        searchBox.setValue(query);
        TextBoxes.onText(searchBox, this::onSearch);
        addRenderableWidget(searchBox);
        int x = twoRows ? x0 + (rowWidth - (controlsWidth - GAP)) / 2 : x0 + searchWidth + GAP;
        if (twoRows) {
            y += 20 + GAP;
        }
        for (AbstractWidget control : controls) {
            control.setPosition(x, y);
            addRenderableWidget(control);
            x += control.getWidth() + GAP;
        }
        y += 20 + GAP;

        listTop = y;
        listBottom = height - FOOTER;
        int itemHeight = tab == StatsTab.ITEMS ? 20 : 14;
        list = addRenderableWidget(new StatsList(minecraft, width, Math.max(itemHeight, listBottom - listTop), listTop,
                itemHeight, rowWidth));
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
                .bounds(width / 2 - 100, height - FOOTER + 6, 200, 20).build());

        if (!requested) {
            requested = true;
            request();
        }
        updateRefreshButton();
        rebuildEntries(false);
    }

    private int rowWidth() {
        return Math.min(MAX_ROW_WIDTH, width - 16);
    }

    @Override
    protected void repositionElements() {
        rebuildWidgets();
    }

    private void onTabSelected(Tab tab) {
        if (initializing || tabBar == null) {
            return;
        }
        StatsTab selected = StatsTab.values()[EraTabs.index(tabBar, tab)];
        if (selected != prefs.tab()) {
            prefs = prefs.withTab(selected);
            rebuildWidgets();
            setFocused(searchBox);
        }
    }

    // ---- State changes ----

    private void onSearch(String value) {
        query = value;
        SearchQuery next = SearchQuery.of(value);
        if (!next.equals(typed)) {
            typed = next;
            rebuildEntries(false);
        }
    }

    private void sortBy(SortKey key, boolean descending) {
        StatsTab tab = prefs.tab();
        update(prefs.withView(tab, prefs.view(tab).withSort(key, descending)));
        rebuildWidgets(); // the sort and direction buttons show the new state
    }

    private void update(StatsPrefs next) {
        prefs = next;
        rebuildEntries(false);
    }

    /** Vanilla's update notification: a statistics packet arrived (the first one ends "Retrieving statistics..."). */
    @Override
    public void onStatsUpdated() {
        awaitingReply = false;
        data = StatsReader.read(counter, format);
        updateRefreshButton();
        rebuildEntries(true);
    }

    private void refresh() {
        if (canRefresh()) {
            request();
            updateRefreshButton();
        }
    }

    /** Vanilla's own request; the server answers with the statistics that changed since its last answer. */
    private void request() {
        awaitingReply = true;
        lastRequest = Util.getMillis();
        if (minecraft.getConnection() != null) {
            minecraft.getConnection().send(new ServerboundClientCommandPacket(
                    ServerboundClientCommandPacket.Action.REQUEST_STATS));
        }
    }

    boolean canRefresh() {
        long since = Util.getMillis() - lastRequest;
        return data != null && since >= REFRESH_COOLDOWN_MS && (!awaitingReply || since >= REPLY_TIMEOUT_MS);
    }

    private void updateRefreshButton() {
        if (refreshButton != null) {
            refreshButton.active = canRefresh();
        }
    }

    @Override
    public void tick() {
        super.tick();
        updateRefreshButton();
        followSearchChanges();
    }

    /**
     * Live changes (ES2): Unified Search switched on or off, or the shared search data advanced (a language or resource
     * reload, synchronised tags). A reload re-reads the rows from the counter already held, so their names follow the
     * language; nothing is requested from the server.
     */
    private void followSearchChanges() {
        boolean unified = UnifiedSearchFeature.isActive();
        long generation = ItemSearchResources.generation();
        if (unified == unifiedSearch && generation == searchGeneration) {
            return;
        }
        boolean reloaded = generation != searchGeneration;
        unifiedSearch = unified;
        searchGeneration = generation;
        if (data != null) {
            if (reloaded) {
                data = StatsReader.read(counter, format);
            }
            rebuildEntries(true);
        }
    }

    /** The current search: Unified Search's data is prepared once per data or generation, not per keystroke. */
    private StatsSearch currentSearch() {
        if (typed.isEmpty() || data == null || !UnifiedSearchFeature.isActive()) {
            return StatsSearch.of(query, null);
        }
        long generation = ItemSearchResources.generation();
        if (searchIndexes == null || searchIndexesData != data || searchIndexesGeneration != generation) {
            searchIndexes = StatsSearchTerms.build(data, ItemSearchResources.language());
            searchIndexesData = data;
            searchIndexesGeneration = generation;
        }
        return StatsSearch.of(query, searchIndexes);
    }

    @Override
    public void removed() {
        if (!prefs.equals(saved)) {
            EnhancedStatsHooks.save(prefs);
        }
        super.removed();
    }

    // ---- Keys ----

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_F && event.hasControlDownWithQuirk()) {
            setFocused(searchBox);
            return true;
        }
        if (event.isEscape() && searchBox.isFocused() && !query.isEmpty()) {
            searchBox.setValue(""); // the first Escape clears the search, the next one closes
            return true;
        }
        if (tabBar != null && EraTabs.shortcut(tabBar, event)) {
            return true;
        }
        return super.keyPressed(event);
    }

    // ---- Entries ----

    private void rebuildEntries(boolean keepScroll) {
        if (list == null) {
            return;
        }
        double scroll = list.scrollAmount();
        search = currentSearch();
        var rows = new ArrayList<Row>();
        if (data != null) {
            StatsTab tab = prefs.tab();
            TabView view = prefs.view(tab);
            switch (tab) {
                case GENERAL -> {
                    if (search.isEmpty() && view.group() == UnitGroup.ALL) {
                        rows.add(new HeaderRow(Component.translatable(KEY + "totals")));
                        rows.add(new ValueRow(Component.translatable(KEY + "total.movement").getString(),
                                total(data.movement(), StatUnit.DISTANCE), true));
                        rows.add(new ValueRow(Component.translatable(KEY + "total.blocks_mined").getString(),
                                total(data.blocksMined(), StatUnit.COUNT), true));
                    }
                    for (GeneralSection section : StatsView.general(data.general(), search, view.sort(),
                            view.descending(), prefs.hideZeros(), view.group())) {
                        rows.add(new HeaderRow(Component.translatable(KEY + "group.header." + section.unit().id())));
                        for (GeneralStat stat : section.rows()) {
                            rows.add(new ValueRow(stat.name(), stat.formatted(), false));
                        }
                    }
                }
                case ITEMS -> {
                    rows.add(new ItemHeaderRow());
                    rows.add(new ItemTotalRow());
                    for (ItemStat stat : StatsView.items(data.items(), search, view.sort(), view.descending(),
                            prefs.hideZeros())) {
                        rows.add(new ItemRow(stat));
                    }
                }
                case MOBS -> {
                    rows.add(new MobHeaderRow());
                    rows.add(new MobRow(Component.translatable(KEY + "total.mobs").getString(),
                            total(data.killed(), StatUnit.COUNT), total(data.killedBy(), StatUnit.COUNT), true));
                    for (MobStat stat : StatsView.mobs(data.mobs(), search, view.sort(), view.descending(),
                            prefs.hideZeros())) {
                        rows.add(new MobRow(stat.name(), stat.killedText(), stat.killedByText(), false));
                    }
                }
            }
        }
        for (int i = 0; i < rows.size(); i++) {
            rows.get(i).index = i;
        }
        list.replaceEntries(rows);
        list.setScrollAmount(keepScroll ? scroll : 0);
    }

    /** Sets the current tab's view through the toolbar's own path (tests; same effect as its buttons). */
    public void setView(TabView view) {
        update(prefs.withView(prefs.tab(), view));
        rebuildWidgets();
    }

    /** Sets hide zeros through the toolbar's own path (tests). */
    public void setHideZeros(boolean hide) {
        update(prefs.withHideZeros(hide));
        rebuildWidgets();
    }

    /** How many entries the list shows (headers and totals included), for tests. */
    public int entryCount() {
        return list == null ? 0 : list.children().size();
    }

    /** The visible rows' main text, in order, for tests. */
    public List<String> rowNames() {
        var out = new ArrayList<String>();
        if (list != null) {
            for (Row row : list.children()) {
                out.add(row.name());
            }
        }
        return out;
    }

    public StatsData data() {
        return data;
    }

    public StatsPrefs prefs() {
        return prefs;
    }

    public EditBox searchBox() {
        return searchBox;
    }

    public Button refreshButton() {
        return refreshButton;
    }

    private String total(StatTotal total, StatUnit unit) {
        String value = format.format(unit, total.sum());
        return total.saturated() ? I18n.get(KEY + "at_least", value) : value;
    }

    // ---- Drawing ----

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractRenderState(graphics, mouseX, mouseY, a);
        int middle = (listTop + listBottom) / 2;
        if (data == null) {
            graphics.centeredText(font, Component.translatable("multiplayer.downloadingStats"), width / 2, middle,
                    ROW_COLOR);
        } else if (list != null && list.children().stream().noneMatch(Row::content)) {
            Component empty = search.isEmpty() ? Component.translatable("gui.stats.none_found")
                    : Component.translatable(KEY + "no_match", query.strip());
            graphics.centeredText(font, empty, width / 2, middle, MUTED);
        }
    }

    @Override
    protected void extractMenuBackground(GuiGraphicsExtractor graphics) {
        int header = tabBar == null ? 24 : tabBar.getRectangle().bottom();
        EraGui.blit(graphics, CreateWorldScreen.TAB_HEADER_BACKGROUND, 0, 0, 0.0F, 0.0F, width,
                header, 16, 16);
        extractMenuBackground(graphics, 0, header, width, height);
    }

    // ---- The list ----

    private final class StatsList extends ObjectSelectionList<Row> {
        private final int rowWidth;

        StatsList(Minecraft minecraft, int width, int height, int y, int itemHeight, int rowWidth) {
            super(minecraft, width, height, y, itemHeight);
            this.rowWidth = rowWidth;
        }

        @Override
        public int getRowWidth() {
            return rowWidth;
        }

        /** Protected in Minecraft 1.21.1. */
        @Override
        public void replaceEntries(java.util.Collection<Row> rows) {
            super.replaceEntries(rows);
        }
    }

    private abstract class Row extends SelectableRow<Row> {
        /** Position in the list, set when the entries are built (alternating row colors without a lookup). */
        int index;

        /** The row's main text (name or header), for narration and tests. */
        abstract String name();

        /** Whether this is a statistic row (not a header or total). */
        boolean content() {
            return false;
        }

        int color() {
            return index % 2 == 0 ? ROW_COLOR : ROW_ALT_COLOR;
        }

        int textY() {
            return getContentYMiddle() - font.lineHeight / 2;
        }
    }

    private final class HeaderRow extends Row {
        private final Component title;

        HeaderRow(Component title) {
            this.title = title;
        }

        @Override
        String name() {
            return title.getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            graphics.text(font, title, getContentX() + 2, textY(), HEADER_COLOR);
        }

        @Override
        public Component getNarration() {
            return title;
        }
    }

    /** General: a name and its formatted value; [total] rows are the exact sums. */
    private final class ValueRow extends Row {
        private final String name;
        private final String value;
        private final boolean total;

        ValueRow(String name, String value, boolean total) {
            this.name = name;
            this.value = value;
            this.total = total;
        }

        @Override
        String name() {
            return name;
        }

        @Override
        boolean content() {
            return !total;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int color = total ? HEADER_COLOR : color();
            String fitted = font.plainSubstrByWidth(name, getContentWidth() - font.width(value) - 12);
            graphics.text(font, fitted, getContentX() + 2, textY(), color);
            graphics.text(font, value, getContentRight() - font.width(value) - 4, textY(), color);
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", name + " " + value);
        }
    }

    // ---- Items ----

    private static final int COLUMN_WIDTH = 42;

    /** The right edge of an Items column inside a row. */
    private int columnRight(Row row, int column) {
        return row.getContentRight() - 4 - (ItemColumn.ENTRIES.size() - 1 - column) * COLUMN_WIDTH;
    }

    /** The space left of the first column, for the name (0 when too narrow to show names). */
    private int nameWidth(Row row) {
        int width = columnRight(row, 0) - COLUMN_WIDTH - (row.getContentX() + 22);
        return width >= 40 ? width : 0;
    }

    private final class ItemHeaderRow extends Row {
        @Override
        String name() {
            return "";
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            TabView view = prefs.view(StatsTab.ITEMS);
            if (nameWidth(this) > 0) {
                graphics.text(font, Component.translatable(KEY + "column.name"), getContentX() + 22, textY(),
                        view.sort() == SortKey.NAME ? HEADER_COLOR : ROW_ALT_COLOR);
            }
            for (int c = 0; c < COLUMN_SPRITES.length; c++) {
                int x = columnRight(this, c) - 18;
                EraGui.sprite(graphics, HEADER_SLOT, x, getContentY() + 1, 18, 18);
                EraGui.sprite(graphics, COLUMN_SPRITES[c], x, getContentY() + 1, 18, 18);
                if (view.sort().column() == ItemColumn.ENTRIES.get(c)) {
                    EraGui.sprite(graphics, view.descending() ? SORT_DOWN : SORT_UP,
                            x - 18, getContentY() + 1, 18, 18);
                }
                if (mouseX >= x && mouseX < x + 18 && mouseY >= getContentY() && mouseY < getContentY() + 20) {
                    EraTooltip.set(graphics, font, Component.translatable(KEY + "sort."
                            + ItemColumn.ENTRIES.get(c).id()), mouseX, mouseY);
                }
            }
        }

        /** A click on a column sorts by it: first descending, then ascending (the name column: A→Z, then Z→A). */
        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            SortKey key = SortKey.NAME;
            for (int c = 0; c < COLUMN_SPRITES.length; c++) {
                int x = columnRight(this, c) - 18;
                if (event.x() >= x && event.x() < x + 18) {
                    key = SortKey.byId(ItemColumn.ENTRIES.get(c).id());
                }
            }
            TabView view = prefs.view(StatsTab.ITEMS);
            boolean descending = key == view.sort() ? !view.descending() : key != SortKey.NAME;
            sortBy(key, descending);
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.translatable(KEY + "sort");
        }
    }

    private final class ItemTotalRow extends Row {
        @Override
        String name() {
            return Component.translatable(KEY + "total.items").getString();
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int nameWidth = nameWidth(this);
            if (nameWidth > 0) {
                graphics.text(font, font.plainSubstrByWidth(name(), nameWidth), getContentX() + 22, textY(),
                        HEADER_COLOR);
            }
            for (ItemColumn column : ItemColumn.ENTRIES) {
                String text = total(data.itemTotal(column), StatUnit.COUNT);
                graphics.text(font, text, columnRight(this, column.ordinal()) - font.width(text), textY(),
                        HEADER_COLOR);
            }
        }

        @Override
        public Component getNarration() {
            return Component.literal(name());
        }
    }

    private final class ItemRow extends Row {
        private final ItemStat stat;

        ItemRow(ItemStat stat) {
            this.stat = stat;
        }

        @Override
        String name() {
            return stat.name();
        }

        @Override
        boolean content() {
            return true;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int x = getContentX();
            int y = getContentY();
            EraGui.sprite(graphics, Identifier.withDefaultNamespace("container/slot"), x, y,
                    18, 18);
            ItemStack icon = (ItemStack) stat.payload();
            if (icon != null && !icon.isEmpty()) {
                graphics.fakeItem(icon, x + 1, y + 1);
            }
            int color = color();
            int nameWidth = nameWidth(this);
            if (nameWidth > 0) {
                graphics.text(font, font.plainSubstrByWidth(stat.name(), nameWidth), x + 22, textY(),
                        stat.blockOnly() ? MUTED : color);
            }
            for (ItemColumn column : ItemColumn.ENTRIES) {
                String text = stat.formatted(column);
                graphics.text(font, text, columnRight(this, column.ordinal()) - font.width(text), textY(), color);
            }
            if (mouseX >= x && mouseX < x + 18 && mouseY >= y && mouseY < y + 18) {
                if (stat.blockOnly() || icon == null || icon.isEmpty()) {
                    EraTooltip.set(graphics, font, Component.translatable(KEY + "block_only", stat.name()), mouseX,
                            mouseY);
                } else {
                    EraTooltip.set(graphics, font, icon, mouseX, mouseY);
                }
            }
        }

        @Override
        public Component getNarration() {
            var parts = new StringBuilder(stat.name());
            for (ItemColumn column : ItemColumn.ENTRIES) {
                parts.append(", ").append(I18n.get(KEY + "sort." + column.id())).append(' ')
                        .append(stat.formatted(column));
            }
            return Component.translatable("narrator.select", parts.toString());
        }
    }

    // ---- Mobs ----

    private static final int MOB_COLUMN = 80;

    private final class MobHeaderRow extends Row {
        @Override
        String name() {
            return "";
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            TabView view = prefs.view(StatsTab.MOBS);
            header(graphics, Component.translatable(KEY + "column.name"), getContentX() + 2, false,
                    view.sort() == SortKey.NAME, view.descending());
            header(graphics, Component.translatable(KEY + "sort.killed"), getContentRight() - 4 - MOB_COLUMN, true,
                    view.sort() == SortKey.KILLED, view.descending());
            header(graphics, Component.translatable(KEY + "sort.killed_by"), getContentRight() - 4, true,
                    view.sort() == SortKey.KILLED_BY, view.descending());
        }

        private void header(GuiGraphicsExtractor graphics, Component text, int x, boolean rightAligned, boolean active,
                boolean descending) {
            Component shown = active ? Component.empty().append(text).append(descending ? " ↓" : " ↑") : text;
            int left = rightAligned ? x - font.width(shown) : x;
            graphics.text(font, shown, left, textY(), active ? HEADER_COLOR : ROW_ALT_COLOR);
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            int right = getContentRight() - 4;
            SortKey key = event.x() > right - MOB_COLUMN ? SortKey.KILLED_BY
                    : event.x() > right - 2 * MOB_COLUMN ? SortKey.KILLED : SortKey.NAME;
            TabView view = prefs.view(StatsTab.MOBS);
            sortBy(key, key == view.sort() ? !view.descending() : key != SortKey.NAME);
            return true;
        }

        @Override
        public Component getNarration() {
            return Component.translatable(KEY + "sort");
        }
    }

    private final class MobRow extends Row {
        private final String name;
        private final String killed;
        private final String killedBy;
        private final boolean total;

        MobRow(String name, String killed, String killedBy, boolean total) {
            this.name = name;
            this.killed = killed;
            this.killedBy = killedBy;
            this.total = total;
        }

        @Override
        String name() {
            return name;
        }

        @Override
        boolean content() {
            return !total;
        }

        @Override
        public void extractContent(GuiGraphicsExtractor graphics, int mouseX, int mouseY, boolean hovered, float a) {
            int color = total ? HEADER_COLOR : color();
            int right = getContentRight() - 4;
            graphics.text(font, font.plainSubstrByWidth(name, getContentWidth() - 2 * MOB_COLUMN - 8),
                    getContentX() + 2, textY(), color);
            graphics.text(font, killed, right - MOB_COLUMN - font.width(killed), textY(), color);
            graphics.text(font, killedBy, right - font.width(killedBy), textY(), color);
        }

        @Override
        public Component getNarration() {
            return Component.translatable("narrator.select", name + ", " + I18n.get(KEY + "sort.killed") + " "
                    + killed + ", " + I18n.get(KEY + "sort.killed_by") + " " + killedBy);
        }
    }
}
