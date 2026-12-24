package unified.server.neoforge;

import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.server.permissions.Permission;
import net.neoforged.neoforge.server.permission.handler.NeoPermissionProviderCheck;

/** NeoForge 26.4.1 wraps any predicate for the command tree, so a permissions mod decides here too. */
final class EraCommandPermissions {
    private EraCommandPermissions() {
    }

    static Predicate<CommandSourceStack> of(Predicate<CommandSourceStack> permission, Permission level) {
        return new NeoPermissionProviderCheck<>(source -> source instanceof CommandSourceStack stack
                ? permission.test(stack) : source.permissions().hasPermission(level));
    }
}
