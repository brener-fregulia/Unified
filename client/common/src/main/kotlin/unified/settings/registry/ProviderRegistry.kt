package unified.settings.registry

import java.util.function.Supplier
import org.slf4j.LoggerFactory
import unified.settings.api.UnifiedSettingsProvider

/** One installed module: its provider, or why it could not be created. */
data class ModuleEntry(val modId: String, val provider: UnifiedSettingsProvider?, val failure: Throwable?) {
    val available: Boolean get() = provider != null
}

/**
 * The client's components, registered explicitly by the client bootstrap (R1: no loader discovery, no reflection) and
 * resolved once, when the workspace first needs them. A provider that fails to load or to answer is isolated: it is
 * logged with its component id and shown as failed; the others work. Order: [UnifiedSettingsProvider.order], then
 * component id, so it never depends on registration order.
 */
object ProviderRegistry {
    private val logger = LoggerFactory.getLogger("unified_settings")

    private val registered = ArrayList<Candidate>()

    @Volatile
    private var cached: List<ModuleEntry>? = null

    /**
     * Registers a component's provider; created lazily, when the workspace first opens. Registration closes once the
     * modules are resolved: a later one is logged and ignored, so the workspace never changes under the player.
     */
    @JvmStatic
    fun register(moduleId: String, create: Supplier<UnifiedSettingsProvider>) {
        synchronized(this) {
            if (cached != null) {
                logger.warn("Settings provider of {} registered after the workspace opened; ignored", moduleId)
                return
            }
            registered += Candidate(moduleId, create)
        }
    }

    /** The registered modules in display order; resolved on first use. */
    @JvmStatic
    fun modules(): List<ModuleEntry> = cached ?: synchronized(this) {
        cached ?: resolve(registered.toList())
            .also { cached = it }
    }

    /** A provider to create: the component id and how to obtain the instance. */
    class Candidate(val modId: String, val create: Supplier<UnifiedSettingsProvider>)

    /** Creates, validates and orders providers; pure apart from logging, so it is unit-tested directly. */
    @JvmStatic
    fun resolve(candidates: List<Candidate>): List<ModuleEntry> {
        val entries = candidates.map { candidate ->
            try {
                val provider = candidate.create.get()
                // Read the identity once, so a provider that throws here is isolated now and not in the UI.
                provider.order
                provider.nameKey
                if (provider.moduleId != candidate.modId) {
                    logger.warn("Settings provider of {} reports module id {}", candidate.modId, provider.moduleId)
                }
                ModuleEntry(candidate.modId, provider, null)
            } catch (t: Throwable) {
                logger.error("Settings provider of {} failed to load", candidate.modId, t)
                ModuleEntry(candidate.modId, null, t)
            }
        }
        return entries
            .distinctBy { it.modId }
            .sortedWith(compareBy<ModuleEntry>({ it.provider?.order ?: Int.MAX_VALUE }, { it.modId }))
    }

    /** For tests: forget the registered and cached modules. */
    @JvmStatic
    fun reset() {
        synchronized(this) {
            registered.clear()
            cached = null
        }
    }
}
