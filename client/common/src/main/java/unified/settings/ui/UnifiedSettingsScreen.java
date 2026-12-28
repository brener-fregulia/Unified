package unified.settings.ui;

import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineTextWidget;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.client.ClientUpdates;
import unified.client.era.ClientEra;
import unified.client.era.EraControls;
import unified.client.era.TextBoxes;
import unified.release.Channel;
import unified.settings.api.ExperimentalFeatures;
import unified.settings.api.PanelArea;
import unified.settings.api.SettingsWorkspace;
import unified.settings.api.UnifiedSettingsProvider;
import unified.settings.api.WorkspaceFeature;
import unified.settings.api.WorkspaceHost;
import unified.settings.api.WorkspaceSetting;
import unified.settings.config.OpeningBehavior;
import unified.settings.config.WorkspacePreferences;
import unified.settings.registry.ModuleEntry;
import unified.settings.registry.ProviderRegistry;
import unified.settings.transfer.ConfigTransfers;
import unified.update.UpdateStatus;

/**
 * The shared settings workspace (docs/architecture/unified-settings-integration.md §20, §31). Its frame is the
 * approved Unified: QoL workspace (settings-ux-v1.md), moved here: the search across the top, the horizontal module
 * selector below it (SC9.3, with more than one module), the sidebar of the active module's categories and features (a
 * drawer below 400 GUI px), the selected feature's panel and the footer with Back, or Retry / Undo /
 * Back after a failed save. Each module draws its own panel through its {@link SettingsWorkspace} and saves through
 * its own configuration; this screen never touches a module's settings. Navigation and search state live in fields, so
 * they survive a module's tool screen shown over this one. Client thread only.
 *
 * <p>Without a contextual feature it opens on Home, or on the last selected feature when the player chose that (§22).
 */
public final class UnifiedSettingsScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings");
    private static final int GAP = 6;
    /** The panel and sidebar top without the module selector (one module installed). */
    private static final int TOP = 44;
    /** Where the module selector sits (§31), below the search. */
    private static final int TABS_Y = 42;
    /** Footer: the Back row, plus a message line above it while there is a message. */
    private static final int FOOTER = 28;
    private static final int MESSAGE_LINE = 12;
    private static final int PANEL_MAX = 400;

    private final @Nullable Screen parent;
    private final @Nullable String preselectModule;
    private final @Nullable String preselectFeature;
    private final Map<String, Session> sessions = new LinkedHashMap<>();
    private final Set<String> failures = new HashSet<>();
    private @Nullable WorkspaceNavigation navigation;
    private Component message = Component.empty();
    private boolean messageIsError;
    private boolean drawerOpen;
    private @Nullable String pendingReveal;
    private double navScroll;
    private boolean rebuildRequested;
    private @Nullable StringWidget messageWidget;
    private @Nullable NavList nav;
    private boolean building;
    private @Nullable HomeList home;
    /** Kept while a finished update check rebuilds Home, so the rows stay where the player was reading. */
    private double homeScroll;
    private @Nullable UpdateStatus shownUpdates;
    /** The Home row, fixed above the scrolling sidebar so it stays reachable (§22.1). */
    private NavList.@Nullable RowButton homeButton;
    private @Nullable WorkspacePreferences preferences;
    private List<ModuleTab> tabs = new ArrayList<>();

    /** One installed module in this settings session. */
    private static final class Session {
        final ModuleEntry entry;
        final @Nullable SettingsWorkspace workspace;
        boolean failed;

        Session(ModuleEntry entry, @Nullable SettingsWorkspace workspace, boolean failed) {
            this.entry = entry;
            this.workspace = workspace;
            this.failed = failed;
        }
    }

    public UnifiedSettingsScreen(@Nullable Screen parent) {
        this(parent, null, null);
    }

    public UnifiedSettingsScreen(@Nullable Screen parent, @Nullable String preselectModule) {
        this(parent, preselectModule, null);
    }

    /**
     * @param preselectModule with {@code preselectFeature}, the feature to select first (a contextual entry point)
     */
    public UnifiedSettingsScreen(@Nullable Screen parent, @Nullable String preselectModule,
            @Nullable String preselectFeature) {
        super(Component.translatable(WorkspaceKeys.TITLE));
        this.parent = parent;
        this.preselectModule = preselectModule;
        this.preselectFeature = preselectFeature;
    }

    /** The sidebar state; for development game tests. */
    public WorkspaceNavigation navigation() {
        WorkspaceNavigation current = navigation;
        if (current == null) {
            current = createNavigation();
            navigation = current;
        }
        return current;
    }

    /** The workspace session of {@code moduleId}, or null when it offers none or failed; modules use it to find theirs. */
    public @Nullable SettingsWorkspace workspace(String moduleId) {
        Session session = sessions.get(moduleId);
        return session == null || session.failed ? null : session.workspace;
    }

    /** The sidebar rows currently shown; for development game tests. */
    public List<WorkspaceNavigation.Row> navRows() {
        NavList list = nav;
        if (list == null) {
            return List.of();
        }
        List<WorkspaceNavigation.Row> rows = new ArrayList<>();
        if (homeButton != null) {
            rows.add(homeButton.getRow());
        }
        for (NavList.RowButton button : list.buttons()) {
            rows.add(button.getRow());
        }
        return rows;
    }

    /** The Home panel while Home is shown; for development game tests. */
    public @Nullable HomeList homeList() {
        return home;
    }

    /** The workspace preferences in use, loaded on first use; also for development game tests. */
    public WorkspacePreferences preferences() {
        WorkspacePreferences current = preferences;
        if (current == null) {
            current = WorkspacePreferences.shared();
            preferences = current;
        }
        return current;
    }

    /** The footer message; for development game tests. */
    public Component message() {
        return message;
    }

    // ---- Modules ----

    private WorkspaceNavigation createNavigation() {
        List<WorkspaceNavigation.Module> modules = new ArrayList<>();
        for (ModuleEntry entry : ProviderRegistry.modules()) {
            String modId = entry.modId();
            UnifiedSettingsProvider provider = entry.provider();
            String providedName = provider == null ? null : safe(modId, "name", provider::getNameKey);
            String nameKey = providedName != null ? providedName : modId;
            SettingsWorkspace workspace = null;
            boolean failed = provider == null;
            if (provider != null) {
                workspace = safe(modId, "workspace", () -> {
                    SettingsWorkspace w = provider.workspace();
                    if (w != null) {
                        w.attach(new Host(modId));
                    }
                    return w;
                });
                if (workspace == null && failures.contains(modId)) {
                    failed = true;
                }
            }
            List<WorkspaceFeature> features = List.of();
            if (workspace != null) {
                List<WorkspaceFeature> provided = safe(modId, "features", workspace::features);
                if (provided == null) {
                    failed = true;
                } else {
                    features = provided;
                }
            }
            sessions.put(modId, new Session(entry, workspace, failed));
            List<WorkspaceNavigation.Feature> navFeatures = new ArrayList<>(features.size());
            for (WorkspaceFeature f : features) {
                List<WorkspaceNavigation.Setting> settings = new ArrayList<>(f.settings().size());
                for (WorkspaceSetting s : f.settings()) {
                    settings.add(new WorkspaceNavigation.Setting(s.key(), s.nameKey(), s.label(), s.optionLabels()));
                }
                SettingsWorkspace w = workspace;
                Boolean experimental = w == null ? null : safe(modId, "experimental", () -> w.experimental(f.id()));
                navFeatures.add(new WorkspaceNavigation.Feature(f.categoryId(), f.categoryNameKey(), f.id(),
                        f.nameKey(), f.name(), f.description(), settings, Boolean.TRUE.equals(experimental)));
            }
            modules.add(new WorkspaceNavigation.Module(modId, nameKey, navFeatures, failed));
        }
        // A contextual entry point (one that names a feature) wins; otherwise Home, or the remembered feature when
        // the player chose that. A remembered feature that no longer exists (module removed, feature renamed) falls
        // back to Home.
        // The sidebar starts from the expansion the player left (§29.3), whatever the entry point.
        WorkspacePreferences prefs = preferences();
        if (preselectFeature != null) {
            return new WorkspaceNavigation(modules, preselectModule, preselectFeature, prefs.moduleExpansion(),
                    prefs.categoryExpansion(), prefs.lastFeatureByModule());
        }
        WorkspacePreferences.Selection opening = prefs.openingSelection();
        return new WorkspaceNavigation(modules, opening == null ? null : opening.moduleId(),
                opening == null ? null : opening.featureId(), prefs.moduleExpansion(), prefs.categoryExpansion(),
                prefs.lastFeatureByModule());
    }

    /**
     * Saves the player's expand and collapse choices (§29.3) when one changed; a failed write is only logged and the
     * sidebar keeps working.
     */
    private void rememberExpansion(WorkspaceNavigation navigation) {
        if (navigation.moduleChoices().isEmpty() && navigation.categoryChoices().isEmpty()) {
            return;
        }
        try {
            preferences().rememberExpansion(navigation.moduleChoices(), navigation.categoryChoices());
        } catch (Exception e) {
            LOGGER.warn("Unified Settings could not remember the sidebar expansion", e);
        }
    }

    /** Remembers the shown feature for "last feature" opening; a failed write is only logged. */
    private void rememberSelection(WorkspaceNavigation navigation) {
        String module = navigation.selectedModule();
        String feature = navigation.selected();
        if (module == null || feature == null) {
            return;
        }
        try {
            preferences().rememberFeature(module, feature);
        } catch (Exception e) {
            LOGGER.warn("Unified Settings could not remember the selected feature", e);
        }
    }

    /** Runs a provider call; a throw is logged with the module id, isolates that module and gives null. */
    private <T> @Nullable T safe(String modId, String what, Supplier<T> call) {
        try {
            return call.get();
        } catch (Throwable t) {
            fail(modId, what, t);
            return null;
        }
    }

    /** Runs a provider call without a result; false when it threw (logged, module isolated). */
    private boolean safeRun(String modId, String what, Runnable call) {
        try {
            call.run();
            return true;
        } catch (Throwable t) {
            fail(modId, what, t);
            return false;
        }
    }

    private void fail(String modId, String what, Throwable t) {
        LOGGER.error("Settings provider of {} failed ({})", modId, what, t);
        failures.add(modId);
        Session session = sessions.get(modId);
        if (session != null) {
            session.failed = true;
        }
    }

    /** The sessions that work, as a snapshot (a call may isolate a module while the caller iterates). */
    private List<Session> live() {
        List<Session> live = new ArrayList<>(sessions.size());
        for (Session session : sessions.values()) {
            if (!session.failed && session.workspace != null) {
                live.add(session);
            }
        }
        return live;
    }

    // ---- Layout (settings-ux-v1.md §19) ----

    /** Breakpoints: below 400 a drawer, then 120, 150 and 170 GUI px. */
    private int sidebarWidth() {
        if (width >= 960) {
            return 170;
        }
        if (width >= 640) {
            return 150;
        }
        return width >= 400 ? 120 : 0;
    }

    /** Left edge: on wide windows the sidebar and the bounded panel are centered together. */
    private int workspaceLeft() {
        int used = sidebarWidth() + GAP + PANEL_MAX;
        return width - 2 * GAP > used ? (width - used) / 2 : GAP;
    }

    private int workspaceWidth() {
        return Math.min(sidebarWidth() + GAP + PANEL_MAX, width - 2 * GAP);
    }

    /** The top of the sidebar and panel: below the module selector when it is shown (§31). */
    private int top() {
        return navigation().showsModules() ? TABS_Y + ModuleTab.HEIGHT + 4 : TOP;
    }

    private int footerHeight() {
        return FOOTER + (message.getString().isEmpty() ? 0 : MESSAGE_LINE);
    }

    /** Below 400 GUI px the sidebar becomes a rail with a drawer (settings-ux-v1.md §10). */
    public boolean compact() {
        return sidebarWidth() == 0;
    }

    @Override
    protected void init() {
        building = true;
        try {
            build();
        } finally {
            building = false;
        }
    }

    private void build() {
        WorkspaceNavigation navigation = navigation();
        for (Session session : live()) {
            SettingsWorkspace workspace = Objects.requireNonNull(session.workspace);
            safeRun(session.entry.modId(), "opened", workspace::opened);
        }
        if (home != null) {
            homeScroll = home.scrollAmount();
        }
        home = null;
        rememberSelection(navigation);
        int titleWidth = Math.min(font.width(title), width - 2 * GAP);
        addRenderableWidget(new StringWidget((width - titleWidth) / 2, 5, titleWidth, font.lineHeight, title, font));
        // The search box spans the workspace (sidebar + panel) so it lines up with what it filters.
        int searchX = compact() ? GAP + 24 : workspaceLeft();
        int searchWidth = compact() ? width - searchX - GAP : workspaceWidth();
        EditBox search = new EditBox(font, searchX, 18, searchWidth, 20,
                Component.translatable(WorkspaceKeys.SEARCH_HINT));
        search.setHint(Component.translatable(WorkspaceKeys.SEARCH_HINT));
        search.setValue(navigation.query());
        TextBoxes.onText(search, value -> {
            navigation.setQuery(value);
            if (compact() && navigation.searching()) {
                drawerOpen = true;
            }
            rebuildKeepingSearchFocus();
        });
        addRenderableWidget(search);
        moduleTabs(navigation);

        List<WorkspaceNavigation.Module> modules = navigation.modules();
        if (modules.isEmpty()) {
            WorkspaceNavigation.Module only = modules.size() == 1 ? modules.getFirst() : null;
            Component text;
            if (only == null) {
                text = Component.translatable(WorkspaceKeys.EMPTY);
            } else if (only.failed()) {
                text = Component.translatable(WorkspaceKeys.PROVIDER_FAILED, Component.translatable(only.nameKey()));
            } else {
                text = Component.translatable(WorkspaceKeys.NO_SETTINGS, Component.translatable(only.nameKey()));
            }
            MultiLineTextWidget empty = new MultiLineTextWidget(text, font)
                    .setMaxWidth(Math.min(320, width - 2 * GAP)).setCentered(true);
            empty.setX((width - empty.getWidth()) / 2);
            empty.setY(top() + 20);
            addRenderableWidget(empty);
            nav = null;
        } else {
            int bodyHeight = Math.max(40, height - top() - footerHeight());
            if (compact()) {
                addRenderableWidget(Button.builder(Component.literal("☰"), button -> {
                    drawerOpen = !drawerOpen;
                    rebuildWidgets();
                }).bounds(GAP, 18, 20, 20).tooltip(Tooltip.create(Component.translatable(WorkspaceKeys.NAV_DRAWER)))
                        .build());
            }
            homeButton = null;
            if (!compact() || drawerOpen) {
                int navWidth = compact() ? Math.min(200, width - 2 * GAP) : sidebarWidth();
                int navX = compact() ? GAP : workspaceLeft();
                // Home is the first row; it stays fixed above the list, so scrolling never hides it.
                List<WorkspaceNavigation.Row> rows = navigation.rows(this::flagged);
                WorkspaceNavigation.Row homeRow = rows.getFirst();
                Component homeLabel = navLabel(homeRow);
                NavList.RowButton fixed = new NavList.RowButton(font, homeRow, homeLabel, this::onNav);
                fixed.setRectangle(navWidth - 8, NavList.ROW - 2, navX + 4, top());
                fixed.setTooltip(Tooltip.create(homeLabel));
                addRenderableWidget(fixed);
                homeButton = fixed;
                NavList list = new NavList(minecraft, navWidth, bodyHeight - NavList.ROW, top() + NavList.ROW);
                list.setX(navX);
                list.setRows(font, rows.subList(1, rows.size()), this::navLabel, this::onNav);
                list.setScrollAmount(navScroll);
                list.revealSelected();
                addRenderableWidget(list);
                nav = list;
                if (!navigation.hasResults()) {
                    addRenderableWidget(new StringWidget(navX + 4, top() + NavList.ROW + 4, navWidth - 8,
                            font.lineHeight, Component.translatable(WorkspaceKeys.NO_MATCHES), font));
                }
            } else {
                nav = null;
            }
            if (!compact() || !drawerOpen) {
                panel(bodyHeight);
            }
        }

        int left = compact() ? GAP : workspaceLeft();
        int span = compact() ? width - 2 * GAP : workspaceWidth();
        StringWidget messageLine = new StringWidget(left, height - footerHeight() + 3, span, font.lineHeight, message,
                font);
        EraControls.fit(messageLine, span);
        addRenderableWidget(messageLine);
        messageWidget = messageLine;
        setMessage(message, messageIsError);
        int footerY = height - 24;
        Session failedSave = null;
        for (Session session : live()) {
            SettingsWorkspace workspace = Objects.requireNonNull(session.workspace);
            if (Boolean.TRUE.equals(safe(session.entry.modId(), "saveFailed", workspace::saveFailed))) {
                failedSave = session;
                break;
            }
        }
        if (failedSave != null) {
            // A failed save: try the same change again, or drop it and show what is stored.
            String modId = failedSave.entry.modId();
            SettingsWorkspace workspace = Objects.requireNonNull(failedSave.workspace);
            int w = Math.min(110, (span - 2 * GAP) / 3);
            int x = left + (span - 3 * w - 2 * GAP) / 2;
            addRenderableWidget(Button.builder(Component.translatable(WorkspaceKeys.RETRY_SAVE), button -> {
                safeRun(modId, "retrySave", workspace::retrySave);
                rebuildRequested = true;
            }).bounds(x, footerY, w, 20).build());
            addRenderableWidget(Button.builder(Component.translatable(WorkspaceKeys.UNDO_CHANGE), button -> {
                safeRun(modId, "undoChange", workspace::undoChange);
                rebuildWidgets();
            }).bounds(x + w + GAP, footerY, w, 20).build());
            addRenderableWidget(Button.builder(Component.translatable(WorkspaceKeys.BACK), button -> onClose())
                    .bounds(x + 2 * (w + GAP), footerY, w, 20).build());
        } else {
            URI docs = featureDocumentation(navigation);
            if (docs == null) {
                int w = Math.min(150, span);
                addRenderableWidget(Button.builder(Component.translatable(WorkspaceKeys.BACK), button -> onClose())
                        .bounds(left + (span - w) / 2, footerY, w, 20).build());
            } else {
                // RM2: the selected feature's website guide, opened only through the vanilla link confirmation.
                int w = Math.min(150, (span - GAP) / 2);
                int x = left + (span - 2 * w - GAP) / 2;
                Component name = Component.translatable(selectedFeatureNameKey(navigation));
                addRenderableWidget(Button.builder(Component.translatable(WorkspaceKeys.DOCS_FEATURE),
                                button -> openLink(docs))
                        .bounds(x, footerY, w, 20)
                        .tooltip(Tooltip.create(Component.translatable(WorkspaceKeys.DOCS_FEATURE_HINT, name)))
                        .createNarration(narration -> Component.translatable(WorkspaceKeys.DOCS_FEATURE_NARRATION,
                                name))
                        .build());
                addRenderableWidget(Button.builder(Component.translatable(WorkspaceKeys.BACK), button -> onClose())
                        .bounds(x + w + GAP, footerY, w, 20).build());
            }
        }
    }

    /**
     * The horizontal module selector (§31): one tab per registered module, in the registry's order, after the search
     * in focus order. Shown only with more than one module. It never applies or discards anything: it changes which
     * module's pages the sidebar and the panel show.
     */
    private void moduleTabs(WorkspaceNavigation navigation) {
        tabs = new ArrayList<>();
        if (!navigation.showsModules()) {
            return;
        }
        List<WorkspaceNavigation.Module> modules = navigation.modules();
        int left = compact() ? GAP : workspaceLeft();
        int span = compact() ? width - 2 * GAP : workspaceWidth();
        int count = modules.size();
        int each = (span - (count - 1) * 2) / count;
        for (int i = 0; i < count; i++) {
            WorkspaceNavigation.Module module = modules.get(i);
            Component name = Component.translatable(module.nameKey());
            int index = i;
            ModuleTab tab = new ModuleTab(font, module.id(), name, module.id().equals(navigation.activeModule()),
                    () -> selectModule(module.id()), step -> {
                        int next = Math.floorMod(index + step, count);
                        selectModule(modules.get(next).id());
                        focusTab(modules.get(next).id());
                    });
            tab.setRectangle(i == count - 1 ? span - i * (each + 2) : each, ModuleTab.HEIGHT, left + i * (each + 2),
                    TABS_Y);
            tab.setTooltip(Tooltip.create(name));
            addRenderableWidget(tab);
            tabs.add(tab);
        }
    }

    private void focusTab(String moduleId) {
        for (ModuleTab tab : tabs) {
            if (tab.moduleId().equals(moduleId)) {
                setFocused(tab);
                return;
            }
        }
    }

    /** The module selector's tabs; for development game tests. */
    public List<ModuleTab> moduleTabs() {
        return List.copyOf(tabs);
    }

    /**
     * Activates {@code moduleId} as its tab does (§31): its own last page, or its first; drafts of every module are
     * kept. Also for development game tests.
     */
    public void selectModule(String moduleId) {
        navigation().selectModule(moduleId);
        drawerOpen = false;
        if (minecraft != null && !building) {
            rebuildWidgets();
        }
    }

    /** The website page of the selected feature, or null on Home or for a feature the website does not document. */
    private @Nullable URI featureDocumentation(WorkspaceNavigation navigation) {
        if (navigation.isHome() || navigation.selected() == null || selectedFeatureNameKey(navigation) == null) {
            return null;
        }
        return DocumentationLinks.feature(navigation.selected(), language()).orElse(null);
    }

    private @Nullable String selectedFeatureNameKey(WorkspaceNavigation navigation) {
        String moduleId = navigation.selectedModule();
        for (WorkspaceNavigation.Module module : navigation.modules()) {
            if (module.id().equals(moduleId)) {
                for (WorkspaceNavigation.Feature f : module.features()) {
                    if (f.id().equals(navigation.selected())) {
                        return f.nameKey();
                    }
                }
            }
        }
        return null;
    }

    private String language() {
        return minecraft.getLanguageManager().getSelected();
    }

    /** Vanilla's external-link confirmation; it returns to this screen, which rebuilds from its kept state. */
    private void openLink(URI uri) {
        ConfirmLinkScreen.confirmLinkNow(this, uri);
    }

    /** The selected feature's panel, drawn by its module, or the Home panel. */
    private void panel(int bodyHeight) {
        WorkspaceNavigation navigation = navigation();
        if (navigation.isHome()) {
            homePanel(bodyHeight);
            return;
        }
        String modId = navigation.selectedModule();
        String featureId = navigation.selected();
        if (modId != null && featureId == null) {
            // §31: the active module has nothing to configure (or failed): say so where its pages would be.
            WorkspaceNavigation.Module module = module(modId);
            MultiLineTextWidget note = new MultiLineTextWidget(Component.translatable(
                    module.failed() ? WorkspaceKeys.PROVIDER_FAILED : WorkspaceKeys.NO_SETTINGS,
                    Component.translatable(module.nameKey())), font)
                    .setMaxWidth(Math.max(40, (compact() ? width - 2 * GAP : PANEL_MAX) - 8));
            note.setX((compact() ? GAP : workspaceLeft() + sidebarWidth() + GAP) + 4);
            note.setY(top() + 4);
            addRenderableWidget(note);
            return;
        }
        if (modId == null || featureId == null) {
            return;
        }
        SettingsWorkspace workspace = workspace(modId);
        if (workspace == null) {
            return;
        }
        int left = compact() ? GAP : workspaceLeft() + sidebarWidth() + GAP;
        int available = compact() ? width - 2 * GAP : workspaceLeft() + workspaceWidth() - left;
        String reveal = pendingReveal;
        pendingReveal = null;
        PanelArea area = new Area(left, Math.min(PANEL_MAX, available), bodyHeight, reveal);
        if (!safeRun(modId, "panel", () -> workspace.panel(featureId, area))) {
            Session session = sessions.get(modId);
            UnifiedSettingsProvider provider = session == null ? null : session.entry.provider();
            Component name = Component.translatable(provider != null ? provider.getNameKey() : modId);
            MultiLineTextWidget text = new MultiLineTextWidget(Component.translatable(WorkspaceKeys.PANEL_FAILED, name),
                    font).setMaxWidth(area.getWidth() - 8);
            text.setX(left + 4);
            text.setY(top() + 4);
            addRenderableWidget(text);
        }
    }

    /** The panel area handed to a module: this screen, below the search, beside the sidebar. */
    private final class Area implements PanelArea {
        private final int x;
        private final int width;
        private final int height;
        private final @Nullable String revealSetting;

        Area(int x, int width, int height, @Nullable String revealSetting) {
            this.x = x;
            this.width = width;
            this.height = height;
            this.revealSetting = revealSetting;
        }

        @Override
        public Screen getScreen() {
            return UnifiedSettingsScreen.this;
        }

        @Override
        public Font getFont() {
            return font;
        }

        @Override
        public int getX() {
            return x;
        }

        @Override
        public int getY() {
            return top();
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }

        @Override
        public @Nullable String getRevealSetting() {
            return revealSetting;
        }

        @Override
        public <T extends GuiEventListener & Renderable & NarratableEntry> T add(T widget) {
            return addRenderableWidget(widget);
        }
    }

    /**
     * Home (§22.2): the heading, each installed module (in the established order) with its description and an Open
     * button, and the workspace preferences. Nothing here reads or changes a module's settings.
     */
    private void homePanel(int bodyHeight) {
        int left = compact() ? GAP : workspaceLeft() + sidebarWidth() + GAP;
        int available = compact() ? width - 2 * GAP : workspaceLeft() + workspaceWidth() - left;
        int panelWidth = Math.min(PANEL_MAX, available);
        int rowWidth = panelWidth - 18;
        List<HomeList.Row> rows = new ArrayList<>();
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.HOME_HEADING).withStyle(ChatFormatting.BOLD),
                        HomeList.TEXT),
                new HomeList.Part(Component.translatable(WorkspaceKeys.HOME_INTRO), HomeList.MUTED)), List.of(), 0));
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.HOME_MODULES), HomeList.HEADING)), List.of(), 4));
        for (WorkspaceNavigation.Module module : navigation().modules()) {
            Component name = Component.translatable(module.nameKey());
            String descriptionKey = WorkspaceKeys.moduleDescription(module.id());
            List<HomeList.Part> parts = new ArrayList<>();
            parts.add(new HomeList.Part(name, HomeList.TEXT));
            if (Language.getInstance().has(descriptionKey)) {
                parts.add(new HomeList.Part(Component.translatable(descriptionKey), HomeList.MUTED));
            }
            List<AbstractWidget> widgets;
            if (module.features().isEmpty()) {
                parts.add(new HomeList.Part(Component.translatable(
                        module.failed() ? WorkspaceKeys.NOTE_FAILED : WorkspaceKeys.NOTE_NO_FEATURES), HomeList.MUTED));
                widgets = List.of();
            } else {
                Component open = Component.translatable(WorkspaceKeys.HOME_OPEN);
                widgets = List.of(Button.builder(open, button -> {
                    drawerOpen = false;
                    openModule(module.id());
                }).bounds(0, 0, Math.max(60, font.width(open) + 16), 20)
                        .createNarration(narration -> Component.translatable(WorkspaceKeys.HOME_OPEN_NARRATION, name))
                        .build());
            }
            rows.add(HomeList.row(font, rowWidth, parts, widgets, 0));
        }
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.HOME_PREFERENCES), HomeList.HEADING)), List.of(),
                4));
        CycleButton<OpeningBehavior> opening = EraControls.cycle(
                        (OpeningBehavior b) -> Component.translatable(openingKey(b)), preferences().getOpeningBehavior(),
                        List.of(OpeningBehavior.values())).displayOnlyValue()
                .create(0, 0, 110, 20, Component.translatable(WorkspaceKeys.OPENING), (button, value) -> {
                    // Saved and applied at once; the panel stays where it is.
                    try {
                        preferences().setOpeningBehavior(value);
                        if (messageIsError) {
                            setMessage(Component.empty(), false);
                        }
                    } catch (Exception e) {
                        LOGGER.warn("Unified Settings could not save the opening behavior", e);
                        button.setValue(preferences().getOpeningBehavior());
                        setMessage(Component.translatable(WorkspaceKeys.PREFERENCES_SAVE_FAILED), true);
                    }
                });
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.OPENING), HomeList.TEXT),
                new HomeList.Part(Component.translatable(WorkspaceKeys.OPENING_HINT), HomeList.MUTED)),
                List.of(opening), 0));
        // The global experimental gate (§23): an eligibility gate, saved and applied at once, no confirmation.
        CycleButton<Boolean> experimental = EraControls.cycle(
                        (Boolean on) -> Component.translatable(on ? WorkspaceKeys.EXPERIMENTAL_YES
                                : WorkspaceKeys.EXPERIMENTAL_NO), ExperimentalFeatures.enabled(),
                        List.of(false, true)).displayOnlyValue()
                .create(0, 0, 110, 20, Component.translatable(WorkspaceKeys.EXPERIMENTAL), (button, value) -> {
                    try {
                        ExperimentalFeatures.setEnabled(value);
                        if (messageIsError) {
                            setMessage(Component.empty(), false);
                        }
                        // Sidebar marks and module panels (locked switches, hints) follow at once.
                        rebuildRequested = true;
                    } catch (Exception e) {
                        LOGGER.warn("Unified Settings could not save the experimental features preference", e);
                        button.setValue(ExperimentalFeatures.enabled());
                        setMessage(Component.translatable(WorkspaceKeys.PREFERENCES_SAVE_FAILED), true);
                    }
                });
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.EXPERIMENTAL), HomeList.TEXT),
                new HomeList.Part(Component.translatable(WorkspaceKeys.EXPERIMENTAL_HINT), HomeList.MUTED)),
                List.of(experimental), 0));
        updateRows(rows, rowWidth);
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.TRANSFER), HomeList.HEADING)), List.of(), 4));
        Component transfer = Component.translatable(WorkspaceKeys.TRANSFER);
        rows.add(HomeList.row(font, rowWidth, List.of(new HomeList.Part(Component.translatable(
                        ConfigTransfers.transfer().isPending() ? WorkspaceKeys.TRANSFER_WAITING
                                : WorkspaceKeys.TRANSFER_HINT), HomeList.TEXT)),
                List.of(Button.builder(Component.translatable(WorkspaceKeys.TRANSFER_OPEN),
                                button -> ClientEra.open(minecraft, new ConfigTransferScreen(this)))
                        .bounds(0, 0, 110, 20).createNarration(narration -> transfer.copy()).build()), 0));
        // RM2: the global Changelog entry, opened only through the vanilla link confirmation.
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.HOME_DOCUMENTATION), HomeList.HEADING)),
                List.of(), 4));
        Component changelog = Component.translatable(WorkspaceKeys.CHANGELOG);
        Button changelogButton = Button.builder(changelog, button -> openLink(DocumentationLinks.changelog(language())))
                .bounds(0, 0, 110, 20)
                .createNarration(narration -> Component.translatable(WorkspaceKeys.CHANGELOG_NARRATION))
                .build();
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(changelog, HomeList.TEXT),
                new HomeList.Part(Component.translatable(WorkspaceKeys.CHANGELOG_HINT), HomeList.MUTED)),
                List.of(changelogButton), 0));
        HomeList list = new HomeList(minecraft, panelWidth, bodyHeight, top(), rowWidth);
        list.setX(left);
        list.setRows(rows);
        list.setScrollAmount(homeScroll);
        addRenderableWidget(list);
        home = list;
    }

    /** UPD2: what the last update check found, "Check now", the release page and the two preferences. */
    private void updateRows(List<HomeList.Row> rows, int rowWidth) {
        UpdateStatus status = ClientUpdates.checker().status();
        shownUpdates = status;
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.UPDATES), HomeList.HEADING)), List.of(), 4));
        String version = status.latest().orElse("");
        ClientUpdates.Installed installed = ClientUpdates.installed();
        boolean supported = status.state() != UpdateStatus.State.UNSUPPORTED;
        List<HomeList.Part> parts = new ArrayList<>();
        parts.add(new HomeList.Part(Component.translatable(WorkspaceKeys.UPDATES_INSTALLED, installed.version(),
                installed.minecraft()), HomeList.TEXT));
        if (!status.available()) {
            parts.add(new HomeList.Part(updateState(status, version), HomeList.TEXT));
        }
        status.lastCheck().ifPresent(time -> parts.add(new HomeList.Part(
                Component.translatable(WorkspaceKeys.UPDATES_LAST, localTime(time)), HomeList.MUTED)));
        List<AbstractWidget> widgets = List.of();
        if (supported) {
            Button check = Button.builder(Component.translatable(status.checking() ? WorkspaceKeys.UPDATES_CHECKING
                    : WorkspaceKeys.UPDATES_CHECK), button -> {
                        ClientUpdates.checker().checkNow(ClientUpdates.channel());
                        rebuildRequested = true;
                    }).bounds(0, 0, 110, 20).build();
            check.active = !status.checking();
            widgets = List.of(check);
        }
        rows.add(HomeList.row(font, rowWidth, parts, widgets, 0));
        if (status.available() && status.page().isPresent()) {
            URI page = status.page().get();
            Button open = Button.builder(Component.translatable(WorkspaceKeys.UPDATES_OPEN), button -> openLink(page))
                    .bounds(0, 0, 110, 20)
                    .createNarration(narration -> Component.translatable(WorkspaceKeys.UPDATES_OPEN_NARRATION, version))
                    .build();
            rows.add(HomeList.row(font, rowWidth, List.of(new HomeList.Part(updateState(status, version),
                    HomeList.HEADING)), List.of(open), 0));
        }
        if (!supported) {
            return;
        }
        rows.add(HomeList.row(font, rowWidth, List.of(new HomeList.Part(
                Component.translatable(WorkspaceKeys.UPDATES_HINT), HomeList.MUTED)), List.of(), 0));
        CycleButton<Boolean> automatic = EraControls.cycle((Boolean on) -> Component.translatable(on
                        ? WorkspaceKeys.UPDATES_AUTO_ON : WorkspaceKeys.UPDATES_AUTO_OFF),
                        preferences().isUpdateChecks(),
                        List.of(false, true)).displayOnlyValue()
                .create(0, 0, 110, 20, Component.translatable(WorkspaceKeys.UPDATES_AUTO), (button, value) -> {
                    if (saveUpdatePreference(() -> preferences().setUpdateChecks(value))) {
                        ClientUpdates.preferencesChanged();
                    } else {
                        button.setValue(preferences().isUpdateChecks());
                    }
                });
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.UPDATES_AUTO), HomeList.TEXT),
                new HomeList.Part(Component.translatable(WorkspaceKeys.UPDATES_AUTO_HINT), HomeList.MUTED)),
                List.of(automatic), 0));
        CycleButton<Channel> channel = EraControls.cycle(
                        (Channel c) -> Component.translatable(WorkspaceKeys.updateChannel(c.id())),
                        ClientUpdates.channel(),
                        List.of(Channel.values())).displayOnlyValue()
                .create(0, 0, 110, 20, Component.translatable(WorkspaceKeys.UPDATES_CHANNEL), (button, value) -> {
                    if (saveUpdatePreference(() -> preferences().setUpdateChannel(value.id()))) {
                        ClientUpdates.preferencesChanged();
                    } else {
                        button.setValue(ClientUpdates.channel());
                    }
                });
        rows.add(HomeList.row(font, rowWidth, List.of(
                new HomeList.Part(Component.translatable(WorkspaceKeys.UPDATES_CHANNEL), HomeList.TEXT),
                new HomeList.Part(Component.translatable(WorkspaceKeys.UPDATES_CHANNEL_HINT), HomeList.MUTED)),
                List.of(channel), 0));
    }

    private static Component updateState(UpdateStatus status, String version) {
        return Component.translatable(WorkspaceKeys.updateState(status.state().name().toLowerCase(Locale.ROOT)),
                version);
    }

    private interface PreferenceWrite {
        void run() throws Exception;
    }

    private boolean saveUpdatePreference(PreferenceWrite write) {
        try {
            write.run();
            if (messageIsError) {
                setMessage(Component.empty(), false);
            }
            return true;
        } catch (Exception e) {
            LOGGER.warn("Unified Settings could not save an update preference", e);
            setMessage(Component.translatable(WorkspaceKeys.PREFERENCES_SAVE_FAILED), true);
            return false;
        }
    }

    private static String localTime(Instant time) {
        return DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withZone(ZoneId.systemDefault()).format(time);
    }

    private static String openingKey(OpeningBehavior behavior) {
        return switch (behavior) {
            case HOME -> WorkspaceKeys.OPENING_HOME;
            case LAST_FEATURE -> WorkspaceKeys.OPENING_LAST;
        };
    }

    // ---- Navigation ----

    private Component navLabel(WorkspaceNavigation.Row row) {
        if (row.kind() == WorkspaceNavigation.Kind.HOME) {
            Component name = Component.translatable(WorkspaceKeys.HOME);
            // UPD2: the one quiet sign of a verified newer version; nothing is ever shown during play.
            return ClientUpdates.checker().status().available()
                    ? Component.translatable(WorkspaceKeys.NAV_HOME_UPDATE, name) : name;
        }
        WorkspaceNavigation.Module module = module(row.moduleId());
        return switch (row.kind()) {
            case HOME, MODULE -> Component.translatable(module.nameKey());
            case CATEGORY -> {
                for (WorkspaceNavigation.Feature f : module.features()) {
                    if (f.categoryId().equals(row.categoryId())) {
                        yield Component.translatable(f.categoryNameKey());
                    }
                }
                throw new NoSuchElementException("No feature in category " + row.categoryId());
            }
            case FEATURE -> {
                WorkspaceNavigation.Feature f = feature(module, row);
                yield f.experimental()
                        ? Component.translatable(WorkspaceKeys.NAV_EXPERIMENTAL, Component.translatable(f.nameKey()))
                        : Component.translatable(f.nameKey());
            }
            case SETTING -> {
                for (WorkspaceNavigation.Setting s : feature(module, row).settings()) {
                    if (s.key().equals(row.settingKey())) {
                        yield Component.translatable(s.nameKey());
                    }
                }
                throw new NoSuchElementException("No setting " + row.settingKey());
            }
            case NOTE -> Component.translatable(row.note() == WorkspaceNavigation.Note.FAILED
                    ? WorkspaceKeys.NOTE_FAILED : WorkspaceKeys.NOTE_NO_FEATURES);
        };
    }

    private WorkspaceNavigation.Module module(String moduleId) {
        for (WorkspaceNavigation.Module module : navigation().modules()) {
            if (module.id().equals(moduleId)) {
                return module;
            }
        }
        throw new NoSuchElementException("No module " + moduleId);
    }

    private static WorkspaceNavigation.Feature feature(WorkspaceNavigation.Module module, WorkspaceNavigation.Row row) {
        for (WorkspaceNavigation.Feature f : module.features()) {
            if (f.id().equals(row.featureId())) {
                return f;
            }
        }
        throw new NoSuchElementException("No feature " + row.featureId());
    }

    private void onNav(WorkspaceNavigation.Row row, @Nullable Boolean expand) {
        WorkspaceNavigation navigation = navigation();
        switch (row.kind()) {
            case HOME -> {
                navigation.selectHome();
                drawerOpen = false;
            }
            case MODULE -> {
                // Only search results carry module headers now (§31): a header activates its module.
                if (expand == null) {
                    navigation.selectModule(row.moduleId());
                    drawerOpen = false;
                } else {
                    return;
                }
            }
            case CATEGORY -> {
                String category = Objects.requireNonNull(row.categoryId());
                if (expand == null) {
                    navigation.clickCategory(row.moduleId(), category);
                } else {
                    navigation.setExpanded(row.moduleId(), category, expand);
                }
            }
            case FEATURE -> {
                navigation.select(row.moduleId(), Objects.requireNonNull(row.featureId()));
                drawerOpen = false;
            }
            case SETTING -> {
                navigation.select(row.moduleId(), Objects.requireNonNull(row.featureId()));
                pendingReveal = row.settingKey();
                drawerOpen = false;
            }
            case NOTE -> {
                return;
            }
        }
        rememberExpansion(navigation);
        rebuildWidgets();
    }

    private boolean flagged(String moduleId, String featureId) {
        SettingsWorkspace workspace = workspace(moduleId);
        return workspace != null && Boolean.TRUE.equals(safe(moduleId, "flagged", () -> workspace.flagged(featureId)));
    }

    /** Opens {@code moduleId} as Home's Open button does; for development game tests. */
    public void openModule(String moduleId) {
        navigation().openModule(moduleId);
        rememberExpansion(navigation());
        if (minecraft != null && !building) {
            rebuildWidgets();
        }
    }

    /** Selects Home as if chosen in the sidebar; for development game tests. */
    public void selectHome() {
        navigation().selectHome();
        if (minecraft != null && !building) {
            rebuildWidgets();
        }
    }

    /** Selects a feature as if chosen in the sidebar; for development game tests and contextual entry points. */
    public void select(String moduleId, String featureId) {
        navigation().select(moduleId, featureId);
        if (minecraft != null && !building) {
            rebuildWidgets();
        }
    }

    @Override
    protected void rebuildWidgets() {
        for (Session session : live()) {
            SettingsWorkspace workspace = Objects.requireNonNull(session.workspace);
            safeRun(session.entry.modId(), "beforeRebuild", workspace::beforeRebuild);
        }
        if (nav != null) {
            navScroll = nav.scrollAmount();
        }
        super.rebuildWidgets();
    }

    private void rebuildKeepingSearchFocus() {
        rebuildWidgets();
        for (GuiEventListener child : children()) {
            if (child instanceof EditBox box) {
                setFocused(box);
                box.moveCursorToEnd(false);
                return;
            }
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (home != null && !ClientUpdates.checker().status().equals(shownUpdates)) {
            rebuildRequested = true; // a check started or finished while Home is on screen
        }
        if (rebuildRequested) {
            rebuildRequested = false;
            rebuildWidgets();
        }
    }

    private void setMessage(Component text, boolean error) {
        StringWidget widget = messageWidget;
        if (widget != null && message.getString().isEmpty() != text.getString().isEmpty()) {
            rebuildRequested = true; // the footer grows or shrinks by the message line
        }
        message = text;
        messageIsError = error;
        if (widget != null) {
            widget.setMessage(error ? text.copy().withStyle(ChatFormatting.RED) : text);
        }
    }

    /** The services one module's workspace gets; calls from a module never affect another module's state. */
    private final class Host implements WorkspaceHost {
        private final String modId;

        Host(String modId) {
            this.modId = modId;
        }

        @Override
        public void setMessage(Component text, boolean error) {
            UnifiedSettingsScreen.this.setMessage(text, error);
        }

        @Override
        public boolean messageIsError() {
            return messageIsError;
        }

        @Override
        public void requestRebuild() {
            rebuildRequested = true;
        }

        @Override
        public void rebuildNow() {
            if (minecraft != null && !building) {
                rebuildWidgets();
            } else {
                rebuildRequested = true;
            }
        }

        @Override
        public String toString() {
            return "WorkspaceHost(" + modId + ")";
        }
    }

    /**
     * Back and Escape close the workspace and return to where it was opened. Each module drops what it could not
     * save; valid changes were already saved and applied by their module.
     */
    @Override
    public void onClose() {
        for (Session session : live()) {
            SettingsWorkspace workspace = Objects.requireNonNull(session.workspace);
            safeRun(session.entry.modId(), "closed", workspace::closed);
        }
        ClientEra.open(minecraft, parent);
    }
}
