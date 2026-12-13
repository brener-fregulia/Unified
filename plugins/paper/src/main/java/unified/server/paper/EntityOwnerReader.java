package unified.server.paper;

import com.destroystokyo.paper.profile.PlayerProfile;
import java.util.UUID;
import org.bukkit.Server;
import org.bukkit.entity.Camel;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import unified.protocol.capability.EntityOwner;
import unified.protocol.server.Extracted;

/**
 * {@code unified:entity_owner} on Paper (TI-O1), public API only. The owner is {@link Tameable#getOwnerUniqueId()};
 * {@code getOwner()} is never called (for an offline owner it may read the player's data file). The name comes from
 * the owner online, then {@link PlayerProfile#completeFromCache()}: Paper's filled-profile cache and the server's user
 * cache, no profile request (verified in Paper 26.3 build 273's bytecode). Main thread only; read-only.
 */
final class EntityOwnerReader {
    private EntityOwnerReader() {
    }

    /** Wolves, cats, parrots, nautiluses and the horse family; camels are always tamed and excluded. */
    static boolean eligible(Entity entity) {
        return entity instanceof Tameable && !(entity instanceof Camel);
    }

    static Extracted read(Server server, Entity entity, boolean names) {
        EntityOwner owner = owner(server, entity, names);
        return new Extracted(owner.revision(), owner.encode());
    }

    static EntityOwner owner(Server server, Entity entity, boolean names) {
        if (!(entity instanceof Tameable tameable) || !tameable.isTamed() || tameable.getOwnerUniqueId() == null) {
            return EntityOwner.none();
        }
        UUID id = tameable.getOwnerUniqueId();
        return EntityOwner.of(id, names ? name(server, id) : null);
    }

    static String name(Server server, UUID id) {
        Player online = server.getPlayer(id);
        if (online != null) {
            return online.getName();
        }
        PlayerProfile profile = server.createProfile(id);
        // Cache only: completeFromCache never asks the session service (see the class comment).
        profile.completeFromCache();
        return profile.getName();
    }
}
