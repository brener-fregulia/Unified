package unified.client;

import java.util.function.BiConsumer;
import java.util.function.Consumer;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.jspecify.annotations.Nullable;

/**
 * The {@code unified:companion} payload channel as the loader carries it: whole protocol frames as bytes, on the client
 * and on the integrated server. Nothing here interprets a frame, and an absent peer is never an error.
 */
public interface CompanionChannel {
    /** Declares the payload type, before any connection. Registration only; no traffic. */
    void register();

    /** Whether the server of this connection accepts frames. */
    boolean canSend();

    void send(byte[] frame);

    /** Receives the server's frames on the client thread, from now on. Called at most once. */
    void onClientFrame(Consumer<byte[]> receiver);

    /**
     * Whether an installed Unified Server serves this process's integrated server. On NeoForge it does not: one mod can
     * register the payload, and in a client that is Unified Client.
     */
    default boolean serverCompanionServes() {
        return true;
    }

    /** The integrated server's side; called at most once, and never when a server companion serves it. */
    void host(Host host);

    /** Sends a frame from the integrated server when the player's client accepts it. */
    void sendTo(ServerPlayer player, byte[] frame);

    /** The integrated server's companion; every call is on the server thread. */
    interface Host {
        /**
         * A player's connection starts. The answer receives that player's frames; null gives the player no companion, as if
         * none were installed.
         */
        @Nullable BiConsumer<ServerPlayer, byte[]> joined(ServerPlayer player, MinecraftServer server);

        void left(ServerPlayer player, MinecraftServer server);

        void ticked(MinecraftServer server);

        void stopped(MinecraftServer server);
    }
}
