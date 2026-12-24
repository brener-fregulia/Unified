package net.fabricmc.fabric.api.event.player;

import net.fabricmc.fabric.api.event.Event;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;

/** Facade; the scenarios only observe (they always answer PASS). */
public interface UseEntityCallback {
    Event<UseEntityCallback> EVENT = Event.of(listener -> PlayerInteractEvent.EntityInteractSpecific.BUS.addListener(
            (PlayerInteractEvent.EntityInteractSpecific event) -> {
                listener.interact(event.getEntity(), event.getLevel(), event.getHand(), event.getTarget(), null);
            }));

    InteractionResult interact(Player player, Level level, InteractionHand hand, Entity entity, EntityHitResult hit);
}
