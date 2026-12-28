package unified.settings.forgetest;

import java.util.List;
import java.util.Optional;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.forgespi.language.IModInfo;

/** Forge's mod list: one instance on 1.21.11. */
public final class TestMods {
    private TestMods() {
    }

    static Optional<? extends ModContainer> mod(String id) {
        return ModList.get().getModContainerById(id);
    }

    public static boolean isLoaded(String id) {
        return ModList.get().isLoaded(id);
    }

    static List<IModInfo> all() {
        return ModList.get().getMods();
    }
}
