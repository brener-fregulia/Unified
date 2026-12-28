package unified.server.neoforge;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.level.ServerPlayer;
import unified.server.common.OperatorLevel;

/** 1.21.10: operator levels are plain numbers. */
final class EraCommandPermissions {
    private EraCommandPermissions() {
    }

    static Predicate<CommandSourceStack> of(Predicate<CommandSourceStack> permission, OperatorLevel level) {
        return permission;
    }

    static boolean has(CommandSourceStack source, OperatorLevel level) {
        return source.hasPermission(level.id());
    }

    static boolean has(ServerPlayer player, OperatorLevel level) {
        return player.hasPermissions(level.id());
    }
}
