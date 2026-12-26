package unified.qol.core.era;

import com.mojang.serialization.MapCodec;
import java.util.stream.Stream;
import net.minecraft.client.GuiMessage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.ObjectInfo;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import unified.qol.mixin.CommandSuggestionsEraAccessor;

/** Minecraft calls whose shape changed in 26.1, as 1.21.11 has them (version adapter). */
public final class EraCalls {
    private EraCalls() {}

    /** Shows a line above the hotbar. */
    public static void overlayMessage(LocalPlayer player, Component message) {
        player.displayClientMessage(message, true);
    }

    public static int chunkX(ChunkPos chunk) {
        return chunk.x;
    }

    public static int chunkZ(ChunkPos chunk) {
        return chunk.z;
    }

    public static Stream<TagKey<Item>> tags(ItemStack stack) {
        return stack.getTags();
    }

    public static Stream<TagKey<Block>> tags(BlockState state) {
        return state.getTags();
    }

    /** A player's head as a glyph whose plain text is empty. */
    public static MutableComponent head(PlayerSprite sprite) {
        return Component.object(new Unnamed(sprite));
    }

    /** The player sprite of a head glyph, from vanilla or {@link #head}; null for another object. */
    public static PlayerSprite playerSprite(ObjectInfo object) {
        return object instanceof Unnamed head ? head.sprite : object instanceof PlayerSprite sprite ? sprite : null;
    }

    /** Whether the text the suggestions are for is a command: vanilla decides it from the text each time. */
    public static boolean isCommand(CommandSuggestionsEraAccessor suggestions) {
        return suggestions.qolUnified$commandsOnly() || suggestions.qolUnified$input().getValue().startsWith("/");
    }

    /** The same chat message with another content. */
    public static GuiMessage withContent(GuiMessage message, Component content) {
        return new GuiMessage(message.addedTime(), content, message.signature(), message.tag());
    }

    /** Whether item stacks can be built: items have their components. */
    public static boolean itemsBound() {
        // Items always have them here; samples still wait for a world, as on later versions, for its data.
        return Minecraft.getInstance().level != null;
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
