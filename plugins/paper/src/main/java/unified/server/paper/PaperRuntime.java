package unified.server.paper;

import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import java.util.function.Function;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;
import unified.protocol.MonotonicClock;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;

/**
 * The companion's lifecycle on Paper, including live configuration changes (SC9.1): kept apart from the
 * {@code JavaPlugin} so tests drive it with Bukkit fakes. Main thread only (Paper runs commands there).
 *
 * <p><b>Live activation (Q-SC21, investigated 2026-12-11).</b> Paper announces plugin channels to a client only when it
 * joins ({@code PlayerList.placeNewPlayer} → {@code CraftPlayer.sendSupportedChannels}, which reads the messenger's
 * incoming channels; verified in Paper 26.3 build 273 bytecode). Registering the channel at run time therefore needs
 * no restart: every player who joins afterwards is offered the companion, and players connected before it reconnect.
 * The alternative, keeping the channel registered while the companion is disabled and gating the endpoint, was not
 * adopted: it announces the channel from a disabled server (clients send a HELLO that is never answered and time out),
 * and it gives connected players nothing more, because a V1 client does not negotiate again after its handshake ended.
 */
final class PaperRuntime {
    /** Gson keeping numbers' text and key order, so live changes write unknown keys back as they were. */
    static final Function<String, Object> PARSER = json -> new GsonBuilder()
            .setObjectToNumberStrategy(ToNumberPolicy.LAZILY_PARSED_NUMBER).create().fromJson(json, Object.class);

    private final Plugin owner;
    private final Logger logger;
    private final MonotonicClock clock;
    private final LiveConfig live;
    private PaperCompanion companion;

    PaperRuntime(Plugin owner, Logger logger, CompanionConfig.Loaded loaded, ConfigFile.Io io, MonotonicClock clock) {
        this.owner = owner;
        this.logger = logger;
        this.clock = clock;
        this.live = new LiveConfig(loaded, new ConfigFile(loaded.file(), PARSER, io), this::apply, new LiveConfig.Log() {
            @Override
            public void info(String line) {
                logger.info(line);
            }

            @Override
            public void warn(String line) {
                logger.warn(line);
            }
        });
    }

    /** At plugin enable: start the companion when the configuration enables it. */
    void start() {
        if (live.config().enabled()) {
            enable(live.config());
        }
    }

    LiveConfig live() {
        return live;
    }

    /** The running companion, or {@code null} (disabled). */
    PaperCompanion companion() {
        return companion;
    }

    /** {@link LiveConfig.Applier}. */
    void apply(CompanionConfig previous, CompanionConfig next) {
        if (previous.enabled() != next.enabled()) {
            if (next.enabled()) {
                enable(next);
            } else {
                disable();
            }
        } else if (companion != null) {
            companion.reconfigure(next);
        }
        if (!previous.shulkerSummary() || !previous.enabled()) {
            String notice = CompanionDiagnostics.shulkerNotice(PaperDiagnostics.NAME, next);
            if (notice != null) {
                logger.warn(notice);
            }
        }
    }

    private void enable(CompanionConfig config) {
        if (companion != null) {
            return;
        }
        PaperCompanion created = new PaperCompanion(owner, config, logger, clock);
        created.register();
        // SC9.2: typed administration with the same permissions and LiveConfig as /unified.
        created.endpoint().attachAdmin(new unified.protocol.server.SourceAdmin<>(
                () -> new PaperDiagnostics(owner, () -> live().loaded(), this::companion, this::live),
                unified.protocol.NamespacedId.of("unified", "paper"),
                player -> player.hasPermission(PaperAdminCommand.PERMISSION),
                player -> player.hasPermission(PaperAdminCommand.CONFIG_PERMISSION)));
        companion = created;
    }

    private void disable() {
        PaperCompanion running = companion;
        companion = null;
        if (running != null) {
            running.byeAll();
            running.unregister();
        }
    }

    /** Plugin disable: the running companion, which the plugin reports and clears, and nothing kept here. */
    PaperCompanion stop() {
        PaperCompanion running = companion;
        companion = null;
        return running;
    }
}
