package unified.qol.feature.chatheads;

import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The settings comparison for Chat Heads (settings-ux-v1.md §8; FR1): two fixed chat lines from two players, plain and
 * with heads placed as the current "position" setting says, built by {@link ChatHeadComponents} like real messages.
 * The players are made-up offline profiles. Vanilla picks an offline player's default skin from a hash of the UUID
 * across all eighteen default skins, so a name-derived UUID gave "Alex" and "Steve" other players' faces; each sample
 * now names its own vanilla default skin explicitly ({@code entity/player/slim/alex}, {@code entity/player/wide/steve},
 * the game's own textures, the same profile fields a {@code player_head} accepts). No chat, server or network is read.
 */
public final class ChatHeadsComparison implements unified.qol.ui.FeatureComparisons.Comparison {
    private static final int LINE = 9;
    private static final int PAD = 2;
    private static final int BACKGROUND = 0x80000000;

    private record Sample(String name, Component head, String text) {
    }

    /** The vanilla default skin of each sample (texture path under {@code textures/}, model). */
    public static final String ALEX_SKIN = "entity/player/slim/alex";
    public static final String STEVE_SKIN = "entity/player/wide/steve";

    private static final List<Sample> SAMPLES = List.of(
            new Sample("Alex", ChatHeadComponents.sample("Alex", ALEX_SKIN, "slim"), "Meet at the portal?"),
            new Sample("Steve", ChatHeadComponents.sample("Steve", STEVE_SKIN, "wide"), "On my way!"));

    public static void register() {
        unified.qol.ui.FeatureComparisons.register(ChatHeadsSettings.ID, new ChatHeadsComparison());
    }

    private ChatHeadsComparison() {
    }

    /** The heads shown, for the regression test. */
    public static List<Component> headsForDevelopment() {
        return SAMPLES.stream().map(Sample::head).toList();
    }

    @Override
    public int width() {
        Font font = net.minecraft.client.Minecraft.getInstance().font;
        int widest = 0;
        for (Sample sample : SAMPLES) {
            widest = Math.max(widest, font.width(line(sample, true)));
        }
        return widest + 2 * PAD;
    }

    @Override
    public int height() {
        return SAMPLES.size() * LINE + 2 * PAD;
    }

    @Override
    public void draw(GuiGraphicsExtractor g, Font font, int x, int y, boolean qol) {
        g.fill(x, y, x + width(), y + height(), BACKGROUND);
        int ly = y + PAD;
        for (Sample sample : SAMPLES) {
            g.text(font, line(sample, qol), x + PAD, ly, 0xFFFFFFFF, true);
            ly += LINE;
        }
    }

    private static Component line(Sample sample, boolean qol) {
        Component name = Component.literal(sample.name());
        Component message = Component.translatable("chat.type.text", name, Component.literal(sample.text()));
        if (!qol) {
            return message;
        }
        String position = ChatHeadsFeature.position();
        return ChatHeadComponents.withHead(message, name, sample.head(),
                position == null ? ChatHeadsSettings.BEFORE_NAME : position);
    }
}
