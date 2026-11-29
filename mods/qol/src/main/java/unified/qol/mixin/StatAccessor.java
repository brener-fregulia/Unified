package unified.qol.mixin;

import net.minecraft.stats.Stat;
import net.minecraft.stats.StatFormatter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Enhanced Statistics: a statistic's formatter tells its unit (time, distance, damage, count, other). */
@Mixin(Stat.class)
public interface StatAccessor {
    @Accessor("formatter")
    StatFormatter qolUnified$formatter();
}
