package unified.qol.dev;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.Int2ObjectMaps;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.client.Screenshot;
import net.minecraft.core.Holder;
import net.minecraft.core.UUIDUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.HashedStack;
import net.minecraft.network.protocol.game.ServerboundContainerClickPacket;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/** Fixtures of the scenarios whose Minecraft form differs between releases. */
final class EraFixture {
    static final Holder<MobEffect> SPEED = MobEffects.SPEED;
    static final Holder<MobEffect> SLOWNESS = MobEffects.SLOWNESS;
    static final Holder<MobEffect> HASTE = MobEffects.HASTE;
    static final Holder<MobEffect> MINING_FATIGUE = MobEffects.MINING_FATIGUE;
    static final Holder<MobEffect> STRENGTH = MobEffects.STRENGTH;

    private EraFixture() {
    }

    static int slot(Inventory inventory) {
        return inventory.getSelectedSlot();
    }

    static ItemStack held(Inventory inventory) {
        return inventory.getSelectedItem();
    }

    /** Null: nobody. */
    static void owner(TamableAnimal animal, UUID owner) {
        animal.setOwnerReference(owner == null ? null : EraTest.owner(owner));
    }

    static void disown(AbstractHorse horse) {
        horse.setOwner(null);
    }

    static void saveOwner(CompoundTag tag, UUID owner) {
        tag.store("Owner", UUIDUtil.CODEC, owner);
    }

    static void screenshot(RenderTarget target, Consumer<NativeImage> then) {
        Screenshot.takeScreenshot(target, then);
    }

    /** A quick move of slot 0 as a packet of its own. */
    static ServerboundContainerClickPacket quickMove(AbstractContainerMenu menu) {
        return new ServerboundContainerClickPacket(menu.containerId, menu.getStateId(), (short) 0, (byte) 0,
                ContainerInput.QUICK_MOVE, Int2ObjectMaps.emptyMap(), HashedStack.EMPTY);
    }
}
