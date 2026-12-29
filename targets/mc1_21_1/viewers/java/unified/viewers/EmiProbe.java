package unified.viewers;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import unified.client.era.ClientEra;
import unified.qol.core.gui.GuiRect;

/**
 * Observes EMI (1.21 and 1.21.1, its last official releases). Its public API tells neither the found items, nor where
 * the search field is, nor whether EMI has loaded: this test reads those three by name. Unified itself never does.
 */
@EmiEntrypoint
public final class EmiProbe implements EmiPlugin, Viewer {
    private volatile int starts;

    public EmiProbe() {
        ALL.add(this);
    }

    @Override
    public void register(EmiRegistry registry) {
        starts++;
    }

    @Override
    public String name() {
        return "EMI";
    }

    @Override
    public String modId() {
        return "emi";
    }

    private static Object internal(String type, String member, boolean method) {
        try {
            Class<?> owner = Class.forName("dev.emi.emi." + type);
            return method ? owner.getMethod(member).invoke(null) : owner.getField(member).get(null);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError("another EMI: " + type + "." + member, e);
        }
    }

    @Override
    public boolean ready() {
        return (boolean) internal("runtime.EmiReloadManager", "isLoaded", true);
    }

    @Override
    public void search(String text) {
        EmiApi.setSearchText(text);
    }

    @Override
    public String searchText() {
        return EmiApi.getSearchText();
    }

    @Override
    public List<ItemStack> results() {
        return ((List<?>) internal("search.EmiSearch", "stacks", false)).stream()
                .map(found -> ((EmiIngredient) found).getEmiStacks().getFirst().getItemStack())
                .filter(stack -> !stack.isEmpty()).toList();
    }

    @Override
    public boolean searchFocused() {
        return EmiApi.isSearchFocused();
    }

    private static boolean itemAt(int x, int y) {
        return !EmiApi.getHoveredStack(x, y, false).isEmpty();
    }

    /** The box around every place right of the middle where EMI answers with an item. */
    @Override
    public GuiRect panel() {
        Screen screen = ClientEra.screen(Minecraft.getInstance());
        int left = Integer.MAX_VALUE;
        int top = Integer.MAX_VALUE;
        int right = 0;
        int bottom = 0;
        for (int y = 0; y < screen.height; y += 3) {
            for (int x = screen.width / 2; x < screen.width; x += 3) {
                if (itemAt(x, y)) {
                    left = Math.min(left, x);
                    top = Math.min(top, y);
                    right = Math.max(right, x);
                    bottom = Math.max(bottom, y);
                }
            }
        }
        return right == 0 ? null : new GuiRect(left, top, right - left + 1, bottom - top + 1);
    }

    /** Exclusion areas cut the panel, so the box around it proves nothing: asked point by point. */
    @Override
    public boolean covers(GuiRect area) {
        for (int y = area.y(); y < area.bottom(); y++) {
            for (int x = area.x(); x < area.right(); x++) {
                if (itemAt(x, y)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Override
    public List<GuiRect> otherAreas() {
        var field = (AbstractWidget) internal("screen.EmiScreenManager", "search", false);
        return List.of(new GuiRect(field.getX(), field.getY(), field.getWidth(), field.getHeight()));
    }

    /** EMI also searches identifiers, so English words that are in them are found without Unified. */
    @Override
    public boolean findsAlone(String query) {
        return query.equals("elytra") || query.equals("picareta diamond");
    }

    @Override
    public void showRecipes(ItemStack item) {
        EmiApi.displayRecipes(EmiStack.of(item));
    }

    @Override
    public void showUses(ItemStack item) {
        EmiApi.displayUses(EmiStack.of(item));
    }

    @Override
    public boolean recipesOpen() {
        Screen screen = ClientEra.screen(Minecraft.getInstance());
        return screen != null && screen.getClass().getName().equals("dev.emi.emi.screen.RecipeScreen");
    }

    @Override
    public int starts() {
        return starts;
    }
}
