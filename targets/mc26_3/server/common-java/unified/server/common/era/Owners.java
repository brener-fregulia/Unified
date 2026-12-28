package unified.server.common.era;

import java.util.UUID;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.Level;

/** Who owns an animal (version adapter). */
public final class Owners {
    private Owners() {
    }

    /** The owner's id, or null. */
    public static UUID id(OwnableEntity entity) {
        EntityReference<LivingEntity> reference = entity.getOwnerReference();
        return reference == null ? null : reference.getUUID();
    }

    /** The owner when this client has it loaded, or null. */
    public static LivingEntity loaded(OwnableEntity entity, Level level) {
        EntityReference<LivingEntity> reference = entity.getOwnerReference();
        return reference == null ? null : reference.getEntity(level, LivingEntity.class);
    }
}
