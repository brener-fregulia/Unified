package unified.settings.registry;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import unified.settings.api.UnifiedSettingsProvider;

/**
 * The client's components, registered explicitly by the client bootstrap (R1: no loader discovery, no reflection) and
 * resolved once, when the workspace first needs them. A provider that fails to load or to answer is isolated: it is
 * logged with its component id and shown as failed; the others work. Order: {@link UnifiedSettingsProvider#getOrder()},
 * then component id, so it never depends on registration order.
 */
public final class ProviderRegistry {
    private static final Logger LOGGER = LoggerFactory.getLogger("unified_settings");
    private static final Comparator<ModuleEntry> ORDER = Comparator
            .comparingInt((ModuleEntry e) -> e.provider() != null ? e.provider().getOrder() : Integer.MAX_VALUE)
            .thenComparing(ModuleEntry::modId);

    /** Guarded by the class lock. */
    private static final List<Candidate> REGISTERED = new ArrayList<>();
    private static volatile @Nullable List<ModuleEntry> cached;

    private ProviderRegistry() {
    }

    /** A provider to create: the component id and how to obtain the instance. */
    public record Candidate(String modId, Supplier<UnifiedSettingsProvider> create) {
    }

    /**
     * Registers a component's provider; created lazily, when the workspace first opens. Registration closes once the
     * modules are resolved: a later one is logged and ignored, so the workspace never changes under the player.
     */
    public static synchronized void register(String moduleId, Supplier<UnifiedSettingsProvider> create) {
        if (cached != null) {
            LOGGER.warn("Settings provider of {} registered after the workspace opened; ignored", moduleId);
            return;
        }
        REGISTERED.add(new Candidate(moduleId, create));
    }

    /** The registered modules in display order; resolved on first use. */
    public static List<ModuleEntry> modules() {
        List<ModuleEntry> modules = cached;
        if (modules != null) {
            return modules;
        }
        synchronized (ProviderRegistry.class) {
            modules = cached;
            if (modules == null) {
                modules = resolve(List.copyOf(REGISTERED));
                cached = modules;
            }
            return modules;
        }
    }

    /**
     * Creates, validates and orders providers; pure apart from logging, so it is unit-tested directly. A component id
     * listed twice keeps its first entry. The result is unmodifiable.
     */
    public static List<ModuleEntry> resolve(List<Candidate> candidates) {
        List<ModuleEntry> entries = new ArrayList<>(candidates.size());
        Set<String> seen = new HashSet<>();
        for (Candidate candidate : candidates) {
            ModuleEntry entry = create(candidate);
            if (seen.add(entry.modId())) {
                entries.add(entry);
            }
        }
        entries.sort(ORDER);
        return List.copyOf(entries);
    }

    private static ModuleEntry create(Candidate candidate) {
        try {
            UnifiedSettingsProvider provider = candidate.create().get();
            // Read the identity once, so a provider that throws here is isolated now and not in the UI.
            provider.getOrder();
            provider.getNameKey();
            String reported = provider.getModuleId();
            if (!candidate.modId().equals(reported)) {
                LOGGER.warn("Settings provider of {} reports module id {}", candidate.modId(), reported);
            }
            return new ModuleEntry(candidate.modId(), provider, null);
        } catch (Throwable t) {
            LOGGER.error("Settings provider of {} failed to load", candidate.modId(), t);
            return new ModuleEntry(candidate.modId(), null, t);
        }
    }

    /** For tests: forget the registered and cached modules. */
    public static synchronized void reset() {
        REGISTERED.clear();
        cached = null;
    }
}
