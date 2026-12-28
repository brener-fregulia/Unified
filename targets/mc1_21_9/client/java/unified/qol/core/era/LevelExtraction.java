package unified.qol.core.era;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;

/** Who wants to know that a frame reads the world; only Fabric's 1.21.9 adapter registers here (LevelExtractionMixin). */
public final class LevelExtraction {
    private static final List<Consumer<ClientLevel>> LISTENERS = new CopyOnWriteArrayList<>();

    private LevelExtraction() {
    }

    public static void register(Consumer<ClientLevel> listener) {
        LISTENERS.add(listener);
    }

    public static void run(ClientLevel level) {
        for (Consumer<ClientLevel> listener : LISTENERS) {
            listener.accept(level);
        }
    }
}
