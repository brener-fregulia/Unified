package unified.server.common;

import com.google.gson.GsonBuilder;
import com.google.gson.ToNumberPolicy;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Predicate;
import net.minecraft.SharedConstants;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.permissions.PermissionLevel;
import org.slf4j.Logger;
import unified.protocol.NamespacedId;
import unified.protocol.ProtocolLimits;
import unified.protocol.server.CompanionConfig;
import unified.protocol.server.CompanionDiagnostics;
import unified.protocol.server.ConfigFile;
import unified.protocol.server.LiveConfig;
import unified.protocol.server.SourceAdmin;
import unified.release.Platform;
import unified.release.Product;
import unified.server.common.shulker.ShulkerEngine;
import unified.update.ServerUpdates;
import unified.update.UpdateChecker;

/**
 * The life of the server companion on a mod loader (Fabric, NeoForge): configuration, the running
 * {@link CompanionServer}, live changes, administration, Shulker Access and the update check. The loader's adapter
 * creates one, forwards its events and supplies the {@link Loader}; every decision is here, once. Vanilla classes only.
 *
 * <p>The configuration is read once at start (leniently). {@code /unified config set} and {@code /unified reload}
 * change it live ({@link LiveConfig}): a provider or limit change reconfigures the running endpoint; {@code enabled}
 * starts or stops it, and disabling first ends every session with a BYE.
 */
public final class CompanionHost {
    public static final String MOD_ID = "unified_server";
    /** The companion's own policy file in the loader's configuration directory (Q-SC11). */
    public static final String CONFIG_FILE = "unified-server.json";
    static final Identifier SHULKER_PERMISSION = Identifier.fromNamespaceAndPath("unified", "shulker_access");
    static final PermissionLevel SHULKER_FALLBACK = PermissionLevel.GAMEMASTERS;
    /** Every permission the companion asks for, with its operator level, for loaders that register them ahead. */
    public static final Map<Identifier, PermissionLevel> PERMISSIONS = Map.of(
            AdminCommands.PERMISSION, AdminCommands.FALLBACK_LEVEL,
            AdminCommands.CONFIG_PERMISSION, AdminCommands.CONFIG_FALLBACK_LEVEL,
            SHULKER_PERMISSION, SHULKER_FALLBACK);

    /**
     * Gson keeping the text of numbers, so a live change writes back unknown keys' numbers exactly as they were and
     * objects keep their key order.
     */
    private static final Function<String, Object> PARSER = json -> new GsonBuilder()
            .setObjectToNumberStrategy(ToNumberPolicy.LAZILY_PARSED_NUMBER).create().fromJson(json, Object.class);

    /** What the companion needs of its mod loader. */
    public interface Loader {
        /** The product's name in logs and {@code /unified}. */
        String name();

        /** The loader in the administration protocol, for example {@code unified:fabric}. */
        NamespacedId id();

        Platform releasePlatform();

        String version();

        Path configDir();

        /** The {@code /unified status} platform line; {@code %s} stands for "dedicated" or "integrated". */
        String versions();

        /** Whether frames from clients reach {@link CompanionHost#receive} now. */
        boolean receiving();

        /** Whether the channel's payload type is registered in both directions. */
        boolean channelRegistered();

        /** The companion was enabled or disabled: announce or withdraw the channel where the loader can. */
        void receiving(boolean enabled);

        boolean canSend(ServerPlayer player);

        /** Sends one frame; a player who cannot receive it is skipped. */
        void send(ServerPlayer player, byte[] frame);

        /** A named permission, or an operator level without a permissions mod. */
        Predicate<CommandSourceStack> permission(Identifier permission, PermissionLevel fallback);

        /** The same for a node of the command tree, where a loader may need a predicate type of its own (NeoForge 26.4). */
        default Predicate<CommandSourceStack> commandPermission(Identifier permission, PermissionLevel fallback) {
            return permission(permission, fallback);
        }

        /** Loader checks of {@code /unified doctor}. */
        List<CompanionDiagnostics.Check> checks();
    }

    private static volatile CompanionHost instance;

    private final Loader loader;
    private final Logger logger;
    private final LiveConfig live;
    private volatile CompanionServer current;
    private volatile MinecraftServer running;
    /** UPD2: a dedicated server's own opt-in update check; null without one. */
    private volatile ServerUpdates updates;

    /** Reads the configuration and logs the start-up lines. The adapter then forwards the loader's events. */
    public CompanionHost(Loader loader, Logger logger) {
        this.loader = loader;
        this.logger = logger;
        Path file = loader.configDir().resolve(CONFIG_FILE);
        CompanionConfig.Loaded loaded = CompanionConfig.loadReport(file, PARSER);
        loaded.warnings().forEach(logger::warn);
        live = new LiveConfig(loaded, new ConfigFile(file, PARSER, ConfigFile.FILES), this::apply,
                new LiveConfig.Log() {
                    @Override
                    public void info(String line) {
                        logger.info(line);
                    }

                    @Override
                    public void warn(String line) {
                        logger.warn(line);
                    }
                });
        instance = this;
        if (loaded.config().enabled()) {
            loader.receiving(true);
        }
        logger.info(CompanionDiagnostics.startupLine(loader.name(), loader.version(), loaded));
        shulkerNotice(loaded.config());
    }

    /** The companion of the running server, or {@code null} (none running, or disabled). */
    public static CompanionServer current() {
        CompanionHost host = instance;
        return host == null ? null : host.current;
    }

    /** This process's companion; {@code null} before the loader started it. */
    public static CompanionHost instance() {
        return instance;
    }

    /** The product's name, for example "Unified Server Fabric". */
    public String name() {
        return loader.name();
    }

    /** The loader in the administration protocol, for example "unified:fabric". */
    public String platform() {
        return loader.id().toString();
    }

    /** Whether frames from clients reach the companion now. */
    public boolean receiving() {
        return loader.receiving();
    }

    Loader loader() {
        return loader;
    }

    Logger logger() {
        return logger;
    }

    LiveConfig live() {
        return live;
    }

    /** UPD2: the {@code /unified status} line of the update check, or null while it is off. */
    String updateStatus() {
        ServerUpdates check = updates;
        return check != null ? check.status() : running != null && live.config().updatesCheck()
                ? "not checked on an integrated server; Unified Client has its own check" : null;
    }

    // ---- The loader's events (server thread) ----

    public void starting(MinecraftServer server) {
        running = server;
        if (server.isDedicatedServer()) {
            updates = new ServerUpdates(() -> UpdateChecker.create(Product.SERVER, loader.releasePlatform(),
                    loader.version(), SharedConstants.getCurrentVersion().name(), ProtocolLimits.PROTOCOL_VERSION,
                    ProtocolLimits.PROTOCOL_VERSION, loader.configDir().resolve("unified-server-updates"),
                    logger::debug), logger::info);
            updates.configure(live.config().updatesCheck());
        }
        if (live.config().enabled()) {
            start(server, live.config());
        }
    }

    public void stopped() {
        stop(false);
        running = null;
        if (updates != null) {
            updates.close();
            updates = null;
        }
    }

    public void ticked() {
        CompanionServer companion = current;
        if (companion != null) {
            companion.tick(); // SC9.2: deferred OFFER_CHANGED only; returns at once when none is pending
        }
    }

    public void disconnected(ServerPlayer player) {
        CompanionServer companion = current;
        if (companion != null) {
            companion.disconnect(player.getUUID());
        }
    }

    /** One frame from a player; dropped while the companion is disabled. */
    public void receive(ServerPlayer player, byte[] frame) {
        CompanionServer companion = current;
        if (companion != null) {
            companion.receive(player, frame, bytes -> loader.send(player, bytes));
        }
    }

    // ---- Life of the companion ----

    private void start(MinecraftServer server, CompanionConfig config) {
        CompanionServer companion = new CompanionServer(server, config, logger);
        companion.outbound(loader::send);
        companion.attachAdmin(adminBackend(server, ServerPlayer::createCommandSourceStack));
        if (server.isDedicatedServer() && config.shulkerAccess()) {
            attachAccess(companion);
        }
        current = companion;
    }

    /**
     * SC9.2: typed administration with the same permissions ({@code unified:admin}, {@code unified:admin.config}),
     * checks and LiveConfig as {@code /unified}; permissions are evaluated on every request, from {@code source}.
     */
    public SourceAdmin<ServerPlayer> adminBackend(MinecraftServer server,
            Function<ServerPlayer, CommandSourceStack> source) {
        Predicate<CommandSourceStack> admin = AdminCommands.permission(loader);
        Predicate<CommandSourceStack> config = AdminCommands.configPermission(loader);
        return new SourceAdmin<>(() -> new HostDiagnostics(this, server), loader.id(),
                player -> admin.test(source.apply(player)), player -> config.test(source.apply(player)));
    }

    /** The Shulker Access permission on a dedicated server: {@code unified:shulker_access}, or operator level 2. */
    Predicate<CommandSourceStack> shulkerPermission() {
        return loader.permission(SHULKER_PERMISSION, SHULKER_FALLBACK);
    }

    private void attachAccess(CompanionServer companion) {
        Predicate<CommandSourceStack> permission = shulkerPermission();
        companion.attachShulkerAccess(new ShulkerEngine(player -> current == companion && live.config().enabled()
                && live.config().shulkerAccess() && permission.test(player.createCommandSourceStack()), logger, true));
    }

    /** Drops the running companion; {@code bye} first ends every session with a BYE (live disable). */
    private void stop(boolean bye) {
        CompanionServer companion = current;
        current = null;
        if (companion != null && bye) {
            companion.byeAll(loader::send);
        }
    }

    /** {@link LiveConfig.Applier}: server thread (commands run there). */
    private void apply(CompanionConfig previous, CompanionConfig next) {
        if (previous.enabled() != next.enabled()) {
            if (next.enabled()) {
                loader.receiving(true);
                MinecraftServer server = running;
                if (server != null) {
                    start(server, next);
                }
            } else {
                stop(true);
                loader.receiving(false);
            }
        } else {
            CompanionServer companion = current;
            if (companion != null) {
                companion.reconfigure(next);
                if (running != null && running.isDedicatedServer() && previous.shulkerAccess() != next.shulkerAccess()) {
                    if (next.shulkerAccess()) {
                        attachAccess(companion);
                    } else {
                        companion.attachShulkerAccess(null);
                    }
                }
            }
        }
        if (updates != null) {
            updates.configure(next.updatesCheck());
        }
        if (!previous.shulkerSummary() || !previous.enabled()) {
            shulkerNotice(next);
        }
    }

    private void shulkerNotice(CompanionConfig config) {
        String notice = CompanionDiagnostics.shulkerNotice(loader.name(), config);
        if (notice != null) {
            logger.warn(notice);
        }
    }
}
