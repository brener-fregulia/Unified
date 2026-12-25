package net.fabricmc.fabric.api.command.v2;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.fabricmc.fabric.api.event.Event;

/** Facade for the shared server game tests. */
public interface CommandRegistrationCallback {
    Event<CommandRegistrationCallback> EVENT = new Event<>(listener ->
            net.minecraftforge.event.RegisterCommandsEvent.BUS.addListener(event -> listener.register(
                    event.getDispatcher(), event.getBuildContext(), event.getCommandSelection())));

    void register(CommandDispatcher<CommandSourceStack> dispatcher, CommandBuildContext context,
            Commands.CommandSelection environment);
}
