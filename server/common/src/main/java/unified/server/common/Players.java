package unified.server.common;

import com.mojang.authlib.GameProfile;
import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;

/** Who a player is, from what the server or client already knows; never a network lookup. */
public final class Players {
    private Players() {
    }

    public static String name(GameProfile profile) {
        return profile.name();
    }

    public static UUID id(GameProfile profile) {
        return profile.id();
    }

    /** The name the server remembers for this player, or {@code null}. */
    public static String remembered(MinecraftServer server, UUID id) {
        return server.services().nameToIdCache().get(id).map(NameAndId::name).orElse(null);
    }

    public static void remember(MinecraftServer server, UUID id, String name) {
        server.services().nameToIdCache().add(new NameAndId(id, name));
    }

    /** Whether this player owns the singleplayer world the server runs. */
    public static boolean ownsWorld(MinecraftServer server, ServerPlayer player) {
        return server.isSingleplayerOwner(player.nameAndId());
    }

    public static void op(MinecraftServer server, ServerPlayer player) {
        server.getPlayerList().op(player.nameAndId());
    }

    public static ServerLevel level(ServerPlayer player) {
        return player.level();
    }
}
