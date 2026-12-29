package unified.viewers;

import java.util.ArrayList;
import java.util.List;
import me.shedaniel.math.Rectangle;
import me.shedaniel.rei.api.client.REIRuntime;
import me.shedaniel.rei.api.client.gui.widgets.TextField;
import me.shedaniel.rei.api.client.gui.widgets.WidgetWithBounds;
import me.shedaniel.rei.api.client.plugins.REIClientPlugin;
import me.shedaniel.rei.api.client.registry.entry.EntryRegistry;
import me.shedaniel.rei.api.client.search.method.InputMethodRegistry;
import me.shedaniel.rei.api.client.view.ViewSearchBuilder;
import me.shedaniel.rei.api.common.entry.EntryStack;
import me.shedaniel.rei.api.common.entry.type.VanillaEntryTypes;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.item.ItemStack;
import unified.client.era.ClientEra;
import unified.qol.core.gui.GuiRect;

/** Observes REI through its public API. */
public class ReiProbe implements REIClientPlugin, Viewer {
    private volatile int starts;

    public ReiProbe() {
        ALL.add(this);
    }

    @Override
    public void registerInputMethods(InputMethodRegistry registry) {
        starts++;
    }

    @Override
    public String name() {
        return "REI";
    }

    @Override
    public String modId() {
        return "roughlyenoughitems";
    }

    @Override
    public boolean ready() {
        return !EntryRegistry.getInstance().isReloading() && EntryRegistry.getInstance().size() > 0
                && REIRuntime.getInstance().getOverlay().isPresent() && field() != null;
    }

    @Override
    public String searchText() {
        return field().getText();
    }

    @Override
    public void search(String text) {
        field().setText(text);
    }

    /** REI's API does not tell, so this looks at its search manager; a version without these names has the fixed wait. */
    @Override
    public boolean stillSearching() {
        try {
            Class<?> list = Class.forName("me.shedaniel.rei.impl.client.gui.widget.entrylist.EntryListSearchManager");
            Object manager = read(list.getField("INSTANCE").get(null), "searchManager");
            Object running = read(manager, "executor");
            return running != null && !((java.util.concurrent.Future<?>) read(running, "future")).isDone();
        } catch (ReflectiveOperationException | ClassCastException e) {
            return false;
        }
    }

    private static Object read(Object owner, String field) throws ReflectiveOperationException {
        var f = owner.getClass().getDeclaredField(field);
        f.setAccessible(true);
        return f.get(owner);
    }

    private static TextField field() {
        return REIRuntime.getInstance().getSearchTextField();
    }

    @Override
    public List<ItemStack> results() {
        return REIRuntime.getInstance().getOverlay().orElseThrow().getEntryList().getEntries()
                .filter(e -> e.getValue() instanceof ItemStack).map(e -> (ItemStack) e.getValue()).toList();
    }

    @Override
    public boolean searchFocused() {
        return field() != null && field().isFocused();
    }

    @Override
    public GuiRect panel() {
        var overlay = REIRuntime.getInstance().getOverlay();
        if (overlay.isEmpty() || !REIRuntime.getInstance().isOverlayVisible()) {
            return null;
        }
        Rectangle b = overlay.get().getBounds();
        return b.width <= 0 ? null : new GuiRect(b.x, b.y, b.width, b.height);
    }

    @Override
    public List<GuiRect> otherAreas() {
        List<GuiRect> areas = new ArrayList<>();
        if (field() instanceof WidgetWithBounds widget) {
            areas.add(rect(widget.getBounds()));
        }
        REIRuntime.getInstance().getOverlay().flatMap(o -> o.getFavoritesList())
                .filter(list -> list.getEntries().findAny().isPresent() && list instanceof WidgetWithBounds)
                .ifPresent(list -> areas.add(rect(((WidgetWithBounds) list).getBounds())));
        return areas;
    }

    private static GuiRect rect(Rectangle b) {
        return new GuiRect(b.x, b.y, b.width, b.height);
    }

    /** REI searches identifiers by default, so English words that are in them are found without Unified. */
    @Override
    public boolean findsAlone(String query) {
        return query.equals("elytra") || query.equals("picareta diamond");
    }

    @Override
    public void showRecipes(ItemStack item) {
        ViewSearchBuilder.builder().addRecipesFor(EntryStack.of(VanillaEntryTypes.ITEM, item)).open();
    }

    @Override
    public void showUses(ItemStack item) {
        ViewSearchBuilder.builder().addUsagesFor(EntryStack.of(VanillaEntryTypes.ITEM, item)).open();
    }

    @Override
    public boolean recipesOpen() {
        Screen screen = ClientEra.screen(Minecraft.getInstance());
        return screen != null && screen.getClass().getName().startsWith("me.shedaniel.rei.");
    }

    @Override
    public int starts() {
        return starts;
    }
}
