package unified.client;

import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.release.Channel;
import unified.release.Product;
import unified.settings.SettingsSystem;
import unified.settings.config.WorkspacePreferences;
import unified.update.UpdateChecker;

/**
 * The client's opt-in update check (UPD2): one {@link UpdateChecker} and the player's two preferences for it. While
 * automatic checks are off (the default) nothing is created at startup; the settings screen creates the checker when
 * it opens, which reads the stored result and never uses the network. Nothing a multiplayer server sends gets here.
 */
public final class ClientUpdates {
    private static final Logger LOGGER = LoggerFactory.getLogger(ClientBootstrap.MOD_ID);

    private static @Nullable Supplier<UpdateChecker> factory;
    private static @Nullable UpdateChecker checker;
    private static Installed installed = new Installed("unknown", "unknown");

    /** The installed client and the running Minecraft release, for display. */
    public record Installed(String version, String minecraft) {
    }

    private ClientUpdates() {
    }

    /** Called once by the bootstrap; starts the automatic check only when the player has turned it on. */
    static synchronized void start(ClientPlatform platform) {
        installed = new Installed(platform.clientVersion(), platform.minecraftVersion());
        install(() -> UpdateChecker.create(Product.CLIENT, platform.releasePlatform(), platform.clientVersion(),
                platform.minecraftVersion(), 0, 0, SettingsSystem.configDir().resolve("unified_settings")
                        .resolve("updates"), LOGGER::debug));
        if (WorkspacePreferences.shared().isUpdateChecks()) {
            checker().checkIfDue(channel());
        }
    }

    /** Replaces the checker; the bootstrap's, or a controlled one in development game tests. */
    public static synchronized void install(Supplier<UpdateChecker> newFactory) {
        stop();
        factory = newFactory;
    }

    static synchronized void stop() {
        if (checker != null) {
            checker.close();
            checker = null;
        }
    }

    public static synchronized UpdateChecker checker() {
        UpdateChecker current = checker;
        if (current == null) {
            if (factory == null) {
                throw new IllegalStateException("Unified Client is not started");
            }
            current = factory.get();
            checker = current;
            current.load(channel(current));
        }
        return current;
    }

    public static synchronized Installed installed() {
        return installed;
    }

    /** The channel the player chose, or the one the installed version belongs to. */
    public static Channel channel() {
        return channel(checker());
    }

    private static Channel channel(UpdateChecker current) {
        String chosen = WorkspacePreferences.shared().getUpdateChannel();
        for (Channel channel : Channel.values()) {
            if (channel.id().equals(chosen)) {
                return channel;
            }
        }
        return current.defaultChannel();
    }

    /** After a preference changed: the stored result of the channel, or the automatic check if it is on and due. */
    public static void preferencesChanged() {
        if (WorkspacePreferences.shared().isUpdateChecks()) {
            checker().checkIfDue(channel());
        } else {
            checker().load(channel());
        }
    }
}
