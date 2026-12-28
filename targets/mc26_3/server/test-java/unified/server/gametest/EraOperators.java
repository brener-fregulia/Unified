package unified.server.gametest;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.LevelBasedPermissionSet;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionSet;

/** A command source with an operator level (vanilla's numbers), however this version writes it. */
final class EraOperators {
    static final int NONE = 0;
    static final int GAMEMASTER = 2;
    static final int ADMIN = 3;
    static final int OWNER = 4;

    private EraOperators() {
    }

    static CommandSourceStack with(CommandSourceStack source, int level) {
        return source.withPermission(level == NONE ? PermissionSet.NO_PERMISSIONS
                : LevelBasedPermissionSet.forLevel(PermissionLevel.byId(level)));
    }
}
