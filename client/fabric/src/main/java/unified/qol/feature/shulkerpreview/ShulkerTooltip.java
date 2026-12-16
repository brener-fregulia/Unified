package unified.qol.feature.shulkerpreview;

import unified.qol.core.SettingsSnapshot;
import unified.qol.feature.shulkerpreview.ShulkerPreviewSettings.Mode;
import java.util.Optional;
import unified.qol.core.item.ShulkerSelection;
import unified.qol.core.item.ContainerSearch;
import net.minecraft.client.Minecraft;
import net.minecraft.world.inventory.tooltip.TooltipComponent;
import net.minecraft.world.item.ItemStack;

/**
 * Tooltip data for a shulker box with known contents: the compact or the full preview (shulker-preview-v1.md §6).
 * {@code selected} is Shulker Access's quick-access selection (0–26, or -1): while one is set for the hovered box the
 * full grid shows it, so quick access and the preview are one tooltip (shulker-access-v1.md §10.2, Q-SA12).
 */
public record ShulkerTooltip(ShulkerSummary<ItemStack> summary, boolean full, int accent, boolean shiftHint,
        int selected, ContainerSearch.View search, ItemStack source) implements TooltipComponent {

    public ShulkerTooltip(ShulkerSummary<ItemStack> summary, boolean full, int accent, boolean shiftHint) {
        this(summary, full, accent, shiftHint, -1, null, null);
    }

    /** The preview mode for {@code stack} now, or {@link Mode#VANILLA} when nothing should change. */
    public static Mode mode(ItemStack stack) {
        SettingsSnapshot settings = ShulkerPreviewFeature.activeSettings();
        if (settings == null || ShulkerContents.summary(stack) == null) {
            return Mode.VANILLA;
        }
        if (ShulkerSelection.of(stack) >= 0) {
            return Mode.FULL; // quick access is selecting in this box: the grid shows where
        }
        return ShulkerPreviewSettings.mode(settings.getBoolean(ShulkerPreviewSettings.COMPACT_PREVIEW),
                settings.getBoolean(ShulkerPreviewSettings.FULL_PREVIEW_ON_SHIFT),
                Minecraft.getInstance().hasShiftDown());
    }

    /** Mixin SP-2: the preview image for a shulker box; any other stack keeps {@code vanilla}. */
    public static Optional<TooltipComponent> forStack(ItemStack stack, Optional<TooltipComponent> vanilla) {
        if (vanilla.isPresent()) {
            return vanilla;
        }
        Mode mode = mode(stack);
        if (mode == Mode.VANILLA) {
            int index = ShulkerSelection.of(stack);
            if (index >= 0) {
                var summary = ShulkerContents.summary(stack);
                if (summary != null && !summary.slots().get(index).empty()) {
                    return Optional.of(new ShulkerSelection.Indicator(stack, index, summary.slots().get(index).stack()));
                }
            }
            return vanilla;
        }
        SettingsSnapshot settings = ShulkerPreviewFeature.activeSettings();
        var search = ContainerSearch.of(stack);
        boolean hint = search == null && mode == Mode.COMPACT && settings != null
                && settings.getBoolean(ShulkerPreviewSettings.FULL_PREVIEW_ON_SHIFT);
        return Optional.of(new ShulkerTooltip(ShulkerContents.summary(stack), mode == Mode.FULL || search != null,
                ShulkerContents.accent(stack), hint, ShulkerSelection.of(stack), search, stack));
    }
}
