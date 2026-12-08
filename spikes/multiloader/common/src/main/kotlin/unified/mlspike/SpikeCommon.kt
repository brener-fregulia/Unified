package unified.mlspike

import org.slf4j.LoggerFactory
import unified.mlspike.plain.FeatureFlags
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Shared, side-independent code: runs on clients and dedicated servers, so it never touches client classes. */
object SpikeCommon {
    const val MOD_ID: String = "unified_mlspike"
    internal val log = LoggerFactory.getLogger(MOD_ID)

    private val report = linkedMapOf<String, String>()
    private val events = mutableListOf<String>()
    lateinit var platform: SpikePlatform
        private set
    lateinit var flags: FeatureFlags
        private set

    @JvmStatic
    @Synchronized
    fun init(platform: SpikePlatform) {
        if (this::platform.isInitialized) return
        val start = System.nanoTime()
        this.platform = platform
        flags = readFlags(platform)
        put("loader", platform.loaderName())
        put("java.version", Runtime.version().toString())
        put("kotlin.version", KotlinVersion.CURRENT.toString())
        put("config.title_hook", flags.flag("title_hook", true).toString())
        put("config.label", flags.text("label", "<missing>"))
        put("loaded.minecraft", platform.isModLoaded("minecraft").toString())
        // Evidence for MDA2a (observation only, no native call): the module identity of each layer of code.
        describe("common", SpikeCommon::class.java)
        describe("plain", FeatureFlags::class.java)
        describe("kotlin", Unit::class.java)
        put("jvm.native-access-args", ManagementFactory.getRuntimeMXBean().inputArguments
            .filter { it.contains("native-access") }.joinToString(" ").ifEmpty { "<none>" })
        describeCodeSource("kotlin", Unit::class.java)
        describeCodeSource("common", SpikeCommon::class.java)
        put("common.init_micros", ((System.nanoTime() - start) / 1000).toString())
        event("common-init")
        log.info("[{}] common init on {} (Kotlin {}), config label '{}'", MOD_ID, platform.loaderName(),
            KotlinVersion.CURRENT, flags.text("label", "<missing>"))
    }

    /** Milliseconds since the JVM started (RuntimeMXBean start time). */
    @JvmStatic
    fun millisSinceJvmStart(): Long = System.currentTimeMillis() - ManagementFactory.getRuntimeMXBean().startTime

    /** Appends "name@thread+ms" to the ordered event list in the report (initialization order and thread ownership). */
    @JvmStatic
    @Synchronized
    fun event(name: String) {
        events += "$name@${Thread.currentThread().name}+${millisSinceJvmStart()}ms"
        put("events", events.joinToString(" | "))
    }

    private fun describeCodeSource(name: String, type: Class<*>) {
        val location = type.protectionDomain?.codeSource?.location?.toString() ?: "<none>"
        put("$name.code_source", location.substringAfterLast('/').ifEmpty { location })
    }

    private fun readFlags(platform: SpikePlatform): FeatureFlags {
        val file = platform.configDir().resolve("$MOD_ID.properties")
        if (Files.notExists(file)) {
            Files.createDirectories(file.parent)
            Files.writeString(file, FeatureFlags.DEFAULTS)
            put("config.created", "true")
        }
        return FeatureFlags.parse(Files.readString(file))
    }

    private fun describe(name: String, type: Class<*>) {
        val module = type.module
        put("$name.module", if (module.isNamed) module.name else "<unnamed>")
        put("$name.module.native-access", module.isNativeAccessEnabled.toString())
        put("$name.module.layer", module.layer?.let { if (it === ModuleLayer.boot()) "boot" else "child" } ?: "<none>")
        put("$name.classloader", type.classLoader?.let { it.name ?: it.javaClass.name } ?: "<bootstrap>")
    }

    @JvmStatic
    @Synchronized
    fun put(key: String, value: String) {
        report[key] = value
        if (this::platform.isInitialized) writeReport()
    }

    private fun writeReport() {
        val file = platform.gameDir().resolve("$MOD_ID-report.txt")
        val tmp = file.resolveSibling("${file.fileName}.tmp")
        Files.writeString(tmp, report.entries.joinToString("") { "${it.key}=${it.value}\n" })
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
