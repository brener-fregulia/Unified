package unified.server.common;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import unified.server.common.era.EraSaves;

/** A furnace's four counters in ticks, from its own save output. Read-only, server thread only. */
record FurnaceTimes(int fuelLeft, int fuelTotal, int cooked, int cookTotal) {
    static FurnaceTimes of(ServerLevel level, AbstractFurnaceBlockEntity furnace) {
        CompoundTag t = furnace.saveCustomOnly(level.registryAccess());
        return new FurnaceTimes(EraSaves.intOr(t, "lit_time_remaining", 0), EraSaves.intOr(t, "lit_total_time", 0),
                EraSaves.intOr(t, "cooking_time_spent", 0), EraSaves.intOr(t, "cooking_total_time", 0));
    }
}
