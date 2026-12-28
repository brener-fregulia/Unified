package unified.server;

import java.util.List;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.permissions.PermissionLevel;
import unified.server.common.OperatorLevel;

/** Permission checks through Fabric API: a named permission, or an operator level without a permissions mod (MV2.3). */
final class EraPermissions {
    /** The Fabric API modules this class needs. */
    static final List<String> MODULES = List.of("fabric-permission-api-v1");

    private EraPermissions() {}

    static Predicate<CommandSourceStack> require(Identifier permission, OperatorLevel fallback) {
        return PermissionPredicates.require(permission, PermissionLevel.byId(fallback.id()));
    }
}
