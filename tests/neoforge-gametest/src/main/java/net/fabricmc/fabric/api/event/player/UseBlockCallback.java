package net.fabricmc.fabric.api.event.player;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Facade; the scenarios only observe (they always answer PASS). */
public interface UseBlockCallback {
    Event<UseBlockCallback> EVENT = Event.of(listener -> NeoForge.EVENT_BUS.addListener(
            (PlayerInteractEvent.RightClickBlock event) -> listener.interact(event.getEntity(), event.getLevel(),
                    event.getHand(), event.getHitVec())));

    InteractionResult interact(Player player, Level level, InteractionHand hand, BlockHitResult hit);
}
