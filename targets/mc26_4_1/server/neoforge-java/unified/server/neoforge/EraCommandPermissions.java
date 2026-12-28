package unified.server.neoforge;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import net.neoforged.neoforge.server.permission.handler.NeoPermissionProviderCheck;
import unified.server.common.OperatorLevel;

/** NeoForge 26.4.1 wraps any predicate for the command tree, so a permissions mod decides here too. */
final class EraCommandPermissions {
    private EraCommandPermissions() {
    }

    static Predicate<CommandSourceStack> of(Predicate<CommandSourceStack> permission, OperatorLevel level) {
        return new NeoPermissionProviderCheck<>(source -> source instanceof CommandSourceStack stack
                ? permission.test(stack) : source.permissions().hasPermission(permission(level)));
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
