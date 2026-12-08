package unified.mlspike.client

import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import unified.mlspike.SpikeClientHooks
import unified.mlspike.SpikeCommon
import unified.mlspike.SpikePlatform

/**
 * Shared client code. The loader adapter only forwards lifecycle callbacks; everything else is here.
 * With -Dunified_mlspike.autoExit=true the client closes itself once no new screen has been initialized for
 * 60 ticks (smoke test: normally the title screen); it never creates or opens a world.
 */
object SpikeClient {
    private const val EXIT_AFTER_TICKS = 60
    private val autoExit = java.lang.Boolean.getBoolean("unified_mlspike.autoExit")

    private var ticks = 0
    private var titleTick = -1
    private var titleCount = 0
    private var screenInitCount = 0
    private var lastScreenTick = -1
    private val screens = linkedSetOf<String>()
    private var initialized = false

    @JvmStatic
    fun init(platform: SpikePlatform, hooks: SpikeClientHooks) {
        check(!initialized) { "client already initialized" }
        initialized = true
        val start = System.nanoTime()
        SpikeCommon.init(platform)
        SpikeCommon.event("client-init")
        hooks.onClientTick(::tick)
        hooks.onClientStopping(::stopping)
        SpikeCommon.put("client.init", "true")
        SpikeCommon.put("client.autoExit", autoExit.toString())
        SpikeCommon.put("client.init_micros", ((System.nanoTime() - start) / 1000).toString())
    }

    /** Called by the shared Mixin when the title screen initializes. */
    @JvmStatic
    fun onTitleScreen() {
        if (!SpikeCommon.flags.flag("title_hook", true)) return
        titleCount++
        SpikeCommon.put("mixin.behavior.title_screen_calls", titleCount.toString())
        if (titleTick < 0) {
            SpikeCommon.event("title-screen")
            SpikeCommon.put("timing.jvm_start_to_title_ms", SpikeCommon.millisSinceJvmStart().toString())
            titleTick = ticks
            SpikeCommon.put("mixin.title_screen", "applied")
            SpikeCommon.put("client.title_screen_tick", ticks.toString())
            SpikeCommon.log.info("[{}] title screen reached at client tick {}", SpikeCommon.MOD_ID, ticks)
            val verifyStart = System.nanoTime()
            MixinVerifier.report()
            SpikeCommon.put("mixin.verify.micros", ((System.nanoTime() - verifyStart) / 1000).toString())
        }
    }

    /** Called by the shared Mixin on every Screen#init(int, int). */
    @JvmStatic
    fun onScreen(screen: Screen) {
        lastScreenTick = ticks
        screenInitCount++
        SpikeCommon.put("mixin.behavior.screen_init_calls", screenInitCount.toString())
        if (screens.add(screen.javaClass.simpleName)) SpikeCommon.put("client.screens", screens.joinToString(","))
    }

    private fun tick() {
        ticks++
        if (autoExit && lastScreenTick >= 0 && ticks - lastScreenTick == EXIT_AFTER_TICKS) {
            SpikeCommon.put("client.ticks_at_exit", ticks.toString())
            SpikeCommon.put("client.world_loaded", (Minecraft.getInstance().level != null).toString())
            Minecraft.getInstance().stop()
        }
    }

    private fun stopping() {
        SpikeCommon.event("client-stopping")
        SpikeCommon.put("client.ticks", ticks.toString())
        SpikeCommon.put("shutdown", "clean")
        SpikeCommon.log.info("[{}] client stopping after {} ticks", SpikeCommon.MOD_ID, ticks)
    }
}
