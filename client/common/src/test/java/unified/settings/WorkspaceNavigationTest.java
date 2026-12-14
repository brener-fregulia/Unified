package unified.settings;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import unified.settings.ui.WorkspaceNavigation;
import unified.settings.ui.WorkspaceNavigation.Feature;
import unified.settings.ui.WorkspaceNavigation.Module;
import unified.settings.ui.WorkspaceNavigation.Row;
import unified.settings.ui.WorkspaceNavigation.Setting;

/** The shared sidebar model (unified-settings-integration.md §20.3), ported from QoL's SettingsNavigationTest. */
class WorkspaceNavigationTest {
    private final List<Feature> qolFeatures = List.of(
            new Feature("hud", "k.hud", "food_hud", "k.food", "HUD de Comida", "Mostra sua saturação", List.of(
                    new Setting("tooltip", "k.t", "Valores de comida nas dicas",
                            List.of("Desligado", "Com Shift", "Sempre")),
                    new Setting("saturation_overlay", "k.s", "Saturação na barra"))),
            new Feature("hud", "k.hud", "target_info", "k.ti", "Target Info", "What you look at",
                    List.of(new Setting("show_mining_progress", "k.m", "Mining progress"))),
            new Feature("inventory", "k.inv", "shulker_preview", "k.sp", "Shulker Preview", "Boxes",
                    List.of(new Setting("slot_icon_source", "k.i", "Content icon",
                            List.of("First occupied slot", "Predominant item")))),
            new Feature("audio", "k.audio", "sound_control", "k.sc", "Sound Control", "Volumes"));
    private final Module qol = new Module("qol_unified", "k.qol", qolFeatures);
    private final Module optimizations = new Module("unified_optimizations", "k.opt", List.of());

    private static List<Row> rows(WorkspaceNavigation nav) {
        return nav.rows((module, feature) -> false);
    }

    private static List<String> visible(WorkspaceNavigation nav) {
        return rows(nav).stream().map(r -> "  ".repeat(r.depth()) + switch (r.kind()) {
            case HOME -> (r.selected() ? "* " : "  ") + "HOME";
            case MODULE -> (r.expanded() ? "V " : "> ") + r.moduleId();
            case CATEGORY -> (r.expanded() ? "v " : "> ") + r.categoryId() + " " + r.count();
            case FEATURE -> (r.selected() ? "* " : "  ") + r.featureId();
            case SETTING -> "    " + r.featureId() + "." + r.settingKey();
            case NOTE -> "- " + r.note();
        }).toList();
    }

    private static long selectedCount(WorkspaceNavigation nav) {
        return rows(nav).stream().filter(Row::selected).count();
    }

    @Test
    void singleModuleShowsItsCategoriesDirectlyLikeTheQolWorkspace() {
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol), null, null);
        assertFalse(nav.showsModules());
        assertTrue(nav.isHome(), "opens on Home, not on the first feature");
        assertNull(nav.selected());
        assertEquals(List.of("* HOME", "> hud 2", "> inventory 1", "> audio 1"), visible(nav));
        nav.select("qol_unified", "food_hud");
        assertEquals(List.of("  HOME", "v hud 2", "* food_hud", "  target_info", "> inventory 1", "> audio 1"),
                visible(nav));
    }

    @Test
    void homeStaysReachableAndOpenModuleSelectsItsFirstFeature() {
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol, optimizations), null, null);
        nav.openModule("unified_optimizations");
        assertTrue(nav.isHome(), "a module without features cannot be opened");
        nav.openModule("qol_unified");
        assertEquals("food_hud", nav.selected());
        assertFalse(nav.isHome());
        nav.setQuery("predominant");
        assertEquals("HOME", visible(nav).getFirst().trim(), "Home is listed while searching");
        nav.selectHome();
        assertTrue(nav.isHome());
        assertEquals("predominant", nav.query(), "Home keeps the search text");
        assertEquals(1, selectedCount(nav), "only Home is selected");
        nav.setQuery("");
        assertTrue(nav.isHome(), "clearing the search stays on Home");
        nav.clickCategory("qol_unified", "audio");
        assertEquals("sound_control", nav.selected(), "a category click from Home selects its first feature");
    }

    @Test
    void clickingAModuleFromHomeSelectsItsFirstFeature() {
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol, optimizations), null, null);
        nav.clickModule("qol_unified"); // expanded at start: collapses, Home stays
        assertTrue(nav.isHome());
        nav.clickModule("qol_unified");
        assertEquals("food_hud", nav.selected());
    }

    @Test
    void theSidebarShowsOnlyTheActiveModule() {
        // SC9.3 §31: the module selector replaces module rows; the sidebar is contextual.
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol, optimizations), null, null);
        assertTrue(nav.showsModules());
        assertEquals("qol_unified", nav.activeModule(), "the first module with features is active");
        nav.select("qol_unified", "food_hud");
        assertEquals(List.of("  HOME", "v hud 2", "* food_hud", "  target_info", "> inventory 1", "> audio 1"),
                visible(nav));
        nav.selectModule("unified_optimizations");
        assertEquals("unified_optimizations", nav.activeModule());
        assertEquals(List.of("  HOME", "- NO_FEATURES"), visible(nav), "no QoL row while Optimizations is active");
        assertFalse(nav.isHome());
        assertNull(nav.selected());
    }

    @Test
    void eachModuleRemembersItsOwnPage() {
        Module server = new Module("unified_server", "k.server", List.of(
                new Feature("server", "k.s", "overview", "k.o", "Overview", ""),
                new Feature("server", "k.s", "configuration", "k.c", "Configuration", "")));
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol, optimizations, server), null, null);
        nav.select("qol_unified", "shulker_preview");
        nav.selectModule("unified_server");
        assertEquals("overview", nav.selected(), "first visit: the first page");
        nav.select("unified_server", "configuration");
        nav.selectModule("qol_unified");
        assertEquals("shulker_preview", nav.selected(), "QoL's own last page");
        nav.selectModule("unified_server");
        assertEquals("configuration", nav.selected(), "the server module's own last page");
        nav.selectHome();
        assertEquals("unified_server", nav.activeModule(), "Home keeps the active module");
        assertEquals(Map.of("qol_unified", "shulker_preview", "unified_server", "configuration"),
                nav.lastFeatureByModule());
        // Saved pages seed a new session; stale entries are ignored.
        WorkspaceNavigation next = new WorkspaceNavigation(List.of(qol, server), null, null, Map.of(), Map.of(),
                Map.of("unified_server", "configuration", "qol_unified", "removed_feature", "graphics", "x"));
        assertTrue(next.isHome());
        next.selectModule("unified_server");
        assertEquals("configuration", next.selected());
        next.selectModule("qol_unified");
        assertEquals("food_hud", next.selected(), "a removed page falls back to the first feature");
        next.selectModule("not_installed");
        assertEquals("qol_unified", next.activeModule(), "an unknown module changes nothing");
    }

    @Test
    void searchGroupsResultsByModuleAndAResultActivatesItsModule() {
        Module server = new Module("unified_server", "k.server", List.of(
                new Feature("server", "k.s", "configuration", "k.c", "Configuration", "Shulker summary provider")));
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol, server), null, null);
        nav.selectModule("qol_unified");
        nav.setQuery("shulker");
        assertEquals(List.of("  HOME", "V qol_unified", "  v inventory 1", "  * shulker_preview",
                "V unified_server", "  v server 1", "    configuration"), visible(nav));
        nav.select("unified_server", "configuration");
        assertEquals("unified_server", nav.activeModule());
        nav.setQuery("");
        assertEquals(List.of("  HOME", "v server 1", "* configuration"), visible(nav));
    }

    @Test
    void aModuleWithoutFeaturesShowsItsNote() {
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(optimizations), null, null);
        assertFalse(nav.hasFeatures());
        assertEquals(List.of("* HOME", "- NO_FEATURES"), visible(nav));
        assertNull(nav.selected());
    }

    @Test
    void aContextualEntryPointPreselectsItsFeature() {
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol, optimizations), "qol_unified", "sound_control");
        assertEquals("sound_control", nav.selected());
        assertEquals("qol_unified", nav.selectedModule());
        assertTrue(nav.isExpanded("qol_unified", "audio"));
    }

    @Test
    void aMissingPreselectionFallsBackToHomeNeverToAnotherFeature() {
        assertTrue(new WorkspaceNavigation(List.of(qol), "qol_unified", "missing").isHome(),
                "removed or renamed feature");
        assertTrue(new WorkspaceNavigation(List.of(qol), "graphics", "food_hud").isHome(), "module not installed");
        assertTrue(new WorkspaceNavigation(List.of(qol), null, "food_hud").isHome(), "a feature id alone is not enough");
        assertTrue(new WorkspaceNavigation(List.of(qol, optimizations), "unified_optimizations", "food_hud").isHome(),
                "same id in another module is a different feature");
    }

    @Test
    void categoriesExpandAndCollapseAndSeveralStayOpen() {
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol), "qol_unified", "food_hud");
        nav.clickCategory("qol_unified", "inventory");
        assertEquals("shulker_preview", nav.selected(), "expanding selects its first feature");
        assertTrue(nav.isExpanded("hud") && nav.isExpanded("inventory"));
        nav.clickCategory("qol_unified", "inventory");
        assertFalse(nav.isExpanded("inventory"));
        assertEquals("shulker_preview", nav.selected(), "collapsing keeps the selection");
        nav.setExpanded("qol_unified", "audio", true);
        assertEquals("shulker_preview", nav.selected(), "keyboard expansion does not select");
    }

    @Test
    void searchSpansModulesShowsTheOwningModuleAndRestoresExpansion() {
        Module other = new Module("graphics", "k.g", List.of(new Feature("look", "k.l", "shaders", "k.sh", "Shaders",
                "Saturation of colors")));
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol, optimizations, other), "qol_unified", "food_hud");
        nav.setQuery("SATURACAO");
        assertEquals(List.of("  HOME", "V qol_unified", "  v hud 1", "  * food_hud",
                "      food_hud.saturation_overlay"), visible(nav), "accent-insensitive; modules without matches are hidden");
        nav.setQuery("saturation");
        assertEquals(List.of("  HOME", "V qol_unified", "  v hud 1", "  * food_hud", "      food_hud.saturation_overlay",
                "V graphics", "  v look 1", "    shaders"), visible(nav), "results from every module, under it");
        nav.setQuery("predominant");
        assertEquals("shulker_preview", nav.selected(), "the panel follows the first match");
        nav.setQuery("nothing at all");
        assertFalse(nav.hasResults());
        nav.setQuery("");
        assertTrue(nav.isExpanded("qol_unified", "hud") && nav.isExpanded("qol_unified", "inventory"),
                "clearing restores the expansion plus the selection's category");
        assertFalse(nav.isExpanded("qol_unified", "audio"));
    }

    @Test
    void sameFeatureIdInTwoModulesStaysDistinct() {
        Module a = new Module("a", "k.a", List.of(new Feature("c", "k.c", "x", "k.x", "X", "")));
        Module b = new Module("b", "k.b", List.of(new Feature("c", "k.c", "x", "k.x", "X", "")));
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(a, b), "b", "x");
        assertEquals("b", nav.selectedModule());
        assertEquals(1, selectedCount(nav));
    }

    // ---- R2.3: Kotlin semantics the Java translation must keep ----

    /** BL-US2 (US1): the shared fold keeps Japanese, Indic and Thai marks; inner spacing is kept as before. */
    @Test
    void normalizeKeepsMeaningfulMarks() {
        assertEquals("ダイヤモンド", WorkspaceNavigation.normalize("ダイヤモンド"));
        assertFalse(WorkspaceNavigation.normalize("ダイヤモンド").contains(WorkspaceNavigation.normalize("タイヤ")));
        assertFalse(WorkspaceNavigation.normalize("काँच").equals(WorkspaceNavigation.normalize("कैंची")));
        assertEquals("a  b", WorkspaceNavigation.normalize(" A  B "));
        assertEquals("musica", WorkspaceNavigation.normalize("Música"));
        assertTrue(WorkspaceNavigation.normalize("다이아몬드").contains(WorkspaceNavigation.normalize("다이아모")));
        // Q-USR12 (US2): optional Arabic marks are ignored, letters are not.
        assertEquals(WorkspaceNavigation.normalize("اخضر"), WorkspaceNavigation.normalize("أخضر"));
        assertEquals(WorkspaceNavigation.normalize("مسمد"), WorkspaceNavigation.normalize("مسمِّد"));
        assertFalse(WorkspaceNavigation.normalize("تفاحة").equals(WorkspaceNavigation.normalize("تفاحه")));
    }

    /**
     * Kotlin's trim() removed Unicode whitespace and space separators; Java's String.trim() would keep a no-break
     * space (U+00A0), which is easy to type or paste, and the search would then find nothing.
     */
    @Test
    void searchIgnoresSurroundingUnicodeSpacesLikeKotlinTrim() {
        assertEquals("saturacao", WorkspaceNavigation.normalize("  Saturação \t"));
        assertEquals("", WorkspaceNavigation.normalize("  "));
        assertEquals("", WorkspaceNavigation.normalize(null));
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(qol), null, null);
        nav.setQuery(" ");
        assertFalse(nav.searching(), "a lone no-break space is no search");
        nav.setQuery(" predominant ");
        assertEquals("shulker_preview", nav.selected());
    }

    /** Data-class defaults and value equality, kept by the records. */
    @Test
    void recordsKeepTheFormerDefaultsAndValueEquality() {
        Feature plain = new Feature("c", "k.c", "x", "k.x", "X", "");
        assertEquals(List.of(), plain.settings());
        assertFalse(plain.experimental());
        assertEquals(plain, new Feature("c", "k.c", "x", "k.x", "X", "", List.of(), false));
        assertFalse(new Module("m", "k.m", List.of()).failed());
        assertEquals(List.of(), new Setting("s", "k.s", "S").optionLabels());
        assertNull(new Row(WorkspaceNavigation.Kind.HOME, "", null, null, null, 0, false, true, false, 0).note());
    }

    /** The categories keep the order of their first feature (Kotlin's distinct()). */
    @Test
    void categoriesKeepFirstFeatureOrder() {
        Module mixed = new Module("m", "k.m", List.of(new Feature("b", "k.b", "1", "k.1", "1", ""),
                new Feature("a", "k.a", "2", "k.2", "2", ""), new Feature("b", "k.b", "3", "k.3", "3", "")));
        WorkspaceNavigation nav = new WorkspaceNavigation(List.of(mixed), null, null);
        assertEquals(List.of("b", "a"), nav.categories("m"));
        assertEquals(List.of(), nav.categories("missing"));
    }

    // ---- Persistent expansion (§29.3) ----

    @Test
    void savedExpansionIsRestoredAndHomeOpensNothingByItself() {
        var nav = new WorkspaceNavigation(List.of(qol, optimizations), null, null,
                Map.of("qol_unified", false), Map.of("qol_unified/hud", true));
        assertTrue(nav.isHome());
        assertFalse(nav.isModuleExpanded("qol_unified"), "collapsed QoL stays collapsed on Home");
        assertTrue(nav.isModuleExpanded("unified_optimizations"), "a module without a choice starts expanded");
        assertTrue(nav.isExpanded("qol_unified", "hud"));
        assertFalse(nav.isExpanded("qol_unified", "inventory"), "a category without a choice starts collapsed");
        assertEquals(List.of("* HOME", "v hud 2", "  food_hud", "  target_info", "> inventory 1", "> audio 1"),
                visible(nav), "the active module's categories, with the saved expansion");
        assertTrue(nav.moduleChoices().isEmpty() && nav.categoryChoices().isEmpty(), "restoring records nothing");
    }

    @Test
    void aRestoredFeatureOpensItsPathForTheSessionOnly() {
        var nav = new WorkspaceNavigation(List.of(qol, optimizations), "qol_unified", "sound_control",
                Map.of("qol_unified", false), Map.of("qol_unified/audio", false));
        assertTrue(nav.isModuleExpanded("qol_unified") && nav.isExpanded("qol_unified", "audio"),
                "the restored feature is reachable");
        assertTrue(nav.moduleChoices().isEmpty() && nav.categoryChoices().isEmpty(),
                "the saved choices are not overwritten by restoring");
    }

    @Test
    void thePlayersTogglesAreRecordedByStableIds() {
        var nav = new WorkspaceNavigation(List.of(qol, optimizations), null, null);
        nav.clickModule("qol_unified"); // expanded by default: collapses
        nav.clickModule("qol_unified"); // expands and selects its first feature
        nav.setModuleExpanded("unified_optimizations", false);
        nav.clickCategory("qol_unified", "inventory");
        nav.setExpanded("qol_unified", "audio", true);
        nav.setExpanded("qol_unified", "audio", false);
        assertEquals(Map.of("qol_unified", true, "unified_optimizations", false), nav.moduleChoices());
        assertEquals(Map.of("qol_unified/inventory", true, "qol_unified/audio", false), nav.categoryChoices());
        assertFalse(nav.categoryChoices().containsKey("qol_unified/hud"),
                "the category a selection opened is not the player's choice");
    }

    @Test
    void searchingNeverRecordsAndClearingRestoresTheChosenState() {
        var nav = new WorkspaceNavigation(List.of(qol, optimizations), null, null,
                Map.of("qol_unified", true), Map.of("qol_unified/hud", true));
        nav.setQuery("shulker");
        nav.setExpanded("qol_unified", "audio", true); // keyboard during a search
        nav.setModuleExpanded("unified_optimizations", false);
        nav.select("qol_unified", "sound_control");
        nav.setQuery("");
        assertTrue(nav.moduleChoices().isEmpty() && nav.categoryChoices().isEmpty(), "nothing recorded by search");
        assertTrue(nav.isExpanded("qol_unified", "hud"), "the saved category is open again");
        // The chosen feature's category stays open for this session, as before (§22), but is not a saved choice.
        assertTrue(nav.isExpanded("qol_unified", "audio"));
    }

    @Test
    void openFromHomeIsRememberedAndUnknownEntriesAreIgnored() {
        var nav = new WorkspaceNavigation(List.of(qol), null, null,
                Map.of("unified_graphics", false), Map.of("qol_unified/removed_category", true, "x/y", true));
        assertTrue(nav.isModuleExpanded("qol_unified"));
        assertEquals(List.of("hud", "inventory", "audio"), nav.categories("qol_unified"));
        nav.openModule("qol_unified");
        assertEquals(Map.of("qol_unified", true), nav.moduleChoices());
        assertEquals(Map.of("qol_unified/hud", true), nav.categoryChoices());
    }
}
