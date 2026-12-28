package unified.qol.core.era;

import com.mojang.serialization.MapCodec;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.ObjectInfo;
import net.minecraft.network.chat.contents.objects.PlayerSprite;

/** Vanilla's player-head glyph (version adapter). */
public final class EraHeads {
    private EraHeads() {
    }

    /** A player's head as a glyph whose plain text is empty. */
    public static MutableComponent head(PlayerSprite sprite) {
        return Component.object(new Unnamed(sprite));
    }

    /** The player sprite of a head glyph, from vanilla or {@link #head}; null for another object. */
    public static PlayerSprite playerSprite(ObjectInfo object) {
        return object instanceof Unnamed head ? head.sprite : object instanceof PlayerSprite sprite ? sprite : null;
    }

    /** Objects have no fallback text here: their description is the plain text, and a sprite describes itself. */
    private record Unnamed(PlayerSprite sprite) implements ObjectInfo {
        private static final MapCodec<Unnamed> CODEC = PlayerSprite.MAP_CODEC.xmap(Unnamed::new, Unnamed::sprite);

        @Override
        public FontDescription fontDescription() {
            return sprite.fontDescription();
        }

        @Override
        public String description() {
            return "";
        }

        @Override
        public MapCodec<Unnamed> codec() {
            return CODEC;
        }
    }
}
