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
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.item.ItemDurability;
import unified.qol.ui.FeatureComparisons;

/**
 * The settings comparison for Enhanced Item Tooltip (settings-ux-v1.md §8; FR1): a worn diamond pickaxe with
 * Efficiency IV, Unbreaking III and Mending, its name and enchantment lines as vanilla shows them and as the feature
 * does, following the current settings. Enchantments come from the loaded world's registry, so the sample exists only
 * in a world; lines are built by the same code as real tooltips.
 */
public final class EnhancedItemTooltipComparison implements FeatureComparisons.Comparison {
    private static final int INSET = 4;
    private static final int LINE = 10;
    private static final int TITLE_GAP = 2;

    private record Sample(ResourceKey<Enchantment> key, int level) {
    }

    private static final List<Sample> SAMPLES = List.of(new Sample(Enchantments.EFFICIENCY, 4),
            new Sample(Enchantments.UNBREAKING, 3), new Sample(Enchantments.MENDING, 1));

    private ItemStack pickaxe;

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
        if (pickaxe == null) {
            pickaxe = new ItemStack(Items.DIAMOND_PICKAXE);
            pickaxe.set(DataComponents.DAMAGE, 361);
        }
        HolderLookup.RegistryLookup<Enchantment> registry = Minecraft.getInstance().level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT);
        List<Component> lines = new ArrayList<>();
        lines.add(pickaxe.getStyledHoverName());
        for (Sample sample : SAMPLES) {
            Holder<Enchantment> holder = registry.getOrThrow(sample.key());
            Component vanilla = Enchantment.getFullname(holder, sample.level());
            lines.add(settings == null ? vanilla : ItemTooltipLines.enchantment(holder, sample.level(), vanilla,
                    settings));
        }
        if (settings != null && settings.getBoolean(EnhancedItemTooltipSettings.SHOW_DURABILITY)) {
            lines.add(Component.translatable(ItemTooltipLines.DURABILITY_KEY, ItemDurability.remaining(pickaxe),
                    ItemDurability.max(pickaxe)));
        }
        return lines;
    }
}
