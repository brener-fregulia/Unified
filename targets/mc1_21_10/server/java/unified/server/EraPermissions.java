package unified.server;

import java.util.List;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.ResourceLocation;
import unified.server.common.OperatorLevel;

/** 1.21.10: Fabric API has no permission module and operator levels are plain numbers; named permissions of a
 * permissions mod are not read. */
final class EraPermissions {
    /** The Fabric API modules this class needs. */
    static final List<String> MODULES = List.of();

    private EraPermissions() {}

    static Predicate<CommandSourceStack> require(ResourceLocation permission, OperatorLevel fallback) {
        return source -> source.hasPermission(fallback.id());
    }
}
