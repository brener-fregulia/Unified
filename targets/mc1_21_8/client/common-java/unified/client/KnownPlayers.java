package unified.client;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import unified.server.common.Players;

/** The names this client's own server remembers: 1.21.8 opens the cache only with a world. Never a network lookup. */
public final class KnownPlayers {
    private KnownPlayers() {
    }

    /** The remembered name, or {@code null}. */
    public static String name(Minecraft minecraft, UUID id) {
        var server = minecraft.getSingleplayerServer();
        return server == null ? null : Players.remembered(server, id);
    }
}
