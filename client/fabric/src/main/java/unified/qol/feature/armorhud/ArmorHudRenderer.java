package unified.qol.feature.armorhud;

import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import unified.qol.core.SettingsSnapshot;
import unified.qol.core.item.ItemDurability;

/**
 * Draws Armor HUD next to the offhand slot (armor-hud-v1.md §3–§4, §10), right after vanilla drew the hotbar
 * ({@code HudArmorMixin}), so it follows vanilla's rules for when the hotbar exists: not with F1 (hidden HUD), not in
 * spectator mode. Uses the real equipped stacks and vanilla item drawing (model, glint, durability bar), and the
 * hotbar sprite behind the slots only when slot backgrounds are on; nothing of vanilla's is moved or redrawn.
 */
public final class ArmorHudRenderer {
    private static final Identifier HOTBAR = Identifier.withDefaultNamespace("hud/hotbar");
    private static final int HOTBAR_WIDTH = 182;
    private static final List<EquipmentSlot> ORDER = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST,
            EquipmentSlot.LEGS, EquipmentSlot.FEET);
    static final int NUMBER = 0xFFFFFFFF;

    private static long drawn;
    private static String lastNumbers = "";
    private static ArmorHudLayout.Origin lastOrigin;
    private static ArmorHudLayout.Style lastStyle;
    private static volatile ArmorHudLayout.Style lastPreviewStyle;

    private ArmorHudRenderer() {
    }

    /** Mixin entry point: {@code player} is the hotbar's (camera) player. */
    public static void render(GuiGraphicsExtractor g, Player player) {
        SettingsSnapshot settings = ArmorHudFeature.activeSettings();
        if (settings == null || player == null) {
            return;
        }
        ItemStack[] stacks = new ItemStack[ArmorHudLayout.SLOTS];
        boolean any = false;
        for (int i = 0; i < ArmorHudLayout.SLOTS; i++) {
            stacks[i] = player.getItemBySlot(ORDER.get(i));
            any |= !stacks[i].isEmpty();
        }
        if (!any) {
            return; // nothing worn: no empty strip
        }
        boolean offhandOnLeft = player.getMainArm().getOpposite() == HumanoidArm.LEFT;
        ArmorHudLayout.Style style = style(settings);
        ArmorHudLayout.Origin origin = ArmorHudLayout.place(g.guiWidth(), g.guiHeight(), offhandOnLeft, style);
        if (origin == null) {
            return;
        }
        draw(g, Minecraft.getInstance().font, player, stacks, origin, style);
        lastOrigin = origin;
        lastStyle = style;
        drawn++;
    }

    /** The drawing style the settings ask for (FR1.1). */
    static ArmorHudLayout.Style style(SettingsSnapshot settings) {
        String scale = settings.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_SCALE);
        return new ArmorHudLayout.Style(settings.getBoolean(ArmorHudSettings.SHOW_SLOT_BACKGROUNDS),
                settings.getBoolean(ArmorHudSettings.SHOW_NUMERIC_DURABILITY),
                ArmorHudSettings.POSITION_BELOW.equals(settings.getEnum(ArmorHudSettings.NUMERIC_DURABILITY_POSITION)),
                Integer.parseInt(scale) / 100f);
    }

    /** Draws the strip at {@code origin}; also used by the settings comparison (with no player). */
    static void draw(GuiGraphicsExtractor g, Font font, Player player, ItemStack[] stacks,
            ArmorHudLayout.Origin origin, ArmorHudLayout.Style style) {
        int x = origin.x();
        int y = origin.y();
        if (style.backgrounds()) {
            // The hotbar's own sprite: its left border and four slots, then its right border.
            g.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, HOTBAR_WIDTH, ArmorHudLayout.HEIGHT, 0, 0, x, y,
                    ArmorHudLayout.WIDTH - 1, ArmorHudLayout.HEIGHT);
            g.blitSprite(RenderPipelines.GUI_TEXTURED, HOTBAR, HOTBAR_WIDTH, ArmorHudLayout.HEIGHT, HOTBAR_WIDTH - 1,
                    0, x + ArmorHudLayout.WIDTH - 1, y, 1, ArmorHudLayout.HEIGHT);
        }
        StringBuilder numbersShown = new StringBuilder();
        for (int i = 0; i < ArmorHudLayout.SLOTS; i++) {
            ItemStack stack = stacks[i];
            if (stack == null || stack.isEmpty()) {
                numbersShown.append(i == 0 ? "" : ",").append('-');
                continue;
            }
            int ix = origin.itemX(i);
            int iy = origin.itemY();
            if (player != null) {
                g.item(player, stack, ix, iy, i + 100);
            } else {
                g.item(stack, ix, iy);
            }
            g.itemDecorations(font, stack, ix, iy);
            String number = "";
            if (style.numbers() && ItemDurability.applies(stack)) {
                number = Integer.toString(ItemDurability.remaining(stack));
                drawNumber(g, font, number, ix + 8, origin, style);
            }
            numbersShown.append(i == 0 ? "" : ",").append(number.isEmpty() ? "_" : number);
        }
        if (player != null) {
            lastNumbers = numbersShown.toString();
        } else {
            lastPreviewStyle = style;
        }
    }

    /**
     * Centered on the slot, above or below the drawn box (the strip, or the icons without backgrounds): never over the
     * icon or the durability bar.
     */
    private static void drawNumber(GuiGraphicsExtractor g, Font font, String number, int centerX,
            ArmorHudLayout.Origin origin, ArmorHudLayout.Style style) {
        int width = font.width(number) - 1;
        float scale = ArmorHudLayout.numberScale(width, style.scale());
        g.pose().pushMatrix();
        g.pose().translate(centerX - width * scale / 2f, ArmorHudLayout.numberTop(origin, style, scale));
        g.pose().scale(scale, scale);
        g.text(font, number, 0, 0, NUMBER, true);
        g.pose().popMatrix();
    }

    /** Where the last strip was drawn in game, or null; for development game tests. */
    public static ArmorHudLayout.Origin lastOrigin() {
        return lastOrigin;
    }

    /** The style of the last strip drawn in game, or null; for development game tests. */
    public static ArmorHudLayout.Style lastStyle() {
        return lastStyle;
    }

    /** The style the settings comparison last drew with, or null; for development game tests. */
    public static ArmorHudLayout.Style lastPreviewStyle() {
        return lastPreviewStyle;
    }

    /** Strips drawn so far; for development game tests. */
    public static long drawn() {
        return drawn;
    }

    /**
     * The numbers of the last strip drawn in game, slot by slot: the remaining durability, {@code _} for an item without
     * a number, {@code -} for an empty slot (development game tests).
     */
    public static String lastNumbers() {
        return lastNumbers;
    }
}
