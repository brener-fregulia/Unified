package unified.mlspike.client

import com.google.gson.JsonParser
import unified.mlspike.SpikeCommon
import unified.mlspike.mixinplugin.SpikeMixinPlugin

/**
 * Run-time Mixin verification (MDA1b). Compilation proves nothing about Mixin targets, so after start-up this
 * force-loads every target class Mixin accepted (which applies any pending Mixin) and compares the Mixins each
 * configuration declares with the ones the config plugin saw applied with at least one call site per injector
 * handler. A declared Mixin that was not applied, or applied without call sites, is a failure: missing target class,
 * changed method signature, missing injection point, or any other apply error.
 *
 * Normal run: every Mixin of unified_mlspike.mixins.json must be applied; the self-test configuration is skipped.
 * Self-test run (-Dunified_mlspike.mixinSelfTest=true): additionally, each deliberately broken Mixin of
 * unified_mlspike.selftest.mixins.json (defaultRequire 0, so nothing is fatal) must be reported as not working,
 * proving the check catches it without relying on a crash.
 */
object MixinVerifier {
    private const val CONFIG = "unified_mlspike.mixins.json"
    private const val SELF_TEST_CONFIG = "unified_mlspike.selftest.mixins.json"

    data class Result(val passed: Boolean, val lines: Map<String, String>)

    @JvmStatic
    fun verify(): Result {
        val selfTest = java.lang.Boolean.getBoolean("unified_mlspike.mixinSelfTest")
        val loader = MixinVerifier::class.java.classLoader
        val state = SpikeMixinPlugin.state()
        val loadErrors = mutableListOf<String>()
        state.filterKeys { it.startsWith("targets:") }.values.flatten().toSortedSet().forEach { target ->
            try {
                Class.forName(target.replace('/', '.'), false, loader)
            } catch (e: Throwable) {
                loadErrors += "$target: ${e.javaClass.simpleName}"
            }
        }
        // A Mixin counts as working only if it was applied and every injector handler has at least one call site.
        val injections = state["injections"].orEmpty()
        val notInjected = injections.filter { it.endsWith("=0") }.map { it.substringBefore('#') }.toSet()
        val applied = state["applied"].orEmpty().map { it.substringBefore(" -> ") }.toSet() - notInjected
        val required = declared(CONFIG, loader)
        val broken = declared(SELF_TEST_CONFIG, loader)
        val missingRequired = required - applied
        val brokenApplied = broken intersect applied
        val passed = missingRequired.isEmpty() && brokenApplied.isEmpty() && (!selfTest || (broken - applied) == broken)
        val lines = linkedMapOf(
            "mixin.verify.mode" to if (selfTest) "self-test" else "normal",
            "mixin.verify.required" to required.size.toString(),
            "mixin.verify.applied" to applied.sorted().joinToString(",") { it.substringAfterLast('.') },
            "mixin.verify.missing" to missingRequired.sorted().joinToString(",") { it.substringAfterLast('.') }.ifEmpty { "<none>" },
            "mixin.verify.selftest.detected" to
                if (selfTest) (broken - applied).sorted().joinToString(",") { it.substringAfterLast('.') } else "<skipped>",
            "mixin.verify.injections" to injections.sorted().joinToString(",") { it.substringAfterLast('.') },
            "mixin.verify.target_load_errors" to loadErrors.joinToString(",").ifEmpty { "<none>" },
            "mixin.verify.verdict" to if (passed) "PASS" else "FAIL",
        )
        return Result(passed, lines)
    }

    private fun declared(config: String, loader: ClassLoader): Set<String> {
        val stream = loader.getResourceAsStream(config) ?: error("Mixin configuration $config not found")
        val json = stream.reader().use { JsonParser.parseReader(it).asJsonObject }
        val pkg = json["package"].asString
        return listOf("mixins", "client", "server").flatMap { key ->
            json.getAsJsonArray(key)?.map { "$pkg.${it.asString}" } ?: emptyList()
        }.toSet()
    }

    internal fun report() {
        val result = verify()
        result.lines.forEach { (k, v) -> SpikeCommon.put(k, v) }
        val level = if (result.passed) "info" else "error"
        val message = "[${SpikeCommon.MOD_ID}] Mixin verification ${result.lines["mixin.verify.verdict"]}: ${result.lines}"
        if (level == "info") SpikeCommon.log.info(message) else SpikeCommon.log.error(message)
    }
}
