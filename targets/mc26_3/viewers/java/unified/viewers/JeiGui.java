package unified.viewers;

import mezz.jei.api.runtime.IBookmarkOverlay;
import mezz.jei.api.runtime.IIngredientListOverlay;
import mezz.jei.api.runtime.IJeiGuiRuntime;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.gui.navigation.ScreenRectangle;

/** Test only: where JEI keeps its GUI services, an object of its own since 26.3 (MV2.3 adapter). */
final class JeiGui {
    private JeiGui() {}

    static IJeiGuiRuntime of(IJeiRuntime runtime) {
        return runtime.getGuiRuntime();
    }

    static ScreenRectangle bounds(IIngredientListOverlay overlay) {
        return overlay.getBounds();
    }

    static ScreenRectangle bounds(IBookmarkOverlay overlay) {
        return overlay.getBounds();
    }

    static boolean displayed(IBookmarkOverlay overlay) {
        return overlay.isListDisplayed();
    }

    static boolean recipesOpen(IJeiRuntime runtime) {
        return runtime.getGuiRuntime().getRecipesGui().isOpen();
    }
}
