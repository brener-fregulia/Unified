package unified.server.neoforge;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;
import net.minecraft.server.permissions.PermissionProviderCheck;
import unified.server.common.OperatorLevel;

/**
 * 26.4 accepts only its own check of a permission set, which does not know the player, and NeoForge 26.4.0 offers no
 * other: the operator level alone decides who may use {@code /unified}. NeoForge 26.4.1 has its own type.
 */
final class EraCommandPermissions {
    private EraCommandPermissions() {
    }

    static Predicate<CommandSourceStack> of(Predicate<CommandSourceStack> permission, OperatorLevel level) {
        return new PermissionProviderCheck<>(new PermissionCheck.Require(permission(level)));
    }

    /** The operator level alone, as vanilla checks it. */
    static boolean has(CommandSourceStack source, OperatorLevel level) {
        return source.permissions().hasPermission(permission(level));
    }

    static boolean has(ServerPlayer player, OperatorLevel level) {
        return player.permissions().hasPermission(permission(level));
    }

    private static Permission permission(OperatorLevel level) {
        return new Permission.HasCommandLevel(PermissionLevel.byId(level.id()));
    }
}
