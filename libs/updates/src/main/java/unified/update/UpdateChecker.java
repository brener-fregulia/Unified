package unified.update;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import unified.core.version.UnifiedVersion;
import unified.release.Channel;
import unified.release.Manifest;
import unified.release.Platform;
import unified.release.Product;
import unified.release.Release;
import unified.release.ReleaseException;
import unified.release.SignedManifest;
import unified.release.TrustedKeys;

/**
 * The opt-in update check of one installation (administration specification §8.2). It reads and verifies one signed
 * manifest and says which release applies; it never downloads, installs or opens anything. Nothing runs and no thread
 * exists until a method is called, and all file and network work is on one background thread.
 */
public final class UpdateChecker implements AutoCloseable {
    private static final Duration BETWEEN_AUTOMATIC = Duration.ofHours(24);

    /** An installation without a readable version, or a build without a trusted key, has nothing to ask for. */
    private final Optional<Installation> installation;
    private final TrustedKeys keys;
    private final ManifestSource source;
    private final UpdateStore store;
    private final Clock clock;
    private final BiConsumer<String, Throwable> debug;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 5, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), task -> {
                Thread thread = new Thread(task, "Unified update check");
                thread.setDaemon(true);
                return thread;
            });
    private volatile UpdateStatus status;
    private volatile Consumer<UpdateStatus> listener = checked -> { };
    /** Worker thread only. */
    private boolean automaticDone;

    public UpdateChecker(Optional<Installation> installation, TrustedKeys keys, ManifestSource source, Path directory,
            Clock clock, BiConsumer<String, Throwable> debug) {
        this.installation = keys.trustedIds().isEmpty() ? Optional.empty() : installation;
        this.keys = keys;
        this.source = source;
        this.store = new UpdateStore(directory);
        this.clock = clock;
        this.debug = debug;
        this.status = UpdateStatus.of(this.installation.isPresent() ? UpdateStatus.State.NEVER_CHECKED
                : UpdateStatus.State.UNSUPPORTED, Optional.empty());
        worker.allowCoreThreadTimeOut(true);
    }

    /**
     * The production checker: the compiled-in keys and address. {@code version} is the product's own version text; one
     * that is not a Unified version makes the checker unsupported, never an error.
     */
    public static UpdateChecker create(Product product, Platform platform, String version, String minecraft,
            int protocolMin, int protocolMax, Path directory, BiConsumer<String, Throwable> debug) {
        Optional<Installation> installation;
        TrustedKeys keys;
        try {
            keys = bundledKeys();
            installation = Optional.of(new Installation(product, platform, UnifiedVersion.parse(version), minecraft,
                    Runtime.version().feature(), protocolMin, protocolMax));
        } catch (ReleaseException | IOException | IllegalArgumentException e) {
            debug.accept("update checks are not possible in this build", e);
            keys = TrustedKeys.none();
            installation = Optional.empty();
        }
        return new UpdateChecker(installation, keys, new HttpsManifestSource(version), directory, Clock.systemUTC(),
                debug);
    }

    private static TrustedKeys bundledKeys() throws IOException, ReleaseException {
        try (InputStream in = TrustedKeys.class.getResourceAsStream("trusted-keys.txt")) {
            if (in == null) {
                throw new IOException("trusted-keys.txt missing");
            }
            return TrustedKeys.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    public UpdateStatus status() {
        return status;
    }

    /** Called on the background thread after each network check. */
    public void onChecked(Consumer<UpdateStatus> consumer) {
        listener = consumer;
    }

    /** The channel used without a choice; stable when the installation is not known. */
    public Channel defaultChannel() {
        return installation.map(Installation::ownChannel).orElse(Channel.STABLE);
    }

    /** Shows what the last check of {@code channel} found, from the cached files; never uses the network. */
    public void load(Channel channel) {
        submit(channel, false, () -> false);
    }

    /** The automatic check: at most one per start and one in 24 hours. Call it only while the user has opted in. */
    public void checkIfDue(Channel channel) {
        submit(channel, false, () -> {
            Instant now = clock.instant();
            // A last check in the future means the clock was changed: due.
            boolean due = !automaticDone && store.lastCheck().filter(last -> !last.isAfter(now)
                    && now.isBefore(last.plus(BETWEEN_AUTOMATIC))).isEmpty();
            automaticDone |= due;
            return due;
        });
    }

    /** The user's explicit "Check now"; ignored while a check is running. */
    public void checkNow(Channel channel) {
        if (!status.checking()) {
            submit(channel, true, () -> true);
        }
    }

    private interface Decision {
        boolean fetch();
    }

    private void submit(Channel channel, boolean checking, Decision decision) {
        if (installation.isEmpty()) {
            return;
        }
        if (checking) {
            status = status.withChecking(true);
        }
        try {
            worker.execute(() -> {
                try {
                    run(installation.get(), channel, decision);
                } catch (RuntimeException e) {
                    debug.accept("update check failed", e);
                    status = UpdateStatus.of(UpdateStatus.State.UNKNOWN, Optional.of(clock.instant()));
                }
            });
        } catch (RejectedExecutionException e) {
            status = status.withChecking(false); // closed: the game or server is stopping
        }
    }

    private void run(Installation here, Channel channel, Decision decision) {
        String name = here.product().id() + "-" + channel.id() + ".json";
        UpdateStore.Entry before = store.entry(name);
        boolean fetch = decision.fetch();
        status = fromCache(here, channel, name, before).withChecking(fetch);
        if (!fetch) {
            return;
        }
        Instant now = clock.instant();
        UpdateStatus result;
        UpdateStore.Entry after;
        try {
            byte[][] files = source.fetch(name, name + ".sig");
            Manifest manifest = open(files, here, channel, now, before.sequence());
            store.cache(name, files[0], files[1]);
            result = found(here, manifest, channel, now);
            after = new UpdateStore.Entry(manifest.sequence(), Optional.of(now), true);
        } catch (IOException | ReleaseException e) {
            debug.accept("update check of " + name + " failed", e);
            result = UpdateStatus.of(UpdateStatus.State.UNKNOWN, Optional.of(now));
            after = new UpdateStore.Entry(before.sequence(), Optional.of(now), false);
        }
        try {
            store.write(name, after);
        } catch (IOException e) {
            debug.accept("could not store the update check", e);
        }
        status = result;
        listener.accept(result);
    }

    private UpdateStatus fromCache(Installation here, Channel channel, String name, UpdateStore.Entry entry) {
        if (entry.checked().isEmpty()) {
            return UpdateStatus.of(UpdateStatus.State.NEVER_CHECKED, Optional.empty());
        }
        Optional<byte[][]> files = entry.succeeded() ? store.cached(name) : Optional.empty();
        if (files.isPresent()) {
            try {
                return found(here, open(files.get(), here, channel, clock.instant(), entry.sequence()), channel,
                        entry.checked().get());
            } catch (ReleaseException e) {
                debug.accept("the stored " + name + " is no longer valid", e);
            }
        }
        return UpdateStatus.of(UpdateStatus.State.UNKNOWN, entry.checked());
    }

    private Manifest open(byte[][] files, Installation here, Channel channel, Instant now, long minimum)
            throws ReleaseException {
        return SignedManifest.open(files[0], files[1], keys, here.product(), channel, now, minimum);
    }

    private static UpdateStatus found(Installation here, Manifest manifest, Channel channel, Instant checked) {
        Optional<Release> latest = here.latest(manifest, channel);
        return new UpdateStatus(latest.filter(here::isNewer).isPresent() ? UpdateStatus.State.AVAILABLE
                : UpdateStatus.State.CURRENT, latest.map(release -> release.version().toString()),
                latest.map(release -> URI.create(release.product().notesUrl(release.version().toString()))),
                Optional.of(checked), false);
    }

    /** Stops a running check; the checker does nothing afterwards. */
    @Override
    public void close() {
        worker.shutdownNow();
    }
}
