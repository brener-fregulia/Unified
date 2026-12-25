package net.fabricmc.fabric.api.entity;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.UUID;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;

/** Facade: a player without a client, whose packets go nowhere. Forge has no fake player of its own any more. */
public class FakePlayer extends ServerPlayer {
    private static final GameProfile DEFAULT =
            new GameProfile(UUID.fromString("41c82c87-7afb-4024-ba57-13d2c99cae77"), "[Minecraft]");

    protected FakePlayer(ServerLevel level, GameProfile profile) {
        super(level.getServer(), level, profile, ClientInformation.createDefault());
        // Named in full: the player's own type of that name hides it here.
        var connection = new net.minecraft.network.Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection); // the loader keeps its per-connection state on the channel
        this.connection = new ServerGamePacketListenerImpl(level.getServer(), connection, this,
                CommonListenerCookie.createInitial(profile, false)) {
            @Override
            public void send(Packet<?> packet, ChannelFutureListener listener) {
            }
        };
    }

    public static FakePlayer get(ServerLevel level) {
        return get(level, DEFAULT);
    }

    public static FakePlayer get(ServerLevel level, GameProfile profile) {
        return new FakePlayer(level, profile);
    }
}
