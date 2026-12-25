package unified.server.forge;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;

/**
 * 26.4 accepts only its own check of a permission set, which does not know the player, and Forge offers no other: the
 * operator level alone decides who may use {@code /unified}.
 */
final class EraCommandPermissions {
    private EraCommandPermissions() {
    }

    static Predicate<CommandSourceStack> of(Predicate<CommandSourceStack> permission, Permission level) {
        return new PermissionProviderCheck<>(new PermissionCheck.Require(level));
    }
}
