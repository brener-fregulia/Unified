package unified.server;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionLevel;
import unified.server.common.OperatorLevel;

/** 26.1 and 26.1.1: their Fabric API has no permission module, so only the operator level counts and named permissions
 * of a permissions mod are not read (MV2.3 adapter). */
final class EraPermissions {
    /** The Fabric API modules this class needs. */
    static final List<String> MODULES = List.of();

    private EraPermissions() {}

    static Predicate<CommandSourceStack> require(Identifier permission, OperatorLevel fallback) {
        Permission level = new Permission.HasCommandLevel(PermissionLevel.byId(fallback.id()));
        return source -> source.permissions().hasPermission(level);
    }
}
