package unified.qol.core;

import unified.qol.core.compat.CompatibilityReport;
import unified.qol.core.compat.FeatureCompatibility;
import unified.qol.core.compat.ModPresence;
import unified.qol.core.config.ConfigurationService;
import unified.qol.core.config.FeatureChoice;
import unified.qol.core.config.LoadStatus;
import unified.qol.core.config.SaveResult;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Connects the registry, configuration, compatibility detection and lifecycle, and offers the Save → Apply operation for the
 * future settings screen (TX-5, TX-6). Every operation must run on the client thread (LC-7) and fails
 * fast otherwise.
 */
public final class CoreRuntime {
    private static final Logger LOGGER = LoggerFactory.getLogger("qol_unified");

    private final FeatureRegistry registry;
    private final ConfigurationService configuration;
    private final CompatibilityReport compatibility;
    private final FeatureLifecycle lifecycle;
    private final Thread clientThread;
    /** The global "Enable experimental features" preference; read only when an experimental feature exists. */
    private final BooleanSupplier experimentalGate;
    /** The gate as last applied to the lifecycle. */
    private boolean experimentalAllowed;

    private CoreRuntime(FeatureRegistry registry, ConfigurationService configuration,
            CompatibilityReport compatibility, FeatureLifecycle lifecycle, Thread clientThread,
            BooleanSupplier experimentalGate, boolean experimentalAllowed) {
        this.experimentalGate = experimentalGate;
        this.experimentalAllowed = experimentalAllowed;
        this.registry = registry;
        this.configuration = configuration;
        this.compatibility = compatibility;
        this.lifecycle = lifecycle;
        this.clientThread = clientThread;
    }

    /**
     * Loads configuration, detects installed conflicts, resolves startup choices, initializes the
     * lifecycle and starts enabled features. Conflict detection never writes configuration.
     */
    public static CoreRuntime start(FeatureRegistry registry, ConfigurationService configuration,
            ModPresence installedMods, Thread clientThread) {
        return start(registry, configuration, installedMods, clientThread, () -> false);
    }

    /**
     * As {@link #start(FeatureRegistry, ConfigurationService, ModPresence, Thread)}, with the global experimental
     * gate. The gate is read before any feature starts, and only when an experimental feature is registered.
     */
    public static CoreRuntime start(FeatureRegistry registry, ConfigurationService configuration,
            ModPresence installedMods, Thread clientThread, BooleanSupplier experimentalGate) {
        Objects.requireNonNull(clientThread, "clientThread");
        Objects.requireNonNull(experimentalGate, "experimentalGate");
        requireThread(clientThread);
        LoadStatus status = configuration.load();
        CompatibilityReport compatibility =
                CompatibilityReport.detectAndLog(registry, installedMods, configuration.choices());
        boolean allowed = registry.features().stream().anyMatch(f -> f.maturity() == FeatureMaturity.EXPERIMENTAL)
                && experimentalGate.getAsBoolean();
        var desired = new LinkedHashMap<String, DesiredFeature>();
        configuration.choices().forEach((id, choice) -> desired.put(id,
                gate(registry, id, compatibility.resolve(id, choice).toDesired(), allowed)));
        var lifecycle = new FeatureLifecycle(registry, desired, java.time.Clock.systemUTC(), compatibility::overlaps);
        ApplyReport report = lifecycle.startup();
        LOGGER.info("Configuration {}{}; {} of {} features active", status,
                status.readOnly() ? " (read-only)" : "",
                report.outcomes().stream().filter(o -> o.state() == FeatureState.ACTIVE).count(),
                registry.features().size());
        return new CoreRuntime(registry, configuration, compatibility, lifecycle, clientThread, experimentalGate,
                allowed);
    }

    /**
     * Precedence (§23.4): an experimental feature runs only when the gate is on AND the player's choice (with its
     * conflict default, CMP-2) is enabled. The gate only removes permission; it never enables a feature.
     */
    private static DesiredFeature gate(FeatureRegistry registry, String id, DesiredFeature desired, boolean allowed) {
        if (desired.enabled() && !allowed
                && registry.require(id).maturity() == FeatureMaturity.EXPERIMENTAL) {
            return new DesiredFeature(false, desired.settings());
        }
        return desired;
    }

    private DesiredFeature desired(String id) {
        return gate(registry, id, compatibility.resolve(id, configuration.choices().get(id)).toDesired(),
                experimentalAllowed);
    }

    /**
     * The global experimental gate may have changed: experimental features start or stop now, following their stored
     * choices, which stay untouched. Stable features are not touched.
     */
    public ApplyReport refreshExperimentalGate() {
        requireThread(clientThread);
        boolean allowed = experimentalGate.getAsBoolean();
        if (allowed == experimentalAllowed) {
            return new ApplyReport(java.util.List.of());
        }
        experimentalAllowed = allowed;
        var changes = new LinkedHashMap<String, DesiredFeature>();
        for (Feature feature : registry.features()) {
            if (feature.maturity() == FeatureMaturity.EXPERIMENTAL) {
                changes.put(feature.descriptor().id(), desired(feature.descriptor().id()));
            }
        }
        LOGGER.info("Experimental features {}", allowed ? "allowed" : "not allowed");
        return lifecycle.apply(changes);
    }

    /** Whether experimental features may run now (the gate as last applied). */
    public boolean experimentalAllowed() {
        return experimentalAllowed;
    }

    /** Whether {@code featureId} is experimental and the gate keeps it from running; its switch is locked. */
    public boolean experimentalLocked(String featureId) {
        return registry.require(featureId).maturity() == FeatureMaturity.EXPERIMENTAL && !experimentalAllowed;
    }

    /**
     * Validates and saves a draft, then applies runtime changes only if the save persisted. A failed
     * runtime transition does not undo the save (TX-7).
     *
     * @throws IllegalArgumentException if the draft is invalid; nothing is saved or applied
     */
    public CommitResult saveAndApply(Map<String, FeatureChoice> draft) {
        requireThread(clientThread);
        SaveResult saved = configuration.save(draft);
        if (!saved.persisted()) {
            return new CommitResult(saved, new ApplyReport(java.util.List.of()));
        }
        var changes = new LinkedHashMap<String, DesiredFeature>();
        draft.forEach((id, choice) -> changes.put(id, desired(id)));
        return new CommitResult(saved, lifecycle.apply(changes));
    }

    /** Explicit player retry of a failed disable (LC-5). */
    public TransitionOutcome retryDisable(String featureId) {
        requireThread(clientThread);
        return lifecycle.retryDisable(featureId);
    }

    public FeatureRegistry registry() {
        return registry;
    }

    /** Read access to lifecycle state; mutations go through this class. */
    public FeatureLifecycle lifecycle() {
        return lifecycle;
    }

    /**
     * Current choices with conflict defaults applied (CMP-2). A settings draft should start from
     * these; unchanged entries are not written, because conflict defaults are not explicit choices.
     */
    public Map<String, FeatureChoice> choices() {
        var resolved = new LinkedHashMap<String, FeatureChoice>();
        configuration.choices().forEach((id, choice) -> resolved.put(id, compatibility.resolve(id, choice)));
        return java.util.Collections.unmodifiableMap(resolved);
    }

    /** Conflict status of one feature for the settings UI. */
    public FeatureCompatibility compatibility(String featureId) {
        registry.require(featureId);
        return compatibility.status(featureId, configuration.choices().get(featureId));
    }

    /** All conflicts detected at startup. */
    public CompatibilityReport compatibilityReport() {
        return compatibility;
    }

    public LoadStatus configurationStatus() {
        return configuration.status();
    }

    public boolean configurationReadOnly() {
        return configuration.readOnly();
    }

    private static void requireThread(Thread owner) {
        if (Thread.currentThread() != owner) {
            throw new IllegalStateException("Core operations must run on the client thread (current: "
                    + Thread.currentThread().getName() + ")");
        }
    }

    /** Save outcome and runtime outcomes of one commit. {@code report} is empty when nothing was persisted. */
    public record CommitResult(SaveResult save, ApplyReport report) {
    }
}
