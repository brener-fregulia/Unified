package unified.server.gametest;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.tree.RootCommandNode;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandSourceStack;

/**
 * The command tree the server registered, captured from Fabric's registration callback (MV2.2): 26.4 no longer exposes
 * the dispatcher on {@code Commands}, and the callback works the same on every version. Development only.
 */
public final class CommandTree implements ModInitializer {
    private static volatile CommandDispatcher<CommandSourceStack> dispatcher;

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((registered, context, environment) -> dispatcher = registered);
        EraTests.register();
    }

    static RootCommandNode<CommandSourceStack> root() {
        return dispatcher.getRoot();
    }
}
