package unified.server.common.era;

import java.util.UUID;
import net.minecraft.world.entity.OwnableEntity;

/** Who owns an animal (1.21.4). */
public final class Owners {
    private Owners() {
    }

    /** The owner's id, or null. */
    public static UUID id(OwnableEntity entity) {
        return entity.getOwnerUUID();
    }
}
