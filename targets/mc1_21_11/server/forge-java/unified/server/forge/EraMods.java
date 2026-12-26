package unified.server.forge;

import java.util.Optional;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;

/** Forge's mod list: one instance on 1.21.11. */
final class EraMods {
    private EraMods() {
    }

    static Optional<? extends ModContainer> mod(String id) {
        return ModList.get().getModContainerById(id);
    }
}
