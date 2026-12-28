package unified.qol.core.era;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.ObjectInfo;
import net.minecraft.network.chat.contents.objects.PlayerSprite;

/** Vanilla's player-head glyph (version adapter). */
public final class EraHeads {
    private EraHeads() {
    }

    /** A player's head as a glyph whose plain text is empty. */
    public static MutableComponent head(PlayerSprite sprite) {
        return Component.object(sprite, Component.empty());
    }

    /** The player sprite of a head glyph, from vanilla or {@link #head}; null for another object. */
    public static PlayerSprite playerSprite(ObjectInfo object) {
        return object instanceof PlayerSprite sprite ? sprite : null;
    }
}
