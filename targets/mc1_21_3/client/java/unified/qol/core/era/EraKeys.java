package unified.qol.core.era;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.jspecify.annotations.Nullable;

/** Every registered key mapping by name: 1.21.3 has no such question, so the options' own list answers. */
public final class EraKeys {
    private EraKeys() {
    }

    public static @Nullable KeyMapping get(String name) {
        for (KeyMapping mapping : Minecraft.getInstance().options.keyMappings) {
            if (mapping.getName().equals(name)) {
                return mapping;
            }
        }
        return null;
    }
}
