package unified.client;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.settings.SettingsSystem;
import unified.settings.config.WorkspacePreferences;
import unified.settings.registry.ProviderRegistry;
import unified.settings.transfer.ConfigPart;
import unified.settings.transfer.ConfigTransfer;
import unified.settings.transfer.ConfigTransfers;
import unified.settings.ui.SettingsEntry;

/**
 * The one start sequence of Unified Client (R1). The loader adapter calls {@link #start} once, on the client thread,
 * with its platform and the components in their fixed order:
 *
 * <ol>
 *   <li>the Settings system gets the configuration directory (before anything reads a preference, such as the
 *       experimental gate);</li>
 *   <li>a waiting settings import is applied ({@link ConfigTransfers}), before any file it replaces is read;</li>
 *   <li>the Settings key, Options button and title-screen key are wired ({@link SettingsEntry});</li>
 *   <li>each component starts, in list order;</li>
 *   <li>each component's Settings provider is registered, to be created when the workspace first opens;</li>
 *   <li>the update check starts, only when the player turned it on ({@link ClientUpdates}).</li>
 * </ol>
 *
 * <p>{@link #stop} runs the components' stop steps in reverse order. A second {@code start} in the same game is
 * refused, so no component can initialize twice. A component that throws while starting stops the game, as a failing
 * mod entry point did before consolidation; nothing is hidden.
 */
public final class ClientBootstrap {
    /** The client's mod id on every loader. */
    public static final String MOD_ID = "unified_client";

    private static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);
    private static final AtomicBoolean STARTED = new AtomicBoolean();

    private final List<ClientComponent> components;
    private final AtomicBoolean stopped = new AtomicBoolean();

    private ClientBootstrap(List<ClientComponent> components) {
        this.components = components;
    }

    /** Runs the start sequence once; see the class description. */
    public static ClientBootstrap start(ClientPlatform platform, List<ClientComponent> components) {
        if (!STARTED.compareAndSet(false, true)) {
            throw new IllegalStateException("Unified Client is already started");
        }
        return run(platform, components, SettingsEntry::register);
    }

    /** The sequence itself, without the once-per-game guard; for unit tests. */
    static ClientBootstrap run(ClientPlatform platform, List<ClientComponent> components, Runnable settingsEntry) {
        long started = System.nanoTime();
        List<ClientComponent> ordered = List.copyOf(components);
        List<String> ids = new ArrayList<>();
        for (ClientComponent component : ordered) {
            if (ids.contains(component.id())) {
                throw new IllegalArgumentException("Component " + component.id() + " is listed twice");
            }
            ids.add(component.id());
        }
        LoaderHooks.install(platform.hooks());
        Path configDir = platform.configDir();
        SettingsSystem.install(configDir);
        List<ConfigPart> parts = new ArrayList<>();
        parts.add(WorkspacePreferences.PART);
        ordered.stream().map(ClientComponent::configPart).filter(Objects::nonNull).forEach(parts::add);
        ConfigTransfers.start(new ConfigTransfer(configDir, parts, new ConfigTransfer.Environment(
                platform.clientVersion(), platform.minecraftVersion(), platform.releasePlatform().id()),
                Clock.systemUTC()));
        settingsEntry.run();
        for (ClientComponent component : ordered) {
            component.start(platform);
        }
        for (ClientComponent component : ordered) {
            ProviderRegistry.register(component.id(), component::createSettingsProvider);
        }
        ClientUpdates.start(platform);
        LOGGER.info("Unified initialized: components {} in {} ms", ids, (System.nanoTime() - started) / 1_000_000);
        return new ClientBootstrap(ordered);
    }

    /** Stops the components in reverse order, once; a failing stop step is logged and the others still run. */
    public void stop() {
        if (!stopped.compareAndSet(false, true)) {
            return;
        }
        for (ClientComponent component : components.reversed()) {
            try {
                component.stop();
            } catch (RuntimeException e) {
                LOGGER.error("Unified: component {} failed to stop", component.id(), e);
            }
        }
        ClientUpdates.stop();
        LOGGER.info("Unified stopped");
    }
}
