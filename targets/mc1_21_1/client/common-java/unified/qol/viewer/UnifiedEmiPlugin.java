package unified.qol.viewer;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiPlugin;
import dev.emi.emi.api.EmiRegistry;
import dev.emi.emi.api.widget.Bounds;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import unified.qol.core.gui.InventoryLayouts;
import unified.qol.core.gui.RecipeViewers;
import unified.qol.core.gui.RecipeViewers.SearchUse;

/**
 * Optional EMI integration (RV4; unified-search-v1.md §18), for the two releases with an official EMI: 1.21 and 1.21.1.
 * Found only by EMI, through the {@code emi} entry point on Fabric and {@link EmiEntrypoint} on NeoForge, so without EMI
 * this class, and every EMI type it names, is never loaded; EMI is compile-only, never bundled, never required.
 *
 * <p>EMI keeps its item panels clear of Unified's tabs and answers its own Ctrl+F. Its search stays its own: the public
 * API only takes aliases, which EMI reads once per reload and cannot remove, so the Unified Search switch could not act
 * at once (Q-USR13). Unified Settings says so.
 */
@EmiEntrypoint
public final class UnifiedEmiPlugin implements EmiPlugin, RecipeViewers.Viewer {
    private volatile boolean areasRegistered;

    public UnifiedEmiPlugin() {
        RecipeViewers.attach(RecipeViewers.EMI, this);
    }

    /** EMI calls this again, with a new registry, at every reload of its data. */
    @Override
    public void register(EmiRegistry registry) {
        registry.addGenericExclusionArea((screen, area) -> {
            if (screen instanceof AbstractContainerScreen<?> container) {
                InventoryLayouts.sideAreas(container)
                        .forEach(r -> area.accept(new Bounds(r.x(), r.y(), r.width(), r.height())));
            }
        });
        areasRegistered = true;
    }

    /** EMI's API does not tell whether its search is shown; the key is left to EMI, as without this class. */
    @Override
    public boolean searchShown() {
        return true;
    }

    /** EMI answers its own Ctrl+F. */
    @Override
    public boolean focusSearch() {
        return false;
    }

    @Override
    public boolean avoidsSideAreas() {
        return areasRegistered;
    }

    @Override
    public SearchUse searchUse() {
        return SearchUse.UNAVAILABLE;
    }
}
