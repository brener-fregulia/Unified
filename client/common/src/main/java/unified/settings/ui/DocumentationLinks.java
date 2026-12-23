package unified.settings.ui;

import java.net.URI;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Official website routes for the in-game documentation links (RM2, release plan §10; route contract in
 * {@code website/README.md}). Built only on an explicit player action; nothing here touches the network.
 */
public final class DocumentationLinks {
    /** Production origin and base; every route is relative to it and ends in a slash. */
    public static final String BASE = "https://brener-fregulia.github.io/Unified/";

    /**
     * Feature identifiers that have a page on the website ({@code website/src/features.ts}); a feature outside this
     * set gets no documentation button. A unit test keeps the two lists equal.
     */
    public static final Set<String> DOCUMENTED_FEATURES = Set.of(
            "target_info", "food_hud", "chat_heads", "keyboard_map", "sound_control", "shulker_preview", "zoom",
            "mouse_tweaks", "container_access", "shulker_access", "inventory_tabs", "inventory_search", "enhanced_statistics",
            "enhanced_debug", "light_overlay", "effect_hud", "armor_hud", "enhanced_item_tooltip", "unified_search", "fast_ip_ping", "fast_quit");

    private DocumentationLinks() {
    }

    /** The website locale for a Minecraft language code: {@code pt_br} is {@code pt-BR}, anything else English. */
    public static String locale(String minecraftLanguage) {
        return "pt_br".equals(minecraftLanguage == null ? "" : minecraftLanguage.toLowerCase(Locale.ROOT))
                ? "pt-BR" : "en-US";
    }

    /** {@code {base}{locale}/features/{feature_id}/}, or empty when the website has no page for the feature. */
    public static Optional<URI> feature(String featureId, String minecraftLanguage) {
        if (featureId == null || !DOCUMENTED_FEATURES.contains(featureId)) {
            return Optional.empty();
        }
        return Optional.of(URI.create(BASE + locale(minecraftLanguage) + "/features/" + featureId + "/"));
    }

    /** {@code {base}{locale}/changelog/}. */
    public static URI changelog(String minecraftLanguage) {
        return URI.create(BASE + locale(minecraftLanguage) + "/changelog/");
    }
}
