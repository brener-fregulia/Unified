package unified.qol.feature.chatheads;

import com.mojang.authlib.GameProfile;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * The settings comparison for Chat Heads (settings-ux-v1.md §8; FR1): two fixed chat lines from two players, plain and
 * with heads placed as the current "position" setting says, built by {@link ChatHeadComponents} like real messages.
 * The players are made-up offline profiles, so their heads use vanilla's default skins; no chat or server is read.
 */
public final class ChatHeadsComparison implements unified.qol.ui.FeatureComparisons.Comparison {
    private static final int LINE = 9;
    private static final int PAD = 2;
    private static final int BACKGROUND = 0x80000000;

    private record Sample(GameProfile sender, String text) {
    }

    private static final List<Sample> SAMPLES = List.of(new Sample(profile("Alex"), "Meet at the portal?"),
            new Sample(profile("Steve"), "On my way!"));

    public static void register() {
        unified.qol.ui.FeatureComparisons.register(ChatHeadsSettings.ID, new ChatHeadsComparison());
    }

    private ChatHeadsComparison() {
    }

    private static GameProfile profile(String name) {
        return new GameProfile(UUID.nameUUIDFromBytes(("OfflinePlayer:" + name).getBytes(StandardCharsets.UTF_8)),
                name);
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
        Component name = Component.literal(sample.sender().name());
        Component message = Component.translatable("chat.type.text", name, Component.literal(sample.text()));
        if (!qol) {
            return message;
        }
        String position = ChatHeadsFeature.position();
        return ChatHeadComponents.withHead(message, name, ChatHeadComponents.head(sample.sender()),
                position == null ? ChatHeadsSettings.BEFORE_NAME : position);
    }
}
