package unified.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.resources.language.I18n;

/** A group of key mappings on vanilla's Controls screen, which is only a translation key before 1.21.9. */
public final class KeyCategory {
    private final String category;

    private KeyCategory(String category) {
        this.category = category;
    }

    /** The same translation key that later versions build from the id. */
    public static KeyCategory of(String namespace, String path) {
        return new KeyCategory("key.category." + namespace + "." + path);
    }

    public KeyMapping key(String name, InputConstants.Type type, int code) {
        return new KeyMapping(name, type, code, category);
    }

    /** The name of the group a mapping is in, in the player's language. */
    public static String nameOf(KeyMapping mapping) {
        return I18n.get(mapping.getCategory());
    }
}
