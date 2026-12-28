package unified.server.common.era;

import java.util.UUID;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;

/** Who owns an animal (version adapter). */
public final class Owners {
    private Owners() {
    }

    /** The owner's id, or null. */
    public static UUID id(OwnableEntity entity) {
        EntityReference<LivingEntity> reference = entity.getOwnerReference();
        return reference == null ? null : reference.getUUID();
    }
}
