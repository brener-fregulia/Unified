package unified.viewers;

import mezz.jei.api.runtime.IBookmarkOverlay;
import mezz.jei.api.runtime.IIngredientListOverlay;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.navigation.ScreenRectangle;
import unified.client.era.ClientEra;

/**
 * Test only: JEI before 26.3 keeps its GUI services on the runtime, and its API does not tell where the overlays are
 * (MV2.3 adapter). Their real place is read from the overlay itself by reflection; the product never does that.
 */
final class JeiGui {
    private JeiGui() {}

    static IJeiRuntime of(IJeiRuntime runtime) {
        return runtime;
    }

    static ScreenRectangle bounds(IIngredientListOverlay overlay) {
        return area(overlay);
    }

    static ScreenRectangle bounds(IBookmarkOverlay overlay) {
        return area(overlay);
    }

    static boolean displayed(IBookmarkOverlay overlay) {
        try {
            return (boolean) overlay.getClass().getMethod("isListDisplayed").invoke(overlay);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    static boolean recipesOpen(IJeiRuntime runtime) {
        return ClientEra.screen(Minecraft.getInstance()) == runtime.getRecipesGui();
    }

    private static ScreenRectangle area(Object overlay) {
        try {
            var field = overlay.getClass().getDeclaredField("contents");
            field.setAccessible(true);
            Object contents = field.get(overlay);
            var method = contents.getClass().getMethod("getBackgroundArea");
            Object r = method.invoke(contents);
            return new ScreenRectangle(get(r, "getX"), get(r, "getY"), get(r, "getWidth"), get(r, "getHeight"));
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static int get(Object rectangle, String getter) throws ReflectiveOperationException {
        return (int) rectangle.getClass().getMethod(getter).invoke(rectangle);
    }
}
