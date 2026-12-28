package unified.server.common.era;

import java.util.UUID;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.level.Level;

/** Who owns an animal (1.21.4). */
public final class Owners {
    private Owners() {
    }

    /** The owner's id, or null. */
    public static UUID id(OwnableEntity entity) {
        return entity.getOwnerUUID();
    }

    /** The owner when this client has it loaded, or null; here only a player can be found. */
    public static LivingEntity loaded(OwnableEntity entity, Level level) {
        return entity.getOwner();
    }
}
