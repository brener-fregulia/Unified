package unified.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;

/** A group of key mappings on vanilla's Controls screen: an object since 1.21.9, a translation key before (version adapter). */
public final class KeyCategory {
    private final KeyMapping.Category category;

    private KeyCategory(KeyMapping.Category category) {
        this.category = category;
    }

    /** Registers the group; its name's translation key is {@code key.category.<namespace>.<path>}. Once per id. */
    public static KeyCategory of(String namespace, String path) {
        return new KeyCategory(KeyMapping.Category.register(Identifier.fromNamespaceAndPath(namespace, path)));
    }

    public KeyMapping key(String name, InputConstants.Type type, int code) {
        return new KeyMapping(name, type, code, category);
    }

    /** The name of the group a mapping is in, in the player's language. */
    public static String nameOf(KeyMapping mapping) {
        return mapping.getCategory().label().getString();
    }
}
