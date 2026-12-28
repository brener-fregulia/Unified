package unified.qol.core.era;

import net.minecraft.client.KeyMapping;
import org.jspecify.annotations.Nullable;

/** Every registered key mapping by name (version adapter). */
public final class EraKeys {
    private EraKeys() {
    }

    public static @Nullable KeyMapping get(String name) {
        return KeyMapping.get(name);
    }
}
