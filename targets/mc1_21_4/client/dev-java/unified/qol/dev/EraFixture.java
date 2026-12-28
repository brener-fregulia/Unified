package unified.qol.dev;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.ItemStack;

/** Fixtures of the scenarios whose Minecraft form differs between releases (1.21.4). */
final class EraFixture {
    static final Holder<MobEffect> SPEED = MobEffects.MOVEMENT_SPEED;
    static final Holder<MobEffect> SLOWNESS = MobEffects.MOVEMENT_SLOWDOWN;
    static final Holder<MobEffect> HASTE = MobEffects.DIG_SPEED;
    static final Holder<MobEffect> MINING_FATIGUE = MobEffects.DIG_SLOWDOWN;
    static final Holder<MobEffect> STRENGTH = MobEffects.DAMAGE_BOOST;

    private EraFixture() {
    }

    static int slot(Inventory inventory) {
        return inventory.selected;
    }

    static ItemStack held(Inventory inventory) {
        return inventory.getSelected();
    }

    /** Null: nobody. */
    static void owner(TamableAnimal animal, UUID owner) {
        animal.setOwnerUUID(owner);
    }

    static void disown(AbstractHorse horse) {
        horse.setOwnerUUID(null);
    }

    static void saveOwner(CompoundTag tag, UUID owner) {
        tag.putUUID("Owner", owner);
    }

    static void screenshot(RenderTarget target, Consumer<NativeImage> then) {
        then.accept(Screenshot.takeScreenshot(target));
    }

    /** A quick move of slot 0 as a packet of its own. */
    static ServerboundContainerClickPacket quickMove(AbstractContainerMenu menu) {
        return new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), (short) 0, (byte) 0,
                ClickType.QUICK_MOVE, ItemStack.EMPTY, Int2ObjectMaps.emptyMap());
    }
}
