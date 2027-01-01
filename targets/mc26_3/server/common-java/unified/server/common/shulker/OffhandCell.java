package unified.server.common.shulker;

import java.lang.invoke.VarHandle;
import java.util.EnumMap;
import net.minecraft.world.entity.EntityEquipment;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.PlayerEquipment;
import net.minecraft.world.item.ItemStack;

/**
 * SA3.5: where a player's offhand is stored: in {@code Inventory.equipment}'s {@code EntityEquipment.items}, a private
 * {@code EnumMap}, supported only on the exact vanilla classes with the exact JDK map. The map starts empty, so an
 * absent entry is an empty offhand (vanilla reads it with {@code getOrDefault}). A player's equipment is vanilla's
 * {@code PlayerEquipment}, which redirects only {@code MAINHAND} and leaves {@code OFFHAND} to
 * {@code EntityEquipment.set}, itself exactly {@code items.put(slot, stack)} (26.3 and 26.4 bytecode).
 */
final class OffhandCell {
    private static final VarHandle EQUIPMENT = VanillaStorage.field(Inventory.class, "equipment", "field_56552",
            EntityEquipment.class);
    private static final VarHandle ITEMS = VanillaStorage.field(EntityEquipment.class, "items", "field_55944",
            EnumMap.class);

    private final EnumMap<EquipmentSlot, ItemStack> items;

    private OffhandCell(EnumMap<EquipmentSlot, ItemStack> items) {
        this.items = items;
    }

    static boolean available() {
        return EQUIPMENT != null && ITEMS != null;
    }

    /** The player's offhand, or null when it is not stored in exactly the known way. */
    @SuppressWarnings("unchecked")
    static OffhandCell of(Inventory owner) {
        if (!available()) return null;
        Object holder = EQUIPMENT.get(owner);
        if (holder == null || holder.getClass() != PlayerEquipment.class) return null;
        Object map = ITEMS.get(holder);
        return map == null || map.getClass() != EnumMap.class ? null
                : new OffhandCell((EnumMap<EquipmentSlot, ItemStack>) map);
    }

    /** The stored stack; null when there is no entry. */
    ItemStack get() {
        return items.get(EquipmentSlot.OFFHAND);
    }

    /** An entry without a stack, which vanilla never makes. */
    boolean holdsNull() {
        return items.containsKey(EquipmentSlot.OFFHAND) && get() == null;
    }

    /** The map's put, or its remove when an entry that was absent is restored: no callbacks either way. */
    void set(ItemStack stack) {
        if (stack == null) {
            items.remove(EquipmentSlot.OFFHAND);
        } else {
            items.put(EquipmentSlot.OFFHAND, stack);
        }
    }

    boolean same(OffhandCell other) {
        return other != null && items == other.items;
    }
}
