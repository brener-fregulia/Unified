package net.fabricmc.fabric.api.command.v2;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/** Facade for the shared server game tests. */
public interface CommandRegistrationCallback {
    Registration EVENT = listener -> NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent event) -> listener.register(
            event.getDispatcher(), event.getBuildContext(), event.getCommandSelection()));

    void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context,
            Commands.CommandSelection environment);

    interface Registration {
        void register(CommandRegistrationCallback listener);
    }
}
