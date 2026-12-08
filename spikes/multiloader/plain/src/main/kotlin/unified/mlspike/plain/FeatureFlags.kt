package unified.mlspike.plain

/**
 * Feature flags parsed from `key=value` lines: the loader-independent part of the spike's configuration.
 * Unknown keys are kept, malformed lines and comments are ignored, booleans accept only `true`/`false`.
 */
class FeatureFlags private constructor(private val values: Map<String, String>) {

    fun flag(name: String, default: Boolean): Boolean = when (values[name]) {
        "true" -> true
        "false" -> false
        else -> default
    }

    fun text(name: String, default: String): String = values[name] ?: default

    fun keys(): Set<String> = values.keys

    companion object {
        /** The file the spike writes when none exists. */
        const val DEFAULTS: String = "# Unified multi-loader spike (development only)\ntitle_hook=true\nlabel=default\n"

        @JvmStatic
        fun parse(text: String): FeatureFlags {
            val values = linkedMapOf<String, String>()
            for (raw in text.lineSequence()) {
                val line = raw.trim()
                if (line.isEmpty() || line.startsWith("#")) continue
                val eq = line.indexOf('=')
                if (eq <= 0) continue
                values[line.substring(0, eq).trim()] = line.substring(eq + 1).trim()
            }
            return FeatureFlags(values)
        }
    }
}
