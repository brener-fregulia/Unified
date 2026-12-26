package unified.qol.core.era;

import java.util.stream.Stream;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.objects.ObjectInfo;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import unified.qol.mixin.CommandSuggestionsEraAccessor;

/** Minecraft calls whose shape changed in 26.1 (version adapter). */
public final class EraCalls {
    private EraCalls() {}

    /** Shows a line above the hotbar. */
    public static void overlayMessage(LocalPlayer player, Component message) {
        player.sendOverlayMessage(message);
    }

    public static int chunkX(ChunkPos chunk) {
        return chunk.x();
    }

    public static int chunkZ(ChunkPos chunk) {
        return chunk.z();
    }

    public static Stream<TagKey<Item>> tags(ItemStack stack) {
        return stack.tags();
    }

    public static Stream<TagKey<Block>> tags(BlockState state) {
        return state.tags();
    }

    /** A player's head as a glyph whose plain text is empty. */
    public static MutableComponent head(PlayerSprite sprite) {
        return Component.object(sprite, Component.empty());
    }

    /** The same chat message with another content. */
    public static GuiMessage withContent(GuiMessage message, Component content) {
        return new GuiMessage(message.addedTime(), content, message.signature(), message.source(), message.tag());
    }

    /** Whether item stacks can be built: items have their components. */
    @SuppressWarnings("deprecation") // vanilla's own intrusive holder; the item is a constant
    public static boolean itemsBound() {
        return Items.STONE.builtInRegistryHolder().areComponentsBound();
    }

    /** The player sprite of a head glyph, from vanilla or {@link #head}; null for another object. */
    public static PlayerSprite playerSprite(ObjectInfo object) {
        return object instanceof PlayerSprite sprite ? sprite : null;
    }

    /** Whether the text the suggestions are for is a command. */
    public static boolean isCommand(CommandSuggestionsEraAccessor suggestions) {
        return suggestions.qolUnified$isCommand();
    }
}
