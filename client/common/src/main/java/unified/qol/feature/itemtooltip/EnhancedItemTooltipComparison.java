package unified.qol.feature.itemtooltip;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.TooltipRenderUtil;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.item.ItemDurability;
import unified.qol.ui.FeatureComparisons;

/**
 * The settings comparison for Enhanced Item Tooltip (settings-ux-v1.md §8; FR1, FR1.1): a worn netherite sword with
 * Sharpness IV, Unbreaking III and Mending, its name, enchantment, main-hand attribute and durability lines as vanilla
 * shows them and as the feature does, following the current settings. Enchantments come from the loaded world's
 * registry, so the sample exists only in a world; lines are built by the same code as real tooltips.
 */
public final class EnhancedItemTooltipComparison implements FeatureComparisons.Comparison {
    private static final int INSET = 4;
    private static final int LINE = 10;
    private static final int TITLE_GAP = 2;

    private record Sample(ResourceKey<Enchantment> key, int level) {
    }

    private static final List<Sample> SAMPLES = List.of(new Sample(Enchantments.SHARPNESS, 4),
            new Sample(Enchantments.UNBREAKING, 3), new Sample(Enchantments.MENDING, 1));

    private ItemStack sword;

    public static void register() {
        FeatureComparisons.register(EnhancedItemTooltipSettings.ID, new EnhancedItemTooltipComparison());
    }

    private EnhancedItemTooltipComparison() {
    }

    @Override
    public boolean available() {
        return FeatureComparisons.itemsAvailable() && Minecraft.getInstance().level != null;
    }

    @Override
    public int width() {
        if (!available()) {
            return 0;
        }
        Font font = Minecraft.getInstance().font;
        int widest = 0;
        for (Component line : lines(false)) {
            widest = Math.max(widest, font.width(line));
        }
        for (Component line : lines(true)) {
            widest = Math.max(widest, font.width(line));
        }
        return widest + 2 * INSET;
    }

    @Override
    public int height() {
        // Both sides share the taller one's height, so the samples line up.
        return available() ? INSET * 2 + Math.max(lines(false).size(), lines(true).size()) * LINE + TITLE_GAP - 2 : 0;
    }

    @Override
    public void draw(GuiGraphicsExtractor g, Font font, int x, int y, boolean qol) {
        List<Component> lines = lines(qol);
        int contentWidth = 0;
        for (Component line : lines) {
            contentWidth = Math.max(contentWidth, font.width(line));
        }
        int contentHeight = lines.size() * LINE + TITLE_GAP - 2;
        TooltipRenderUtil.extractTooltipBackground(g, x + INSET, y + INSET, contentWidth, contentHeight, null);
        int ly = y + INSET;
        for (int i = 0; i < lines.size(); i++) {
            g.text(font, lines.get(i), x + INSET, ly, 0xFFFFFFFF, true);
            ly += LINE + (i == 0 ? TITLE_GAP : 0);
        }
    }

    private List<Component> lines(boolean qol) {
        SettingsSnapshot active = EnhancedItemTooltipFeature.activeSettings();
        SettingsSnapshot settings = !qol ? null
                : active != null ? active : SettingsSnapshot.defaults(EnhancedItemTooltipSettings.DESCRIPTOR);
        HolderLookup.RegistryLookup<Enchantment> registry = Minecraft.getInstance().level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT);
        if (sword == null) {
            // Built once, in memory, from the world's own definitions; never given to the player.
            sword = new ItemStack(Items.NETHERITE_SWORD);
            sword.set(DataComponents.DAMAGE, 361);
            for (Sample sample : SAMPLES) {
                sword.enchant(registry.getOrThrow(sample.key()), sample.level());
            }
        }
        List<Component> lines = new ArrayList<>();
        lines.add(sword.getStyledHoverName());
        for (Sample sample : SAMPLES) {
            Holder<Enchantment> holder = registry.getOrThrow(sample.key());
            Component vanilla = Enchantment.getFullname(holder, sample.level());
            lines.add(settings == null ? vanilla : ItemTooltipLines.enchantment(holder, sample.level(), vanilla,
                    settings));
        }
        // The main-hand block exactly as ItemStack.addAttributeTooltips builds it, through the same display choice.
        lines.add(CommonComponents.EMPTY);
        lines.add(Component.translatable("item.modifiers." + EquipmentSlotGroup.MAINHAND.getSerializedName())
                .withStyle(ChatFormatting.GRAY));
        var player = Minecraft.getInstance().player;
        sword.forEachModifier(EquipmentSlotGroup.MAINHAND, (attribute, modifier, display) ->
                ItemTooltipLines.attributeDisplay(sword, player, attribute, modifier, display, settings)
                        .apply(lines::add, player, attribute, modifier));
        if (settings != null && settings.getBoolean(EnhancedItemTooltipSettings.SHOW_DURABILITY)) {
            lines.add(Component.translatable(ItemTooltipLines.DURABILITY_KEY, ItemDurability.remaining(sword),
                    ItemDurability.max(sword)));
        }
        return lines;
    }
}
