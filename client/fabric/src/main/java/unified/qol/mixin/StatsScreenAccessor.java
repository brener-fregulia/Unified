package unified.qol.mixin;

import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.achievement.StatsScreen;
import net.minecraft.stats.StatsCounter;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Enhanced Statistics: the screen to return to and the counter of a vanilla Statistics screen being replaced. */
@Mixin(StatsScreen.class)
public interface StatsScreenAccessor {
    @Accessor("lastScreen")
    Screen qolUnified$lastScreen();

    @Accessor("stats")
    StatsCounter qolUnified$stats();
}
