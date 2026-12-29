package unified.server.common;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;

/**
 * A furnace's four counters in ticks (1.21.3 and earlier, which do not save the fuel's total): from the numbers the
 * furnace gives its own screen. Read-only, server thread only.
 */
record FurnaceTimes(int fuelLeft, int fuelTotal, int cooked, int cookTotal) {
    /** The furnace's only field of this type, found by type because its name differs between loaders. */
    private static final Field DATA = Arrays.stream(AbstractFurnaceBlockEntity.class.getDeclaredFields())
            .filter(f -> f.getType() == ContainerData.class && !Modifier.isStatic(f.getModifiers()))
            .reduce((a, b) -> {
                throw new IllegalStateException("two furnace counters: " + a + ", " + b);
            }).orElseThrow();

    static {
        DATA.setAccessible(true);
    }

    static FurnaceTimes of(ServerLevel level, AbstractFurnaceBlockEntity furnace) {
        try {
            ContainerData data = (ContainerData) DATA.get(furnace);
            return new FurnaceTimes(data.get(AbstractFurnaceBlockEntity.DATA_LIT_TIME),
                    data.get(AbstractFurnaceBlockEntity.DATA_LIT_DURATION),
                    data.get(AbstractFurnaceBlockEntity.DATA_COOKING_PROGRESS),
                    data.get(AbstractFurnaceBlockEntity.DATA_COOKING_TOTAL_TIME));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
