package unified.server.neoforge;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.Permission;

/** Until 26.3 a command accepts any predicate. */
final class EraCommandPermissions {
    private EraCommandPermissions() {
    }

    static Predicate<CommandSourceStack> of(Predicate<CommandSourceStack> permission, Permission level) {
        return permission;
    }
}
