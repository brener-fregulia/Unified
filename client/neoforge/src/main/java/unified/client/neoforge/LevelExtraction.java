package unified.client.neoforge;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import net.minecraft.client.multiplayer.ClientLevel;

/** Who draws gizmos each frame; called by the Mixin on Minecraft's level extraction. */
public final class LevelExtraction {
    private static final List<Consumer<ClientLevel>> LISTENERS = new CopyOnWriteArrayList<>();

    private LevelExtraction() {
    }

    static void add(Consumer<ClientLevel> listener) {
        LISTENERS.add(listener);
    }

    public static void run(ClientLevel level) {
        LISTENERS.forEach(listener -> listener.accept(level));
    }
}
