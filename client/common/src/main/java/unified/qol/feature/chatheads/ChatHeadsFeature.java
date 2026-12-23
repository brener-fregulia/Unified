package unified.qol.feature.chatheads;

import unified.qol.core.Feature;
import unified.qol.core.FeatureContext;
import unified.qol.core.FeatureDescriptor;
import java.util.Objects;

/**
 * Chat Heads (chat-heads-v1.md). The chat Mixins are always applied and the refresh hook is installed once, on the
 * first enable; both only act on the current {@link #position()}, so enabling and disabling is LIVE and cannot fail.
 */
public final class ChatHeadsFeature implements Feature {
    private static volatile FeatureContext messageContext;
    private static volatile FeatureContext suggestionContext;

    private final Runnable installHooks;
    private boolean hooksInstalled;

    public ChatHeadsFeature() {
        // Resolved only on the first enable, so loading the registry does not load chat classes.
        this(() -> ChatHeadsHooks.install());
    }

    ChatHeadsFeature(Runnable installHooks) {
        this.installHooks = Objects.requireNonNull(installHooks, "installHooks");
    }

    @Override
    public FeatureDescriptor descriptor() {
        return ChatHeadsSettings.DESCRIPTOR;
    }

    @Override
    public void enable(FeatureContext context) {
        Objects.requireNonNull(context, "context");

        // Both CH2 pins also inject into SuggestionsList. Keep this decision separate from messages.
        suggestionContext = context.overlaps(ChatHeadsSettings.CHAT_HEADS_MOD) ? null : context;
        if (context.overlaps(ChatHeadsSettings.CHAT_HEADS_MOD)) {
            messageContext = null;
            return;
        }
        if (!hooksInstalled) {
            installHooks.run();
            hooksInstalled = true;
        }
        messageContext = context;
    }

    @Override
    public void disable() {
        suggestionContext = null;
        messageContext = null;
    }

    public static boolean suggestionsEnabled() {
        FeatureContext context = suggestionContext;
        return context != null && context.settings().getBoolean(ChatHeadsSettings.SUGGESTIONS);
    }

    /** The current head position ({@code before_name} or {@code before_line}), or {@code null} while inactive or suppressed. */
    public static String position() {
        FeatureContext context = messageContext;
        return context == null ? null : context.settings().getEnum(ChatHeadsSettings.POSITION);
    }
}
