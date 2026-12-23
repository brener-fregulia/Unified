package unified.server.paper;

import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import java.util.function.Function;
import org.bukkit.plugin.Plugin;
import org.slf4j.Logger;
import unified.protocol.MonotonicClock;
import unified.protocol.ProtocolLimits;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;
import unified.release.Platform;
import unified.release.Product;
import unified.update.ServerUpdates;
import unified.update.UpdateChecker;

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
    /** SA4: the attached Shulker Access adapter, or null. */
    private unified.server.paper.shulker.PaperShulkerAccess access;
    /** SA4: why Shulker Access is requested but not attached, or null. */
    private String accessProblem;
    /** UPD2: the server's own opt-in update check. */
    private final ServerUpdates updates;

    PaperRuntime(Plugin owner, Logger logger, CompanionConfig.Loaded loaded, ConfigFile.Io io, MonotonicClock clock) {
        this.owner = owner;
        this.logger = logger;
        this.clock = clock;
        this.updates = new ServerUpdates(() -> UpdateChecker.create(Product.SERVER, Platform.PAPER,
                owner.getPluginMeta().getVersion(), owner.getServer().getMinecraftVersion(),
                ProtocolLimits.PROTOCOL_VERSION, ProtocolLimits.PROTOCOL_VERSION,
                owner.getDataFolder().toPath().resolve("updates"), logger::debug), logger::info);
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
        updates.configure(live.config().updatesCheck());
    }

    /** UPD2: the {@code /unified status} line of the update check, or null while it is off. */
    String updateStatus() {
        return updates.status();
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
            if (previous.shulkerAccess() != next.shulkerAccess()) {
                shulkerAccess(next);
            }
        }
        updates.configure(next.updatesCheck());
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
                () -> new PaperDiagnostics(owner, () -> live().loaded(), this::companion, this::live,
                        this::shulkerAccessCheck, this::shulkerAccessProblem, this::updateStatus),
                unified.protocol.NamespacedId.of("unified", "paper"),
                player -> player.hasPermission(PaperAdminCommand.PERMISSION),
                player -> player.hasPermission(PaperAdminCommand.CONFIG_PERMISSION)));
        companion = created;
        shulkerAccess(config);
    }

    private void disable() {
        detachAccess();
        PaperCompanion running = companion;
        companion = null;
        if (running != null) {
            running.byeAll();
            running.unregister();
        }
    }

    /** Plugin disable: the running companion, which the plugin reports and clears, and nothing kept here. */
    PaperCompanion stop() {
        updates.close();
        // The plugin is already disabled: Paper refuses plugin messages now, so no offer change is sent (the sessions
        // end with the plugin anyway). The adapter still removes its menu listeners.
        if (access != null) {
            access.close();
            access = null;
        }
        PaperCompanion running = companion;
        companion = null;
        return running;
    }

    /**
     * SA4: attaches Shulker Access when the provider is on and this Paper build is qualified; detaches it otherwise.
     * The capability is offered only while attached, and only to players holding {@code unified.shulker_access}
     * (checked on every frame and every tick, so revocation and disabling apply to the next request). An unqualified
     * build keeps it off and says why; every other provider keeps running.
     */
    private void shulkerAccess(CompanionConfig config) {
        if (companion == null || !config.enabled() || !config.shulkerAccess()) {
            detachAccess();
            accessProblem = null;
            return;
        }
        if (access != null) {
            return;
        }
        String reason = unified.server.paper.shulker.PaperShulkerAccess.incompatibility();
        if (reason == null) {
            try {
                access = unified.server.paper.shulker.PaperShulkerAccess.attach(owner, logger, () -> companion != null
                        && live.config().enabled() && live.config().shulkerAccess());
            } catch (IllegalStateException refused) {
                reason = refused.getMessage();
            }
        }
        if (reason != null) {
            accessProblem = reason;
            logger.warn("{}: providers.shulker_access is on but Shulker Access stays off: {}. Nothing is offered; "
                    + "Shulker Preview and every other provider keep working.", PaperDiagnostics.NAME, reason);
            return;
        }
        accessProblem = null;
        companion.endpoint().attachShulkerAccess(access.backend());
        logger.warn(SHULKER_ACCESS_NOTICE);
    }

    private void detachAccess() {
        if (access == null) return;
        if (companion != null) companion.endpoint().attachShulkerAccess(null);
        access.close();
        access = null;
    }

    /** SA4 startup and live-enable notice (Q-SA6, Q-SA14: a warning, no extra flag). */
    static final String SHULKER_ACCESS_NOTICE = PaperDiagnostics.NAME + ": providers.shulker_access is on. Players with "
            + "the permission unified.shulker_access can move items into and out of Shulker Boxes in their own inventory "
            + "and in chests, trapped chests, barrels and Ender Chests they opened themselves. These operations fire "
            + "UnifiedShulkerAccessEvent, never InventoryClickEvent or InventoryDragEvent: protection plugins that only "
            + "watch those events do not see them.";

    /** SA4: null when Shulker Access is off or attached; otherwise why it is requested but not attached. */
    String shulkerAccessProblem() {
        return accessProblem;
    }

    /** SA4: the {@code /unified validate} line for Shulker Access while the provider is on; null when it is off. */
    CompanionDiagnostics.Check shulkerAccessCheck() {
        CompanionConfig config = live.config();
        if (!config.enabled() || !config.shulkerAccess()) return null;
        String name = "Provider shulker_access";
        if (access != null) {
            return CompanionDiagnostics.Check.pass(name, "attached on a qualified Paper build (Paper "
                    + unified.server.paper.shulker.PaperShulkerAccess.MINECRAFT + " builds "
                    + unified.server.paper.shulker.PaperShulkerAccess.QUALIFIED_BUILDS + "); permission "
                    + unified.server.paper.shulker.PaperShulkerAccess.PERMISSION);
        }
        return CompanionDiagnostics.Check.fail(name, "off: " + (accessProblem == null ? "not attached" : accessProblem));
    }

    /** SA4: whether the adapter is attached now. */
    boolean shulkerAccessAttached() {
        return access != null;
    }
}
