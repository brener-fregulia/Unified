package unified.server.forge;

import java.util.Optional;
import net.minecraftforge.fml.ModContainer;
import net.minecraftforge.fml.ModList;

/** Forge's mod list: static methods since 26.1. */
final class EraMods {
    private EraMods() {
    }

    static Optional<? extends ModContainer> mod(String id) {
        return ModList.getModContainerById(id);
    }
}
