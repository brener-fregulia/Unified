package unified.server.common;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

/** Who a player is, from what the server already knows (1.21.5: whole profiles); never a network lookup. */
public final class Players {
    private Players() {
    }

    public static String name(GameProfile profile) {
        return profile.getName();
    }

    public static UUID id(GameProfile profile) {
        return profile.getId();
    }

    /** The name the server remembers for this player, or {@code null}. By id this cache answers without the network. */
    public static String remembered(MinecraftServer server, UUID id) {
        var cache = server.getProfileCache();
        return cache == null ? null : cache.get(id).map(GameProfile::getName).orElse(null);
    }

    public static void remember(MinecraftServer server, UUID id, String name) {
        server.getProfileCache().add(new GameProfile(id, name));
    }

    /** Whether this player owns the singleplayer world the server runs. */
    public static boolean ownsWorld(MinecraftServer server, ServerPlayer player) {
        return server.isSingleplayerOwner(player.getGameProfile());
    }

    public static void op(MinecraftServer server, ServerPlayer player) {
        server.getPlayerList().op(player.getGameProfile());
    }

    public static ServerLevel level(ServerPlayer player) {
        return player.serverLevel();
    }
}
