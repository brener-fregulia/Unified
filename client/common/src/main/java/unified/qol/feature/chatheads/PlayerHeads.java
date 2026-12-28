package unified.qol.feature.chatheads;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import com.mojang.serialization.JsonOps;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.ObjectContents;
import net.minecraft.network.chat.contents.objects.PlayerSprite;
import net.minecraft.world.item.component.ResolvableProfile;
import unified.qol.core.era.EraHeads;

/**
 * A player's head as text: vanilla's own player glyph (base and hat layer), whose plain text is empty. Minecraft has it
 * since 1.21.9; an older target has its own version of this class (chat-heads-v1.md).
 */
public final class PlayerHeads {
    private PlayerHeads() {
    }

    static MutableComponent glyph(GameProfile player) {
        return glyph(ResolvableProfile.createResolved(player));
    }

    private static MutableComponent glyph(ResolvableProfile profile) {
        return EraHeads.head(new PlayerSprite(profile, true));
    }

    /** An offline player who wears one of vanilla's own textures (path under {@code textures/}), like a player_head. */
    static MutableComponent sample(String name, String texture, String model) {
        UUID id = UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8));
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        JsonArray ints = new JsonArray();
        for (int i : UUIDUtil.uuidToIntArray(id)) {
            ints.add(i);
        }
        json.add("id", ints);
        json.addProperty("texture", texture);
        json.addProperty("model", model);
        return glyph(ResolvableProfile.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow());
    }

    /** Whose head {@code component} itself is; null for any other text. */
    public static GameProfile player(Component component) {
        PlayerSprite sprite = sprite(component);
        return sprite == null ? null : sprite.player().partialProfile();
    }

    /** The skin texture and model a head draws now, and whether with its hat layer (tests). */
    public static String skinForDevelopment(Component head) {
        PlayerSprite sprite = sprite(head);
        var skin = Minecraft.getInstance().playerSkinRenderCache().getOrDefault(sprite.player()).playerSkin();
        return skin.body().texturePath() + " " + skin.model() + (sprite.hat() ? "" : " without hat");
    }

    private static PlayerSprite sprite(Component component) {
        return component.getContents() instanceof ObjectContents object ? EraHeads.playerSprite(object.contents()) : null;
    }
}
