package unified.client.fabric;

import mezz.jei.api.runtime.IIngredientFilter;
import mezz.jei.api.runtime.IIngredientListOverlay;
import mezz.jei.api.runtime.IJeiRuntime;

/** JEI since 26.3 groups its GUI services in one object (MV2.3 adapter). */
final class EraJei {
    private EraJei() {}

    static IIngredientFilter filter(IJeiRuntime runtime) {
        return runtime.getGuiRuntime().getIngredientFilter();
    }

    static IIngredientListOverlay list(IJeiRuntime runtime) {
        return runtime.getGuiRuntime().getIngredientListOverlay();
    }
}
