package unified.client.fabric;

import mezz.jei.api.runtime.IIngredientFilter;
import mezz.jei.api.runtime.IIngredientListOverlay;
import mezz.jei.api.runtime.IJeiRuntime;

/** JEI before 26.3 has its GUI services on the runtime itself (MV2.3 adapter). */
final class EraJei {
    private EraJei() {}

    static IIngredientFilter filter(IJeiRuntime runtime) {
        return runtime.getIngredientFilter();
    }

    static IIngredientListOverlay list(IJeiRuntime runtime) {
        return runtime.getIngredientListOverlay();
    }
}
