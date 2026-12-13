package unified.server.common;

import java.util.UUID;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import unified.protocol.capability.EntityOwner;
import unified.protocol.server.Extracted;

/**
 * {@code unified:entity_owner} (TI-O1): the owner of one already validated, loaded tamed animal. Read-only; server
 * thread only. Names come from the owner online on this server, then the server's own local user cache
 * ({@code Services.nameToIdCache().get(UUID)}, a map lookup); never {@code profileResolver}, a session service or a
 * player data file, so no network and no disk.
 */
final class EntityOwnerProvider {
    private EntityOwnerProvider() {
    }

    /** Animals the capability covers: tamable animals and the horse family. Camels are always "tamed" and excluded. */
    static boolean eligible(Entity entity) {
        return entity instanceof TamableAnimal || entity instanceof AbstractHorse && !(entity instanceof Camel);
    }

    static Extracted read(MinecraftServer server, Entity entity, boolean names) {
        EntityOwner owner = owner(server, entity, names);
        return new Extracted(owner.revision(), owner.encode());
    }

    static EntityOwner owner(MinecraftServer server, Entity entity, boolean names) {
        boolean tame = switch (entity) {
            case TamableAnimal animal -> animal.isTame();
            case AbstractHorse horse -> horse.isTamed();
            default -> false;
        };
        EntityReference<LivingEntity> reference = entity instanceof OwnableEntity ownable
                ? ownable.getOwnerReference() : null;
        if (!tame || reference == null) {
            return EntityOwner.none();
        }
        UUID id = reference.getUUID();
        return EntityOwner.of(id, names ? name(server, id) : null);
    }

    /** The owner's name from local sources only, or {@code null}. */
    static String name(MinecraftServer server, UUID id) {
        ServerPlayer online = server.getPlayerList().getPlayer(id);
        if (online != null) {
            return online.getGameProfile().name();
        }
        return server.services().nameToIdCache().get(id).map(NameAndId::name).orElse(null);
    }
}
