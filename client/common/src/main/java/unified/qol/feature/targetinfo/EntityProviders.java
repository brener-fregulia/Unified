package unified.qol.feature.targetinfo;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Llama;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerDataHolder;
import net.minecraft.world.entity.npc.villager.VillagerProfession;

/**
 * The entity rows of Target Info (TP4, target-info-v1.md §24). Reads only what every vanilla client already has:
 * synced entity data ({@code VillagerData}, llama strength, the converting flag, the baby flag) and synced attributes
 * (armor, toughness, movement speed, jump strength, gravity). Nothing is queried, created or written; an attribute the
 * entity does not have gives no row.
 */
final class EntityProviders {
    private EntityProviders() {
    }

    static List<DetailLine> lines(LivingEntity entity) {
        List<DetailLine> lines = new ArrayList<>();
        if (entity instanceof VillagerDataHolder holder) {
            VillagerData data = holder.getVillagerData();
            Holder<VillagerProfession> profession = data.profession();
            boolean trades = !profession.is(VillagerProfession.NONE) && !profession.is(VillagerProfession.NITWIT);
            // Vanilla names the "none" profession "Villager"; Unified says it has no profession instead.
            Object name = profession.is(VillagerProfession.NONE)
                    ? Component.translatable(TargetInfoTexts.PROFESSION_NONE) : profession.value().name();
            lines.addAll(EntityInfo.villager(name, trades, data.level(),
                    Component.translatable("merchant.level." + data.level())));
        }
        if (entity instanceof ZombieVillager zombie) {
            lines.addAll(EntityInfo.converting(zombie.isConverting()));
        }
        if (entity instanceof Llama llama) {
            // Llamas cannot be steered, so speed and jump would describe nothing a player can use.
            lines.addAll(EntityInfo.llama(llama.getStrength()));
        } else if (entity instanceof AbstractHorse horse && !(entity instanceof Camel)) {
            // Camels dash instead of a charged jump and use their own ridden speed; no formula is claimed for them.
            if (has(horse, Attributes.MOVEMENT_SPEED) && has(horse, Attributes.JUMP_STRENGTH)
                    && has(horse, Attributes.GRAVITY)) {
                lines.addAll(EntityInfo.horse(horse.getAttributeValue(Attributes.MOVEMENT_SPEED),
                        horse.getAttributeValue(Attributes.JUMP_STRENGTH),
                        horse.getAttributeValue(Attributes.GRAVITY)));
            }
        }
        if (has(entity, Attributes.ARMOR) && has(entity, Attributes.ARMOR_TOUGHNESS)) {
            lines.addAll(EntityInfo.armor(entity.getAttributeValue(Attributes.ARMOR),
                    Component.translatable(Attributes.ARMOR.value().getDescriptionId()),
                    entity.getAttributeValue(Attributes.ARMOR_TOUGHNESS),
                    Component.translatable(Attributes.ARMOR_TOUGHNESS.value().getDescriptionId())));
        }
        lines.addAll(EntityInfo.baby(entity.isBaby()));
        return lines;
    }

    private static boolean has(LivingEntity entity, Holder<Attribute> attribute) {
        return entity.getAttributes().hasAttribute(attribute);
    }
}
