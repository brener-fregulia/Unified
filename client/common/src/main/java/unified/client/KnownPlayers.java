package unified.client;

import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.server.players.NameAndId;

/** The names Minecraft remembers on this computer; never a network lookup. */
public final class KnownPlayers {
    private KnownPlayers() {
    }

    /** The remembered name, or {@code null}. */
    public static String name(Minecraft minecraft, UUID id) {
        return minecraft.services().nameToIdCache().get(id).map(NameAndId::name).orElse(null);
    }
}
