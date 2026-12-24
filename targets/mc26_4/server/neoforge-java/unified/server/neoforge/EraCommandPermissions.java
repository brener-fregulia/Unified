package unified.server.neoforge;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionProviderCheck;

/**
 * 26.4 accepts only its own check of a permission set, which does not know the player, and NeoForge 26.4.0 offers no
 * other: the operator level alone decides who may use {@code /unified}. NeoForge 26.4.1 has its own type.
 */
final class EraCommandPermissions {
    private EraCommandPermissions() {
    }

    static Predicate<CommandSourceStack> of(Predicate<CommandSourceStack> permission, Permission level) {
        return new PermissionProviderCheck<>(new PermissionCheck.Require(level));
    }
}
