package unified.settings

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import unified.settings.ui.WorkspaceNavigation
import unified.settings.ui.WorkspaceNavigation.Feature
import unified.settings.ui.WorkspaceNavigation.Kind
import unified.settings.ui.WorkspaceNavigation.Module
import unified.settings.ui.WorkspaceNavigation.Setting

/** The shared sidebar model (unified-settings-integration.md §20.3), ported from QoL's SettingsNavigationTest. */
class WorkspaceNavigationTest {
    private val qolFeatures = listOf(
        Feature("hud", "k.hud", "food_hud", "k.food", "HUD de Comida", "Mostra sua saturação", listOf(
            Setting("tooltip", "k.t", "Valores de comida nas dicas", listOf("Desligado", "Com Shift", "Sempre")),
            Setting("saturation_overlay", "k.s", "Saturação na barra"))),
        Feature("hud", "k.hud", "target_info", "k.ti", "Target Info", "What you look at",
            listOf(Setting("show_mining_progress", "k.m", "Mining progress"))),
        Feature("inventory", "k.inv", "shulker_preview", "k.sp", "Shulker Preview", "Boxes",
            listOf(Setting("slot_icon_source", "k.i", "Content icon", listOf("First occupied slot", "Predominant item")))),
        Feature("audio", "k.audio", "sound_control", "k.sc", "Sound Control", "Volumes"))
    private val qol = Module("qol_unified", "k.qol", qolFeatures)
    private val optimizations = Module("unified_optimizations", "k.opt", emptyList())

    private fun visible(nav: WorkspaceNavigation): List<String> = nav.rows { _, _ -> false }.map { r ->
        val pad = "  ".repeat(r.depth)
        pad + when (r.kind) {
            Kind.HOME -> (if (r.selected) "* " else "  ") + "HOME"
            Kind.MODULE -> (if (r.expanded) "V " else "> ") + r.moduleId
            Kind.CATEGORY -> (if (r.expanded) "v " else "> ") + r.categoryId + " " + r.count
            Kind.FEATURE -> (if (r.selected) "* " else "  ") + r.featureId
            Kind.SETTING -> "    " + r.featureId + "." + r.settingKey
            Kind.NOTE -> "- " + r.note
        }
    }

    @Test
    fun singleModuleShowsItsCategoriesDirectlyLikeTheQolWorkspace() {
        val nav = WorkspaceNavigation(listOf(qol), null, null)
        assertFalse(nav.showsModules())
        assertTrue(nav.isHome(), "opens on Home, not on the first feature")
        assertEquals(null, nav.selected())
        assertEquals(listOf("* HOME", "> hud 2", "> inventory 1", "> audio 1"), visible(nav))
        nav.select("qol_unified", "food_hud")
        assertEquals(listOf("  HOME", "v hud 2", "* food_hud", "  target_info", "> inventory 1", "> audio 1"),
            visible(nav))
    }

    @Test
    fun homeStaysReachableAndOpenModuleSelectsItsFirstFeature() {
        val nav = WorkspaceNavigation(listOf(qol, optimizations), null, null)
        nav.openModule("unified_optimizations")
        assertTrue(nav.isHome(), "a module without features cannot be opened")
        nav.openModule("qol_unified")
        assertEquals("food_hud", nav.selected())
        assertFalse(nav.isHome())
        nav.setQuery("predominant")
        assertEquals("HOME", visible(nav).first().trim(), "Home is listed while searching")
        nav.selectHome()
        assertTrue(nav.isHome())
        assertEquals("predominant", nav.query(), "Home keeps the search text")
        assertEquals(1, nav.rows { _, _ -> false }.count { it.selected }, "only Home is selected")
        nav.setQuery("")
        assertTrue(nav.isHome(), "clearing the search stays on Home")
        nav.clickCategory("qol_unified", "audio")
        assertEquals("sound_control", nav.selected(), "a category click from Home selects its first feature")
    }

    @Test
    fun clickingAModuleFromHomeSelectsItsFirstFeature() {
        val nav = WorkspaceNavigation(listOf(qol, optimizations), null, null)
        nav.clickModule("qol_unified") // expanded at start: collapses, Home stays
        assertTrue(nav.isHome())
        nav.clickModule("qol_unified")
        assertEquals("food_hud", nav.selected())
    }

    @Test
    fun bothModulesAddATopLevelRowAndOptimizationsSaysItHasNoFeatures() {
        val nav = WorkspaceNavigation(listOf(qol, optimizations), null, null)
        assertTrue(nav.showsModules())
        nav.select("qol_unified", "food_hud")
        assertEquals(listOf("  HOME", "V qol_unified", "  v hud 2", "  * food_hud", "    target_info",
            "  > inventory 1", "  > audio 1", "V unified_optimizations", "  - NO_FEATURES"), visible(nav))
        nav.clickModule("qol_unified")
        assertEquals(listOf("  HOME", "> qol_unified", "V unified_optimizations", "  - NO_FEATURES"), visible(nav))
        assertEquals("food_hud", nav.selected(), "collapsing a module keeps the selection")
        nav.clickModule("qol_unified")
        assertTrue(nav.isModuleExpanded("qol_unified"))
    }

    @Test
    fun aModuleWithoutFeaturesShowsOnlyHome() {
        val nav = WorkspaceNavigation(listOf(optimizations), null, null)
        assertFalse(nav.hasFeatures())
        assertEquals(listOf("* HOME"), visible(nav))
        assertEquals(null, nav.selected())
    }

    @Test
    fun aContextualEntryPointPreselectsItsFeature() {
        val nav = WorkspaceNavigation(listOf(qol, optimizations), "qol_unified", "sound_control")
        assertEquals("sound_control", nav.selected())
        assertEquals("qol_unified", nav.selectedModule())
        assertTrue(nav.isExpanded("qol_unified", "audio"))
    }

    @Test
    fun aMissingPreselectionFallsBackToHomeNeverToAnotherFeature() {
        assertTrue(WorkspaceNavigation(listOf(qol), "qol_unified", "missing").isHome(), "removed or renamed feature")
        assertTrue(WorkspaceNavigation(listOf(qol), "graphics", "food_hud").isHome(), "module not installed")
        assertTrue(WorkspaceNavigation(listOf(qol), null, "food_hud").isHome(), "a feature id alone is not enough")
        assertTrue(WorkspaceNavigation(listOf(qol, optimizations), "unified_optimizations", "food_hud").isHome(),
            "same id in another module is a different feature")
    }

    @Test
    fun categoriesExpandAndCollapseAndSeveralStayOpen() {
        val nav = WorkspaceNavigation(listOf(qol), "qol_unified", "food_hud")
        nav.clickCategory("qol_unified", "inventory")
        assertEquals("shulker_preview", nav.selected(), "expanding selects its first feature")
        assertTrue(nav.isExpanded("hud") && nav.isExpanded("inventory"))
        nav.clickCategory("qol_unified", "inventory")
        assertFalse(nav.isExpanded("inventory"))
        assertEquals("shulker_preview", nav.selected(), "collapsing keeps the selection")
        nav.setExpanded("qol_unified", "audio", true)
        assertEquals("shulker_preview", nav.selected(), "keyboard expansion does not select")
    }

    @Test
    fun searchSpansModulesShowsTheOwningModuleAndRestoresExpansion() {
        val other = Module("graphics", "k.g", listOf(Feature("look", "k.l", "shaders", "k.sh", "Shaders",
            "Saturation of colors")))
        val nav = WorkspaceNavigation(listOf(qol, optimizations, other), "qol_unified", "food_hud")
        nav.setQuery("SATURACAO")
        assertEquals(listOf("  HOME", "V qol_unified", "  v hud 1", "  * food_hud", "      food_hud.saturation_overlay"),
            visible(nav), "accent-insensitive; modules without matches are hidden")
        nav.setQuery("saturation")
        assertEquals(listOf("  HOME", "V qol_unified", "  v hud 1", "  * food_hud", "      food_hud.saturation_overlay",
            "V graphics", "  v look 1", "    shaders"), visible(nav), "results from every module, under it")
        nav.setQuery("predominant")
        assertEquals("shulker_preview", nav.selected(), "the panel follows the first match")
        nav.setQuery("nothing at all")
        assertFalse(nav.hasResults())
        nav.setQuery("")
        assertTrue(nav.isExpanded("qol_unified", "hud") && nav.isExpanded("qol_unified", "inventory"),
            "clearing restores the expansion plus the selection's category")
        assertFalse(nav.isExpanded("qol_unified", "audio"))
    }

    @Test
    fun sameFeatureIdInTwoModulesStaysDistinct() {
        val a = Module("a", "k.a", listOf(Feature("c", "k.c", "x", "k.x", "X", "")))
        val b = Module("b", "k.b", listOf(Feature("c", "k.c", "x", "k.x", "X", "")))
        val nav = WorkspaceNavigation(listOf(a, b), "b", "x")
        assertEquals("b", nav.selectedModule())
        assertEquals(1, nav.rows { _, _ -> false }.count { it.selected })
    }
}
