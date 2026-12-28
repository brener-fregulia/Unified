package unified.qol.feature.chatheads;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.MapCodec;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentContents;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.resources.ResourceLocation;

/**
 * A player's head as text before 1.21.9, which has no player glyph: a component whose plain text is empty and whose
 * styled text is one character in a private font ({@link HeadFont}) that draws the skin. Chat keeps wrapping, scrolling,
 * scaling and fading it like any other character. Skins come from the game's own skin cache and default skins.
 */
public final class PlayerHeads {
    private PlayerHeads() {
    }

    static MutableComponent glyph(GameProfile player) {
        return MutableComponent.create(new Head(player, HeadFont.of("player/" + player.getId(), () -> {
            Supplier<PlayerSkin> skin = Minecraft.getInstance().getSkinManager().lookupInsecure(player);
            return () -> skin.get().texture(); // the player's default skin until vanilla has loaded the real one
        })));
    }

    /** An offline player who wears one of vanilla's own textures (path under {@code textures/}). */
    static MutableComponent sample(String name, String texture, String model) {
        var id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        var skin = ResourceLocation.withDefaultNamespace("textures/" + texture + ".png");
        return MutableComponent.create(new Head(new GameProfile(id, name), HeadFont.of("sample/" + texture, () -> () -> skin)));
    }

    /** Whose head {@code component} itself is; null for any other text. */
    public static GameProfile player(Component component) {
        return component.getContents() instanceof Head head ? head.player : null;
    }

    /** The skin texture a head draws now (tests). */
    public static String skinForDevelopment(Component head) {
        return HeadFont.skinForDevelopment(((Head) head.getContents()).font);
    }

    /** Two heads are equal when the player is; if anything ever writes one out, it is empty text. */
    private record Head(GameProfile player, ResourceLocation font) implements ComponentContents {
        private static final MapCodec<ComponentContents> AS_TEXT = PlainTextContents.TYPE.codec()
                .xmap(text -> text, head -> PlainTextContents.EMPTY);
        private static final Type<ComponentContents> TYPE = new Type<>(AS_TEXT, "text");

        @Override
        public <T> Optional<T> visit(FormattedText.StyledContentConsumer<T> consumer, Style style) {
            return consumer.accept(style.withFont(font), HeadFont.CHARACTER);
        }

        @Override
        public Type<?> type() {
            return TYPE;
        }
    }
}
