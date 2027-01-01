// Project Unified: Unified Client, the optional Unified Server companions and their shared protocol
// (docs/architecture/monorepo.md).

import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

// Loom is declared once here so all modules share one plugin classloader; each module applies it itself.
plugins {
    base
    alias(tools.plugins.loom) apply false
    id("net.neoforged.moddev") apply false
}

// MV2.1 keeps production outputs and test classes separate from the default 26.3 build.
val clientTarget = providers.gradleProperty("unified.mc").orElse("26.3").get()
require(clientTarget in setOf("1.21", "1.21.1", "1.21.2", "1.21.3", "1.21.4", "1.21.5", "1.21.6", "1.21.7", "1.21.8", "1.21.9", "1.21.10", "1.21.11", "26.1", "26.1.1", "26.1.2", "26.2", "26.3", "26.4", "26.4.1"))
val port = clientTarget != "26.3"
/** `_26_4_1` for a port, empty for the default target: the suffix of its keys in the gradle.properties files. */
val targetSuffix = if (port) "_" + clientTarget.replace('.', '_') else ""
/** The two calls of the game-test module that have another form before 1.21.2: a registry's entry and a buffer's size. */
fun before2Calls(bytes: ByteArray): ByteArray {
    val text = String(bytes, Charsets.ISO_8859_1)
    if ("method_46747" !in text && "method_1234" !in text) return bytes
    val objects = java.lang.classfile.ClassHierarchyResolver.ClassHierarchyInfo.ofClass(java.lang.constant.ConstantDescs.CD_Object)
    val files = java.lang.classfile.ClassFile.of(java.lang.classfile.ClassFile.ClassHierarchyResolverOption.of(
        java.lang.classfile.ClassHierarchyResolver.defaultResolver().orElse { objects }))
    return files.transformClass(files.parse(bytes), java.lang.classfile.ClassTransform.transformingMethodBodies { code, element ->
        val call = element as? java.lang.classfile.instruction.InvokeInstruction
        val target = call?.let { it.owner().asInternalName() + "." + it.name().stringValue() + it.type().stringValue() }
        if (target == "net/minecraft/class_276.method_1234(II)V") {
            code.iconst_1() // whether to check for errors
            code.invokevirtual(call.owner().asSymbol(), "method_1234", java.lang.constant.MethodTypeDesc.ofDescriptor("(IIZ)V"))
        } else if (call != null && target!!.startsWith("net/minecraft/class_2378.method_46747(")) {
            code.invokeinterface(call.owner().asSymbol(), "method_40290", call.typeSymbol())
        } else {
            code.with(element)
        }
    })
}
/**
 * Fabric's client game-test module of 1.21.4 for an older target (tests only, never distributed): a copy under build/
 * without what the older game lacks. Its class for 1.21.4's check of a minimized window is not applied; before 1.21.2
 * neither is the one that prepares worlds for dedicated test servers, and two methods have other names (intermediary, compared on 2026-12-29 with both releases' mappings).
 */
fun olderGameTestModule(version: String): File {
    val copy = rootProject.file("build/$clientTarget/gametest-module/fabric-client-gametest-api-v1-$version+unified.4.jar")
    if (copy.isFile) return copy
    // Resolved by the root project: Loom's own repositories may not be used this early.
    repositories { maven("https://maven.fabricmc.net/") { name = "FabricGameTest" } }
    val official = configurations.detachedConfiguration(
        dependencies.create("net.fabricmc.fabric-api:fabric-client-gametest-api-v1:$version")).apply { isTransitive = false }.singleFile
    val before2 = clientTarget.split(".").getOrElse(2) { "0" }.toInt() < 2
    val names = if (!before2) mapOf()
        else mapOf("method_63588" to "method_18858", "method_61945" to "method_30132") // tell; the cursor's own event again
    copy.parentFile.mkdirs()
    val part = File(copy.path + ".part")
    java.util.zip.ZipFile(official).use { source ->
        java.util.zip.ZipOutputStream(part.outputStream()).use { out ->
            for (entry in source.entries()) {
                // The copy is not what Fabric signed: an installed game checks the signature and would refuse it.
                if (Regex("META-INF/[^/]+\\.(SF|RSA|DSA|EC)").matches(entry.name)) continue
                var bytes = source.getInputStream(entry).readBytes()
                if (entry.name == "fabric-client-gametest-api-v1.mixins.json") {
                    val text = bytes.decodeToString()
                    check("\"input.MinecraftClientMixin\"," in text) { "another game-test module: $official" }
                    // The second one keeps a new world for a dedicated test server, from a local variable 1.21.1 lacks.
                    val kept = text.replace("\"input.MinecraftClientMixin\",", "")
                        .let { if (before2) it.replace(Regex(""",\s*"world.CreateWorldScreenMixin""""), "") else it }
                    check("world.CreateWorldScreenMixin" in kept != before2) { "another game-test module: $official" }
                    bytes = kept.encodeToByteArray()
                } else if (entry.name.endsWith("refmap.json")) {
                    bytes = names.entries.fold(bytes.decodeToString()) { text, (from, to) -> text.replace(from, to) }.encodeToByteArray()
                } else if (before2 && entry.name.endsWith(".class")) bytes = before2Calls(bytes)
                out.putNextEntry(java.util.zip.ZipEntry(entry.name))
                out.write(bytes)
                out.closeEntry()
            }
        }
    }
    check(part.renameTo(copy)) { "cannot write $copy" }
    return copy
}
val olderGameTests = providers.gradleProperty("client_gametest$targetSuffix").orNull?.let(::olderGameTestModule)
extra["olderGameTests"] = olderGameTests
/**
 * The version adapters a target compiles with: directories under targets/, from the most general to the most specific
 * (MV2.3). A class or patch in a later directory replaces the one with the same path before it, so a target holds only
 * what differs. A patch release that needs no code of its own shares its line's; it is still built, versioned and
 * validated separately.
 */
val targetAdapters: List<String> = providers.gradleProperty("adapters$targetSuffix").get().split(',')
/**
 * JEI has the search API that Unified's plugin implements since 1.21.11, and in its maintained line for 1.21.1. That line
 * also names 1.21, but the MezzConfig it requires accepts 1.21.1 only (checked 2026-12-29).
 */
val jeiSearch = "mc1_21_10" !in targetAdapters || clientTarget == "1.21.1"
extra["jeiSearch"] = jeiSearch
/** RV4: an official EMI exists for 1.21 and 1.21.1 only. */
val emi = providers.gradleProperty("emi_version$targetSuffix").isPresent
val targetBuild = if (port) "build/$clientTarget" else "build"
/** Before 26.1: Minecraft is obfuscated, runs on Java 21 and uses other names (targets/legacy.gradle.kts). */
val legacy = clientTarget.startsWith("1.")
extra["legacy"] = legacy
extra["javaRelease"] = if (legacy) 21 else 25 // the target's own Java; one JDK compiles every target
/** A Loom configuration for a dependency that contains Minecraft names: obfuscated targets remap it. */
extra["modConfiguration"] = { name: String -> if (legacy) "mod" + name.replaceFirstChar { it.uppercase() } else name }
/** A dependency on a module that names Minecraft classes: Loom's remapped targets publish them under Mojang's names. */
extra["minecraftProject"] = { path: String ->
    dependencies.project(if (legacy) mapOf("path" to path, "configuration" to "namedElements") else mapOf("path" to path))
}
/** The archive of a Loom module that is distributed: on an obfuscated target the remapped one. */
extra["productionJar"] = { path: String ->
    project(path).tasks.named(if (legacy) "remapJar" else "jar", AbstractArchiveTask::class)
}
extra["glfw"] = "mc26_2" in targetAdapters // before 26.3 Minecraft opens its window through GLFW, not SDL
/** Adds a target's adapter classes of one kind (`client/java`, `server/common-java`, ...) to a source set. */
val addAdapters = { sources: SourceDirectorySet, kind: String ->
    val winners = mutableMapOf<String, File>()
    val replaced = mutableSetOf<File>()
    for (dir in targetAdapters.map { file("targets/$it/$kind") }.filter { it.isDirectory }) {
        sources.srcDir(dir)
        dir.walkTopDown().filter { it.isFile }.forEach { source ->
            winners.put(source.relativeTo(dir).invariantSeparatorsPath, source)?.let { replaced += it }
        }
    }
    if (replaced.isNotEmpty()) sources.exclude { it.file in replaced }
    Unit
}
extra["addAdapters"] = addAdapters
// The targets with a stable Paper build (plugins/paper/gradle.properties); the others have no Paper JAR in dist/.
val paperTarget = clientTarget in setOf("26.3", "26.2", "26.1.2", "1.21.11", "1.21.10", "1.21.8", "1.21.7", "1.21.6", "1.21.4", "1.21.3", "1.21.1", "1.21")
extra["paperTarget"] = paperTarget
extra["paperMinecraft"] = if (paperTarget) clientTarget else "26.3" // what the Paper module compiles against
extra["targetAdapters"] = targetAdapters
val distribution = layout.projectDirectory.dir(if (port) "$targetBuild/dist" else "dist")
subprojects {
    // MV2.2: Unified Server Fabric joins the 26.4 target; Unified Server Paper: see paperTarget above.
    if (legacy && path == ":libs:protocol") layout.buildDirectory.set(layout.projectDirectory.dir(targetBuild)) // Java 21 bytecode
    if (legacy) plugins.withId("fabric-loom") {
        dependencies.add("mappings", extensions.getByType<net.fabricmc.loom.api.LoomGradleExtensionAPI>().officialMojangMappings())
    }
    if (path in setOf(":client:common", ":client:fabric", ":client:neoforge", ":client:universal", ":server:common",
            ":mods:server", ":server:neoforge", ":server:universal", ":tests:neoforge-gametest", ":tests:settings-neoforge-runtime", ":tests:settings-runtime", ":tests:server-runtime", ":tests:recipe-viewers")) {
        if (port) layout.buildDirectory.set(layout.projectDirectory.dir(targetBuild))
        val suffix = targetSuffix
        extra["targetSuffix"] = targetSuffix
        extra["targetAdapters"] = targetAdapters
        extra["clientMinecraft"] = clientTarget
        // Development only: Fabric API has its client game-test module since 1.21.4; an older target takes that one alone.
        olderGameTests?.let { module ->
            if (path in setOf(":client:fabric", ":tests:settings-runtime", ":tests:server-runtime", ":tests:recipe-viewers"))
                plugins.withId("fabric-loom") { dependencies.add("modImplementation", files(module)) }
        }
        extra["clientApi"] = providers.gradleProperty("fabric_api_version$suffix").get()
        val neoforge = providers.gradleProperty("neoforge_version$suffix").get()
        extra["neoforge"] = neoforge
        // Q-BETA (PO, 2026-12-30): the mod list says so where upstream has no stable NeoForge for this Minecraft release.
        extra["neoforgeNote"] = if (!neoforge.endsWith("-beta")) "" else
            " Compatibility on this Minecraft version is beta: NeoForge has no stable build for it. Tested with NeoForge $neoforge."
        extra["clientMenu"] = providers.gradleProperty("modmenu_version$suffix").get()
        extra["jeiApi"] = providers.gradleProperty("jei_api$suffix").get()
        extra["reiApi"] = providers.gradleProperty("rei_api$suffix").get()
        extra["reiMath"] = providers.gradleProperty("rei_math").get()
        extra["emiVersion"] = providers.gradleProperty("emi_version$suffix").orNull // RV4: only two targets have an official EMI
        // MV2.1 artifact integrity: the acceptance runner passes a read-only copy of the verified distribution JAR,
        // made once per run. Games then load those bytes, never the build output a later build could rewrite.
        extra["frozenClientJar"] = providers.gradleProperty("unified.acceptance.clientJar").orNull
            ?.let { file(it).also { jar -> require(jar.isFile && !jar.canWrite()) { "not a read-only JAR: $jar" } } }
        // MV2.2: the same for the Unified Server Fabric and Paper JARs of the companion cases.
        extra["frozenServerJar"] = providers.gradleProperty("unified.acceptance.serverJar").orNull
            ?.let { file(it).also { jar -> require(jar.isFile && !jar.canWrite()) { "not a read-only JAR: $jar" } } }
        extra["frozenPaperJar"] = providers.gradleProperty("unified.acceptance.paperJar").orNull
            ?.let { file(it).also { jar -> require(jar.isFile && !jar.canWrite()) { "not a read-only JAR: $jar" } } }
    }
}

// Q-REL2: Apache-2.0 for every distributed JAR except those that contain the Paper part (GPL-3.0-only as a whole).
for ((module, license) in listOf(":libs:protocol" to "apache", ":libs:updates" to "apache",
        ":server:common" to "apache", ":client:fabric" to "apache",
        ":mods:server" to "apache", ":plugins:paper" to "gpl")) {
    val texts = layout.projectDirectory.dir("gradle/licensing/$license")
    project(module) { tasks.withType<Jar>().matching { it.name == "jar" }.configureEach { from(texts) } }
}

// ---- Development resource limits ----

// Development resource limits (AGENTS.md "Development resource limits", Product Owner 2026-12-08), enforced for
// every Minecraft instance this build launches: Loom and ModDevGradle game runs in every subproject and the Paper
// processes of :tests:server-runtime. Configured before the subprojects are evaluated, so its actions run
// after each project's own launch preparation (for example the seeds that write options.txt).
//
// - At most TestLimits.MAX_INSTANCES test instances at once on the machine (6 on the validated desktop since AT4.1,
//   Q-AT4-1; 3 elsewhere: tests/packaged/governor.py decides), dedicated and Paper servers included. Inside one build a
//   shared build service runs game tasks one at a time (-Punified.test.maxInstances=2 or 3 allows more). Across
//   builds and launchers, a launch reserves machine-wide slots: under a gate lock it locks slot files in
//   $XDG_RUNTIME_DIR/unified-test-gate-<user>/ (POSIX locks, the same files tests/packaged/mclaunch.py uses; the
//   kernel releases them if the holder dies) and holds them until the game ends, so two builds deciding at the same
//   moment cannot both take the last slot. Marked instances that no slot holder launched (older checkouts, Fabric
//   game tests without the marker) count too. A launch waits while the limit would be exceeded.
// - Every launched JVM carries -Dunified.test.instance=<task>, which is how the gate recognises test processes;
//   Fabric game tests without it are counted too. Only Java processes with a marker are ever counted or touched, so
//   the Product Owner's own instances and Prism Launcher are out of scope by construction.
// - Orphans (a marked Java process re-parented to init or the user's service manager: its launcher is gone) are
//   stopped before a launch: SIGTERM first (the game's shutdown hook runs), then a forced stop after 20 s. A test
//   whose launcher is alive (another build, mclaunch.py, a person's shell) is never an orphan.
// - Client runs get maxFps:30 in their options.txt before launch (not VSync). Only these development game
//   directories are written; production code and personal instances are never changed.
// - Benchmarks only: -Punified.benchmark.fps=N|unlimited, accepted only on the command line (a gradle.properties
//   value fails the build), writes that cap for the run, reserves every slot (nothing else may run during a
//   measurement) and writes maxFps:30 back when the task ends. Ordinary runs always write maxFps:30 first.
// - Automated runs time out (default 30 min, -Punified.test.timeoutMinutes=N); Gradle then stops the game process.
//   Interactive runs (runClient, runServer, runFixtureClient) have no timeout.

/**
 * Serializes game launches inside one build (maxParallelUsages) and holds this build's machine-wide slot locks. One
 * channel per lock file per JVM: POSIX locks belong to the process, so a second channel on a held file would release
 * it when closed. Never sleeps while synchronized (a finishing task must be able to release).
 */
abstract class TestInstanceSlots : BuildService<BuildServiceParameters.None>, AutoCloseable {
    private val owned = HashMap<Int, java.nio.channels.FileChannel>()
    private val byTask = HashMap<String, List<Int>>()
    private val holds = HashMap<String, Process>()

    /**
     * AT4.1: resource admission for a direct Gradle launch (governor.py hold), held until [release]. Skipped when the
     * launch already runs under a reservation (the acceptance runner or mclaunch set UNIFIED_GOVERNOR_RESERVED), so a
     * scenario is never reserved twice. Without python3 the gate alone applies, with a warning.
     */
    fun admit(task: String, script: File, clients: Int, servers: Int, log: Logger) {
        if (!System.getenv("UNIFIED_GOVERNOR_RESERVED").isNullOrBlank() || !script.isFile) return
        val process = try {
            ProcessBuilder("python3", "-I", script.path, "hold", "--owner", task, "--client", "$clients",
                "--server", "$servers", "--root", "${ProcessHandle.current().pid()}")
                .redirectError(ProcessBuilder.Redirect.INHERIT).start()
        } catch (e: java.io.IOException) {
            log.warn("$task: resource governor unavailable (${e.message}); instance gate only")
            return
        }
        val lines = process.inputStream.bufferedReader()
        while (true) {
            val line = lines.readLine()
            when {
                line == null || line.startsWith("BLOCKED_RESOURCES") -> {
                    process.destroy()
                    throw GradleException("$task: BLOCKED_RESOURCES, not admitted by the resource governor; not started" +
                        (line?.let { " (${it.removePrefix("BLOCKED_RESOURCES").trim()})" } ?: ""))
                }
                line.startsWith("WAITING") -> log.lifecycle("$task: WAITING_RESOURCES (${line.removePrefix("WAITING ")})")
                line.startsWith("ADMITTED") -> break
            }
        }
        synchronized(this) { holds.put(task, process)?.destroy() }
    }
    private var gate: java.nio.channels.FileChannel? = null

    /** Waits until [needed] slots are free machine-wide and holds them for [task]. */
    fun acquire(task: String, needed: Int, log: Logger) {
        val deadline = System.nanoTime() + Duration.ofMinutes(60).toNanos()
        var announced = false
        while (true) {
            val occupied = tryReserve(task, needed, log) ?: return
            if (!announced) {
                log.lifecycle("$task: $occupied test instance slot(s) in use (limit ${TestLimits.MAX_INSTANCES}, " +
                    "need $needed); waiting")
                announced = true
            }
            if (System.nanoTime() > deadline) throw GradleException("$task: no test instance slot freed in 60 minutes")
            Thread.sleep(2_000)
        }
    }

    /** Reserves and returns null, or returns the slots in use. */
    @Synchronized
    private fun tryReserve(task: String, needed: Int, log: Logger): Int? {
        val dir = TestLimits.gateDir()
        Files.createDirectories(dir)
        val gateChannel = gate ?: java.nio.channels.FileChannel.open(dir.resolve("gate.lock"),
            java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.WRITE).also { gate = it }
        gateChannel.lock().use {
            TestLimits.stopOrphans(log)
            val free = ArrayList<Pair<Int, java.nio.channels.FileChannel>>()
            val holders = HashSet<Long>()
            for (i in 0 until TestLimits.MAX_INSTANCES) {
                if (i in owned) {
                    holders.add(ProcessHandle.current().pid())
                    continue
                }
                val file = dir.resolve("slot-$i.lock")
                val channel = java.nio.channels.FileChannel.open(file, java.nio.file.StandardOpenOption.CREATE,
                    java.nio.file.StandardOpenOption.READ, java.nio.file.StandardOpenOption.WRITE)
                if (channel.tryLock() != null) {
                    free.add(i to channel)
                } else {
                    channel.close() // this JVM holds no lock on that file, so closing releases nothing
                    Files.readString(file).trim().toLongOrNull()?.let(holders::add)
                }
            }
            val unmanaged = TestLimits.testInstances().count { !TestLimits.managedBy(it, holders) }
            val occupied = TestLimits.MAX_INSTANCES - free.size + unmanaged
            if (occupied + needed > TestLimits.MAX_INSTANCES) {
                free.forEach { it.second.close() }
                return occupied
            }
            val mine = free.take(needed)
            free.drop(needed).forEach { it.second.close() }
            for ((i, channel) in mine) {
                channel.truncate(0)
                channel.write(java.nio.ByteBuffer.wrap("${ProcessHandle.current().pid()}\n".toByteArray()), 0)
                owned[i] = channel
            }
            byTask[task] = mine.map { it.first }
            return null
        }
    }

    @Synchronized
    fun releaseAll() = (byTask.keys + holds.keys).forEach(::release)

    @Synchronized
    fun release(task: String) {
        byTask.remove(task)?.forEach { owned.remove(it)?.close() }
        holds.remove(task)?.let { process ->
            process.outputStream.close() // the holder releases its reservation on end of input
            process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
            process.destroy()
        }
    }

    @Synchronized
    override fun close() {
        owned.values.forEach { it.close() }
        owned.clear()
        holds.values.forEach { it.destroy() }
        holds.clear()
        byTask.clear()
        gate?.close()
        gate = null
    }
}

/** Adds the marker the launch gate recognises. */
class TestInstanceMarker(@get:Input val id: String) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-Dunified.test.instance=$id")
}

/** Process inspection shared by the gate (Linux /proc). */
object TestLimits {
    /**
     * The machine-wide hard ceiling, from the resource governor's host policy (governor.py ceiling, read when the
     * build is configured and carried by each launch action): 6 on the validated desktop (Q-AT4-1, AT4.1), 3 on every
     * other host and whenever the policy cannot be read.
     */
    @Volatile
    var MAX_INSTANCES: Int = 3
    const val MAX_FPS = 30
    const val UNLIMITED_FPS = 260 // the game's "Unlimited" step of framerateLimit (Options: 10..260)
    private val MARKERS = listOf("-Dunified.test.instance=", "-Dfabric.client.gametest")
    private val REAPERS = setOf("systemd", "init")
    private val user = System.getProperty("user.name")

    fun gateDir(): Path = Path.of(System.getenv("XDG_RUNTIME_DIR")?.takeIf { it.isNotBlank() } ?: "/tmp")
        .resolve("unified-test-gate-$user")

    /** This user's running test instances (marked Java processes), never anything of Prism Launcher. */
    fun testInstances(): List<Long> {
        val self = ProcessHandle.current().pid()
        val out = ArrayList<Long>()
        val entries = Path.of("/proc").toFile().listFiles() ?: return out
        for (entry in entries) {
            val pid = entry.name.toLongOrNull() ?: continue
            if (pid == self) continue
            val owner = try { Files.getOwner(entry.toPath()).name } catch (e: Exception) { continue }
            if (owner != user) continue
            val argv = argv(pid) ?: continue
            val cmd = argv.joinToString(" ")
            if (MARKERS.any { it in cmd } && "prismlauncher" !in cmd.lowercase() &&
                argv.firstOrNull()?.substringAfterLast('/') in setOf("java", "javaw")) out.add(pid)
        }
        return out
    }

    /** Re-parented to init or the user's service manager: its launcher is gone. */
    fun isOrphan(pid: Long): Boolean {
        val parent = parentOf(pid) ?: return true
        val comm = try { Files.readString(Path.of("/proc/$parent/comm")).trim() } catch (e: Exception) { return true }
        return comm in REAPERS
    }

    fun stopOrphans(log: Logger) {
        for (pid in testInstances()) {
            if (!isOrphan(pid)) continue
            val handle = ProcessHandle.of(pid).orElse(null) ?: continue
            log.warn("Stopping orphaned test instance $pid (launcher gone)")
            handle.destroy()
            try {
                handle.onExit().get(20, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: java.util.concurrent.TimeoutException) {
                handle.destroyForcibly()
            }
        }
    }

    /** Whether one of pid's ancestors holds a slot (then that slot already counts it). */
    fun managedBy(pid: Long, holders: Set<Long>): Boolean {
        var current: Long? = pid
        var depth = 0
        while (current != null && depth++ < 64) {
            if (current in holders) return true
            current = parentOf(current)
        }
        return false
    }

    fun argv(pid: Long): List<String>? = try {
        String(Files.readAllBytes(Path.of("/proc/$pid/cmdline"))).split('\u0000').filter { it.isNotEmpty() }
    } catch (e: Exception) {
        null
    }

    /** The parent pid from /proc/<pid>/stat (the field after the parenthesised command name). */
    fun parentOf(pid: Long): Long? = try {
        val stat = Files.readString(Path.of("/proc/$pid/stat"))
        stat.substring(stat.lastIndexOf(')') + 2).split(' ')[1].toLong().takeIf { it > 1 }
    } catch (e: Exception) {
        null
    }

    fun writeFps(gameDir: File, fps: Int) {
        gameDir.mkdirs()
        val options = gameDir.resolve("options.txt")
        val kept = if (options.isFile) options.readLines().filterNot { it.startsWith("maxFps:") } else emptyList()
        options.writeText((kept + "maxFps:$fps").joinToString("\n", postfix = "\n"))
    }
}

/**
 * Optional window placement for development clients (AGENTS.md, development resource limits): with
 * -Punified.test.windowOutput=OUTPUT or UNIFIED_TEST_OUTPUT=OUTPUT (e.g. HDMI-A-1, a secondary monitor), a client run
 * starts tests/packaged/kwin_place.py, which moves only that game's windows to OUTPUT through a temporary per-PID KWin
 * script and gives focus back. Without KWin, or with an output the session lacks, it changes nothing. Unset (the
 * default, CI included): no placement.
 */
object WindowPlacement {
    private val placers = java.util.concurrent.ConcurrentHashMap<String, Process>()

    fun start(task: Task, script: File, output: String, gameDir: File) {
        if (output.isBlank() || output == "none" || !script.isFile) return
        try {
            // Ends by itself when the game exits (or none starts); a failed task's game is stopped, so does it.
            val process = ProcessBuilder("python3", "-I", script.path, "--marker=-Dunified.test.instance=${task.path}",
                "--output", output)
                .redirectErrorStream(true)
                .redirectOutput(gameDir.resolve("kwin-place.log"))
                .start()
            placers.put(task.path, process)?.destroy()
            task.logger.lifecycle("${task.path}: game window placed on $output when KWin is available")
        } catch (e: java.io.IOException) {
            task.logger.warn("${task.path}: window placement unavailable (${e.message})")
        }
    }

    /** Ends the placer (it also ends by itself when the game exits); its KWin script is unloaded on SIGTERM too. */
    fun stop(task: Task) {
        placers.remove(task.path)?.let { process ->
            if (process.isAlive) {
                process.destroy()
                process.waitFor(5, java.util.concurrent.TimeUnit.SECONDS)
            }
        }
    }
}

/**
 * Runs just before a game process starts: reserves [needed] machine-wide slots (stopping orphans first) and writes the
 * frame-rate cap ([fps]) into [clientGameDir]/options.txt (null: a server). The run tasks set their working directory
 * only when they execute, so the game directory comes from the run configuration.
 */
class BeforeTestLaunch(
    private val slots: Provider<TestInstanceSlots>,
    private val clientGameDir: Provider<File>,
    private val fps: Int,
    private val needed: Int,
    private val windowOutput: String = "",
    private val placer: File? = null,
    private val governor: File? = null,
    private val ceiling: Int = 3,
    private val alone: Boolean = false,
) : Action<Task> {
    override fun execute(task: Task) {
        TestLimits.MAX_INSTANCES = ceiling // also after a configuration-cache hit, which skips the script
        // Gradle skips the last action of a failed or timed-out game. With one game at a time in this build, whatever
        // it still holds when the next one starts is such a leftover; waiting for it would never end.
        if (alone) slots.get().releaseAll()
        if (Path.of("/proc").toFile().isDirectory) {
            // A benchmark reserves every slot instead; otherwise admission first, then the instance gate.
            if (governor != null && needed < TestLimits.MAX_INSTANCES) {
                val clients = if (clientGameDir.isPresent) 1 else 0
                slots.get().admit(task.path, governor, clients, needed - clients, task.logger)
            }
            slots.get().acquire(task.path, needed, task.logger)
        } else {
            task.logger.warn("${task.path}: no /proc; machine-wide test instance limit not checked")
        }
        clientGameDir.orNull?.let {
            TestLimits.writeFps(it, fps)
            if (fps != TestLimits.MAX_FPS) task.logger.lifecycle("${task.path}: benchmark run, maxFps:$fps for this run")
            if (placer != null) WindowPlacement.start(task, placer, windowOutput, it)
        }
    }
}

/** Releases the task's slots and puts the ordinary cap back after a benchmark override. */
class AfterTestLaunch(
    private val slots: Provider<TestInstanceSlots>,
    private val clientGameDir: Provider<File>,
    private val fps: Int,
) : Action<Task> {
    override fun execute(task: Task) {
        WindowPlacement.stop(task)
        slots.get().release(task.path)
        val gameDir = clientGameDir.orNull
        if (gameDir != null && fps != TestLimits.MAX_FPS) TestLimits.writeFps(gameDir, TestLimits.MAX_FPS)
    }
}

val governorScript = rootProject.file("tests/packaged/governor.py")
TestLimits.MAX_INSTANCES = try {
    providers.exec {
        commandLine("python3", "-I", governorScript.path, "ceiling")
        isIgnoreExitValue = true
    }.standardOutput.asText.map { it.trim().toIntOrNull()?.coerceIn(1, 6) ?: 3 }.get()
} catch (e: Exception) {
    3 // no python3 (Windows hosts, minimal CI images): the conservative ceiling
}
val instanceCeiling = TestLimits.MAX_INSTANCES
val requested = providers.gradleProperty("unified.test.maxInstances").map { it.toInt() }.getOrElse(1)
val slots = gradle.sharedServices.registerIfAbsent("unifiedTestInstances", TestInstanceSlots::class) {
    maxParallelUsages = requested.coerceIn(1, TestLimits.MAX_INSTANCES)
}
if (providers.gradleProperty("unified.test.uncappedFps").isPresent) {
    throw GradleException("unified.test.uncappedFps was replaced by -Punified.benchmark.fps=N|unlimited " +
        "(docs/benchmarks/methodology.md)")
}
// The benchmark override is opt-in per invocation: only a -P on the command line counts.
val benchmarkFps: Int? = providers.gradleProperty("unified.benchmark.fps").orNull?.let { value ->
    if ("unified.benchmark.fps" !in gradle.startParameter.projectProperties) {
        throw GradleException("unified.benchmark.fps must be given on the command line (-P), never in gradle.properties")
    }
    val fps = if (value == "unlimited") TestLimits.UNLIMITED_FPS else value.toIntOrNull()
    if (fps == null || fps !in 10..TestLimits.UNLIMITED_FPS) {
        throw GradleException("unified.benchmark.fps must be 10..260 or 'unlimited', not '$value'")
    }
    fps
}
val gameFps = benchmarkFps ?: TestLimits.MAX_FPS
// Optional, per machine: the monitor development clients open on (see WindowPlacement). Not set by default.
val windowOutput: String = providers.gradleProperty("unified.test.windowOutput")
    .orElse(providers.environmentVariable("UNIFIED_TEST_OUTPUT")).getOrElse("")
val windowPlacer = rootProject.file("tests/packaged/kwin_place.py")
val timeoutMinutes = providers.gradleProperty("unified.test.timeoutMinutes").map { it.toLong() }.getOrElse(30L)
// Started by hand and closed by a person: no timeout. (:tests:settings-neoforge-runtime:runClient is automated.)
val interactive = setOf("runClient", "runServer", "runFixtureClient")

/**
 * A client run's game directory, absent for a server run. Lazy: ModDevGradle sets a run task's gameDirectory after the
 * task is created (and configureEach runs), so it is read only when the task executes.
 */
fun Project.clientGameDir(task: Task): Provider<File> {
    if (task is net.neoforged.moddevgradle.internal.RunGameTask) {
        return if (task.name == "runServer") providers.provider { null } else task.gameDirectory.map { it.asFile }
    }
    val loom = extensions.findByType(net.fabricmc.loom.api.LoomGradleExtensionAPI::class.java)
        ?: return providers.provider { null }
    val run = loom.runConfigs.firstOrNull { "run" + it.name.replaceFirstChar(Char::uppercase) == task.name }
        ?: throw GradleException("${task.path}: no Loom run configuration")
    val dir = if (run.environment == "server") null else file(run.runDir)
    return providers.provider { dir }
}

/**
 * SC9.3.1: one acceptance launch at a time does Gradle work. The runner passes the same lock file to every concurrent
 * launch; each holds it (an exclusive POSIX lock) from the start of task execution until its game task starts, then
 * releases it, so games still run in parallel while no two launches compile, copy or adapt shared outputs at once.
 * After `prepareAcceptanceLaunch` a launch normally finds everything up to date and holds it only briefly.
 */
abstract class AcceptanceBuildLock : BuildService<AcceptanceBuildLock.Params>, AutoCloseable {
    interface Params : BuildServiceParameters {
        val file: RegularFileProperty
    }

    private var channel: java.nio.channels.FileChannel? = null
    private var lock: java.nio.channels.FileLock? = null

    @Synchronized
    fun acquire() {
        if (channel != null) return
        val path = parameters.file.get().asFile.toPath()
        val opened = java.nio.channels.FileChannel.open(path, java.nio.file.StandardOpenOption.CREATE,
            java.nio.file.StandardOpenOption.WRITE)
        channel = opened
        lock = opened.lock()
    }

    @Synchronized
    fun release() {
        lock?.release()
        channel?.close()
        lock = null
    }

    override fun close() = release()
}

val acceptanceBuildLockFile = providers.gradleProperty("unified.acceptance.buildLock").orNull
val acceptanceBuildLock = acceptanceBuildLockFile?.let { lockFile ->
    gradle.sharedServices.registerIfAbsent("acceptanceBuildLock", AcceptanceBuildLock::class) {
        parameters.file.set(file(lockFile))
    }
}
acceptanceBuildLock?.let { service -> gradle.taskGraph.whenReady { service.get().acquire() } }

class ReleaseAcceptanceBuildLock(private val service: Provider<AcceptanceBuildLock>) : Action<Task> {
    override fun execute(task: Task) {
        service.get().release()
    }
}

/**
 * AT4 background execution (docs/architecture/autonomous-acceptance.md, background execution). An automated client
 * must never take the PO's keyboard focus. On Fabric the test-only mod tests/background-window (on the run's
 * classpath, never distributed) creates the window with SDL's NOT_FOCUSABLE flag, which SDL's X11 backend turns into
 * a window the window manager does not activate (Verified on KWin 6.8 under Wayland, through Xwayland, with hardware
 * rendering). The SDL hints stop activation requests too, and no activation token of the launching terminal is passed
 * on. -Punified.test.visible=true (the runner's --visible) is the explicit debugging mode that skips all of this.
 */
val testVisible = providers.gradleProperty("unified.test.visible").map { it.toBoolean() }.getOrElse(false)

/**
 * AT4.1 direct launch: with -Punified.acceptance.captureDir=<dir> (the acceptance runner's capture build), every Loom
 * game-test launch runs the test-only agent tests/launch-capture, which writes the exact command, working directory
 * and environment to <dir>/<task path>.json and stops the JVM before the game starts. No game, slot, admission or
 * window placement happens in that build; the runner later starts the recorded command itself.
 */
val captureDir: String? = providers.gradleProperty("unified.acceptance.captureDir").orNull

/** The agent option for one capture; the agent leaves itself out of the recorded command. */
class LaunchCaptureAgent(@get:Internal val jar: Provider<File>, @get:Input val output: String) :
    CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-javaagent:${jar.get().absolutePath}=$output")
}

/** AT4: test-only mods (the Fast profile's optimization mods), verified by the runner; never distributed. */
val testExtraMods: List<String> = providers.gradleProperty("unified.test.extraMods").orNull
    ?.split(File.pathSeparator)?.filter { it.isNotBlank() } ?: emptyList()

/** The mods of a run's fabric.addMods. Fabric Loader maps remapped mods back only there, not on the class path. */
extra["addedMods"] = { own: List<File> ->
    (own + if (legacy) testExtraMods.map { file(it) } else emptyList()).joinToString(File.pathSeparator) { it.absolutePath }
}

fun Project.backgroundWindow(task: JavaExec) {
    task.environment("SDL_WINDOW_ACTIVATE_WHEN_SHOWN", "0")
    task.environment("SDL_WINDOW_ACTIVATE_WHEN_RAISED", "0")
    task.environment.remove("XDG_ACTIVATION_TOKEN")
    task.environment.remove("DESKTOP_STARTUP_ID")
    val fabric = plugins.hasPlugin("fabric-loom")
    // X11 keeps the window hints on Linux; SDL on Windows and macOS has no such driver and would not start.
    val linux = System.getProperty("os.name").startsWith("Linux")
    if (linux && (fabric || path == ":tests:neoforge-gametest")) { // both test mods carry the same window Mixin
        task.environment("SDL_VIDEO_DRIVER", "x11")
        task.environment("SDL_VIDEO_FORCE_EGL", "1")
    }
    if (fabric) {
        if (legacy && linux) { // its GLFW follows the session type; the activation hints are X11's
            task.environment("XDG_SESSION_TYPE", "x11")
            task.environment.remove("WAYLAND_DISPLAY")
        }
        val jar = rootProject.project(":tests:background-window" + if (rootProject.extra["glfw"] == true) "-glfw" else "").tasks.named<Jar>("jar")
        task.dependsOn(jar)
        task.classpath(jar.flatMap { it.archiveFile })
    }
}

subprojects {
    // Loom's and ModDevGradle's run tasks (both named RunGameTask, both JavaExec).
    tasks.withType<JavaExec>().matching { it.javaClass.name.contains("RunGameTask") }.configureEach {
        usesService(slots)
        if (legacy) javaLauncher.set(project.extensions.getByType<JavaToolchainService>() // the target's own Java
            .launcherFor { languageVersion = JavaLanguageVersion.of(21) })
        jvmArgumentProviders.add(TestInstanceMarker(path))
        // Fabric's client game tests for 1.21.x can lose a wake-up between network threads and then stop the game after
        // 10 seconds; the 26.x versions no longer have that synchronizer. This is Fabric's own switch for it.
        if (legacy) systemProperty("fabric.client.gametest.disableNetworkSynchronizer", "true")
        if (port && name.startsWith("runGameTest")) systemProperty("java.awt.headless", "true")
        // A Paper or Fabric dedicated scenario's client starts a server process: two instances. A benchmark takes
        // every slot.
        val needed = when {
            benchmarkFps != null -> TestLimits.MAX_INSTANCES
            name.startsWith("runGameTestPaper") || name.startsWith("runGameTestFabricDedicated") -> 2
            else -> 1
        }
        val gameDir = project.clientGameDir(this)
        val capture = captureDir != null && project.plugins.hasPlugin("fabric-loom")
        if (capture) {
            val agent = rootProject.project(":tests:launch-capture").tasks.named<Jar>("jar")
            dependsOn(agent)
            jvmArgumentProviders.add(LaunchCaptureAgent(agent.map { it.archiveFile.get().asFile },
                File(captureDir!!, path.removePrefix(":").replace(':', '_') + ".json").absolutePath))
        } else {
            doFirst(BeforeTestLaunch(slots, gameDir, gameFps, needed, windowOutput, windowPlacer, governorScript,
                instanceCeiling, requested <= 1))
        }
        // Added last, so it runs first (doFirst prepends): the build lock is released before waiting for a slot.
        acceptanceBuildLock?.let { service ->
            usesService(service)
            doFirst(ReleaseAcceptanceBuildLock(service))
        }
        if (!capture) doLast(AfterTestLaunch(slots, gameDir, gameFps))
        if (name !in interactive || project.path == ":tests:settings-neoforge-runtime") {
            // Not only when a game directory is known: ModDevGradle sets it after this block runs.
            environment("ALSOFT_DRIVERS", "null")
            if (!testVisible) backgroundWindow(this)
            if (testExtraMods.isNotEmpty() && !legacy && project.plugins.hasPlugin("fabric-loom")) {
                // AT4 optimized environment: the runner's verified copies of tests/acceptance/optimization-mods.json.
                classpath(testExtraMods.map { file(it) })
            }
            timeout = Duration.ofMinutes(timeoutMinutes)
        }
    }
    tasks.matching { it.name == "runPaperBenchmark" }.configureEach {
        usesService(slots)
        val noGameDir = providers.provider<File> { null }
        doFirst(BeforeTestLaunch(slots, noGameDir, gameFps, if (benchmarkFps != null) instanceCeiling else 1,
            ceiling = instanceCeiling, alone = requested <= 1))
        doLast(AfterTestLaunch(slots, noGameDir, gameFps))
    }
}

// ---- Unit-test coverage reports (Q-TR1-4 [Approved 2026-12-23, PO]); docs/development/coverage.md ----

// Gradle's own jacoco plugin on the modules that have unit tests. A report only: no threshold, no verification rule,
// and no build, check or acceptance task depends on it. Game and network scenarios are not measured, so a class only
// they exercise shows 0 %; and it has nothing to do with the (suspended) performance benchmarks.
val coverageModules = listOf(":libs:protocol", ":libs:core", ":libs:updates", ":libs:release",
    ":client:common", ":client:fabric",
    ":mods:server", ":plugins:paper", ":plugins:paper-shulker").filter { !port || !it.startsWith(":plugins:") }
val coverageCsv = coverageModules.associateWith { path ->
    project(path).layout.projectDirectory.file("$targetBuild/reports/coverage/coverage.csv").asFile
}
for ((path, csvFile) in coverageCsv) {
    project(path) {
        apply(plugin = "jacoco")
        extensions.configure<JacocoPluginExtension> {
            toolVersion = providers.gradleProperty("jacoco_version").get()
        }
        tasks.withType<JacocoReport>().configureEach {
            dependsOn(tasks.withType<Test>())
            reports {
                csv.required = true
                csv.outputLocation = csvFile
                xml.required = true
                xml.outputLocation = csvFile.resolveSibling("coverage.xml")
                html.outputLocation = csvFile.resolveSibling("html")
            }
        }
    }
}
val coverageReport by tasks.registering {
    group = "verification"
    description = "Runs the unit tests and writes line and branch coverage reports (no threshold)."
    dependsOn(coverageModules.map { "$it:jacocoTestReport" })
    val reports = coverageCsv
    doLast {
        fun percent(missed: Long, covered: Long) =
            if (missed + covered == 0L) "-" else "%.1f %%".format(java.util.Locale.ROOT, 100.0 * covered / (missed + covered))
        println("%-26s %10s %10s".format("Unit tests only", "Lines", "Branches"))
        for ((path, csv) in reports) {
            if (!csv.isFile) continue // no test ran
            val rows = csv.readLines().drop(1).map { it.split(',') }
            fun sum(column: Int) = rows.sumOf { it[column].toLong() }
            println("%-26s %10s %10s".format(path, percent(sum(7), sum(8)), percent(sum(5), sum(6))))
        }
    }
}

// ---- dist/: the production JARs of every module, collected by the root build ----

/**
 * Resolves exactly one artifact per listed module: its runtime JAR variant (the `jar` task output), without
 * transitive dependencies, so sources, fixtures, tests and third-party libraries never appear. Gradle derives the
 * producing tasks from this configuration, so only the listed modules' JARs are built for it.
 */
fun Configuration.productionJars() {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
    }
}

/** Server-side companions: collected apart, in dist/server/, so they are never mistaken for the client. */
val distServerJars: Configuration by configurations.creating { productionJars() }
/** Targets without a stable Paper build: Unified Server Fabric only. */
val distPortServerJars: Configuration by configurations.creating { productionJars() }

dependencies {
    // Unified Server Fabric and Unified Server Paper; the protocol library travels inside each (no separate download).
    distServerJars(project(":mods:server"))
    distServerJars(project(":plugins:paper"))
    distPortServerJars(project(":mods:server"))
}

// R4: the Forge client and server, dist/forge/. Each is a build of its own (client/forge, server/forge), so ForgeGradle
// never shares a class path with Loom and ModDevGradle; they pack the classes compiled here. -Punified.forge=false
// leaves them out of dist/ and of its contract, for work that does not touch Forge; a release never does.
// The client's Mixins need MixinExtras, which Forge brings since 60 (1.21.10); before that its Forge JAR carries the
// official artifact (approved 2026-12-28, PO), and only there.
val withForge = providers.gradleProperty("unified.forge").orNull != "false" && clientTarget != "1.21.2" // Forge never released for 1.21.2
val forgeMixinExtras = legacy && "mc1_21_9" in targetAdapters
fun forgeJar(module: String, vararg compiled: String) = tasks.registering(Exec::class) {
    description = "Builds the Forge JAR of $module in its own build."
    dependsOn(compiled.map { "$it:classes" })
    dependsOn(":libs:protocol:jar", ":libs:updates:jar", ":server:common:jar") // nested (gradle/forge-nested.gradle)
    val windows = System.getProperty("os.name").startsWith("Windows")
    commandLine((if (windows) listOf("cmd", "/c", "gradlew.bat") else listOf("./gradlew")) +
        listOf("-p", "$module/forge", "-Pmc=$clientTarget", "--quiet", "jar"))
    workingDir = layout.projectDirectory.asFile
}
val forgeClientJar by forgeJar("client", ":client:common", ":libs:protocol", ":libs:updates", ":server:common")
val forgeServerJar by forgeJar("server", ":mods:server", ":libs:protocol", ":libs:updates", ":server:common")
forgeServerJar.configure { mustRunAfter(forgeClientJar) } // both use ForgeGradle's machine-wide cache

/**
 * Copies the JARs unchanged into dist/ (the client), dist/server/ (server companions) and dist/forge/ (both for Forge);
 * Sync removes anything else in them, e.g. JARs of older versions or the former per-mod client JARs.
 */
val collectJars by tasks.registering(Sync::class) {
    group = "build"
    description = "Collects the production JARs into dist/ (Unified Client), dist/server/ (companions) and dist/forge/."
    // R4: one client JAR for Fabric and NeoForge. Not on an obfuscated target: Fabric runs a mod in intermediary names
    // and NeoForge in Mojang's, so each loader has its own JAR, with its suffix.
    if (legacy) from((rootProject.extra["productionJar"] as (String) -> TaskProvider<out AbstractArchiveTask>)(":client:fabric")) {
        rename("""unified-client-(.+)\.jar""", "unified-client-$1-fabric.jar")
    } else from(project(":client:universal").tasks.named("universalJar"))
    from(if (legacy) (rootProject.extra["productionJar"] as (String) -> TaskProvider<out AbstractArchiveTask>)(":mods:server")
            else if (paperTarget) distServerJars else distPortServerJars) {
        into("server")
        // Q-R4S1-2 [Approved 2026-12-14]: fallbacks use unified-server-<version>-<platform>.jar (build outputs keep
        // their module names; only the distributed copies are renamed).
        rename("""unified-server-(fabric|paper)-(.+)\.jar""", "unified-server-$2-$1.jar")
    }
    // R4-S1: the universal Unified Server JAR, next to the loader-specific fallbacks.
    if (!legacy) from(project(":server:universal").tasks.named("universalJar")) {
        into("server")
    }
    if (withForge) {
        dependsOn(forgeClientJar, forgeServerJar)
        for ((module, name) in listOf("client" to "unified-client", "server" to "unified-server")) {
            val product = project(if (module == "client") ":client:universal" else ":server:universal").version
            from(layout.projectDirectory.file("$module/forge/$targetBuild/libs/$name-$product-forge.jar")) { into("forge") }
        }
    }
    // Paper and NeoForge run Mojang's names: their JARs are not remapped.
    if (legacy && paperTarget) from(project(":plugins:paper").tasks.named("jar")) {
        into("server")
        rename("""unified-server-paper-(.+)\.jar""", "unified-server-$1-paper.jar")
    }
    if (legacy) for ((module, name, folder) in listOf(Triple(":client:neoforge", "unified-client", "."), Triple(":server:neoforge", "unified-server", "server")))
        from(project(module).tasks.named("jar")) {
            into(folder)
            rename("""$name-neoforge-(.+)\.jar""", "$name-$1-neoforge.jar")
        }
    into(distribution)
    // Always sync: Gradle's up-to-date check does not notice files added to dist/ by hand, and the copy is small.
    outputs.upToDateWhen { false }
    finalizedBy(verifyDist)
}

// ---- R1a packaging guard: gradle/verification/ArchiveVerifier.java checks dist/ against explicit contracts ----

// The contracts below read the subprojects' source sets, so evaluate them first.
subprojects.forEach { evaluationDependsOn(it.path) }
if (port) apply(from = "targets/adapters.gradle.kts")
if (legacy) {
    // The classes the name table is checked against: Minecraft under Mojang's names, and Fabric API, whose own names
    // are never remapped.
    repositories { maven("https://maven.fabricmc.net/") { name = "Fabric" } }
    val fabricApi = configurations.create("legacyFabricApi")
    dependencies.add(fabricApi.name,
        "net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version$targetSuffix").get()}")
    providers.gradleProperty("client_gametest$targetSuffix").orNull?.let {
        dependencies.add(fabricApi.name, "net.fabricmc.fabric-api:fabric-client-gametest-api-v1:$it")
    }
    extra["legacyClasses"] = files(project(":client:fabric").extensions
        .getByType<net.fabricmc.loom.api.LoomGradleExtensionAPI>().namedMinecraftJars, fabricApi)
    apply(from = "targets/legacy.gradle.kts")
}

fun Project.sourceSets() = extensions.getByType<SourceSetContainer>()

/** A source set's output directories (classes of every language, processed resources). */
fun SourceSet.outputDirs(): List<File> = output.classesDirs.files.toList() + listOfNotNull(output.resourcesDir)

/** Main output of the listed projects: what a production JAR may contain. */
fun mainOutputs(vararg paths: String): FileCollection =
    files(paths.map { project(it).sourceSets()["main"].output })

fun fromArgs(vararg paths: String): List<String> =
    paths.flatMap { project(it).sourceSets()["main"].outputDirs() }.flatMap { listOf("--from", it.path) }

/**
 * Output directories of every non-production source set (tests, game tests, fixtures, benchmarks, probes) and of the
 * runtime-test projects. Not task inputs, so nothing extra is compiled: when they exist, a class from them is reported
 * as development content by name; the guarantee itself is the provenance rule (`--from`).
 */
val developmentOutputArgs: List<String> = subprojects.filter { it.extensions.findByType<SourceSetContainer>() != null }
    .flatMap { p ->
        // :server:neoforge's "shared" set is production content: the menu Mixins of :mods:server.
        p.sourceSets().filter { it.name != "main" && it.name != "shared" || p.path.startsWith(":tests:") }
            // The NeoForge game tests' resources are the other scenario sets' outputs, checked under their own names.
            .flatMap { s -> (if (p.path == ":tests:neoforge-gametest") s.output.classesDirs.files else s.outputDirs()).map { listOf("--forbid-from", "${p.path}:${s.name}=${it.path}") } }
    }.flatten()

/**
 * The production contract of dist/ (R1: one client JAR; the server layout stays transitional until server
 * consolidation and dedicated-server validation, Q-U2/Q-U3).
 */
// Q-REL2 (PO, 2026-12-23; docs/development/licensing.md): each JAR carries its license texts and notice.
val licensing = layout.projectDirectory.dir("gradle/licensing").asFile
fun licenseArgs(kind: String): List<String> = licensing.resolve("$kind/META-INF").listFiles()!!.sorted()
    .flatMap { listOf("--same", "META-INF/${it.name}=${it.path}") } + listOf("--from", licensing.resolve(kind).path)
fun nestedLicense(glob: String) = listOf("--nested-from", "$glob=${licensing.resolve("apache").path}")

// R3: verifyPreview checks the preview client against the client's own contract below; only these arguments differ.
val previewArgs = mutableListOf<String>()
/** MV-Legacy: the contract of the server JARs before remapping (verifyNamedJars). */
val namedArgs = mutableListOf<String>()

val distContract: List<String> = buildList {
    addAll(listOf("--dir", distribution.asFile.path, "--java", "${rootProject.extra["javaRelease"]}"))
    // R4-S1: the universal Unified Server JAR carries the server product version exactly (no loader suffix).
    val universal = "server/unified-server-${project(":mods:server").version}.jar"
    if (legacy) listOf("unified-client-*-fabric.jar", "server/unified-server-*-fabric.jar",
        "unified-client-*-neoforge.jar", "server/unified-server-*-neoforge.jar").plus(if (paperTarget) listOf("server/unified-server-*-paper.jar") else listOf())
        .forEach { addAll(listOf("--expect", it)) }
    else if (!paperTarget) listOf("unified-client-*.jar", "server/unified-server-*-fabric.jar", universal).forEach { addAll(listOf("--expect", it)) }
    else listOf("unified-client-*.jar", "server/unified-server-*-fabric.jar", "server/unified-server-*-paper.jar", universal)
        .forEach { addAll(listOf("--expect", it)) }
    if (withForge) listOf("forge/unified-client-*-forge.jar", "forge/unified-server-*-forge.jar")
        .forEach { addAll(listOf("--expect", it)) }
    addAll(developmentOutputArgs)
    val clientOnly = listOf("--forbid-prefix", "unified/server/", "--forbid", "paper-plugin.yml", "--forbid", "plugin.yml")
    val serverOnly = listOf("--forbid-reference", "net/minecraft/client/", "--forbid-reference", "com/mojang/blaze3d/",
        "--forbid-prefix", "unified/qol/", "--forbid-prefix", "unified/optimizations/", "--forbid-prefix", "unified/settings/")
    val protocolDirs = project(":libs:protocol").sourceSets()["main"].outputDirs()
    // UPD2: the update check, nested the same way. The signing half of the release metadata (:libs:release) is a
    // maintainer tool: neither its classes nor a private key may be in any product, however they got there.
    val updates = listOf("--nested", "unified-updates-*.jar") + project(":libs:updates").sourceSets()["main"].outputDirs()
        .flatMap { listOf("--nested-from", "unified-updates-*.jar=${it.path}") } + nestedLicense("unified-updates-*.jar")
    val noSigning = listOf("PrivateKeys", "ReleaseTool", "Artifacts")
        .flatMap { listOf("--forbid", "unified/release/$it.class", "--forbid-reference", "unified/release/$it") }
    // SC8: the vanilla-only companion core, nested (never flattened) so Fabric keeps one copy with both JARs installed.
    val serverCommonDirs = project(":server:common").sourceSets()["main"].outputDirs()
    val serverCommon = listOf("--nested", "unified-server-common-*.jar") +
        serverCommonDirs.flatMap { listOf("--nested-from", "unified-server-common-*.jar=${it.path}") } +
        nestedLicense("unified-server-common-*.jar")
    // Unified Client: one mod (unified_client), one client entry point (plus the optional modmenu one), QoL and
    // Optimizations Mixin configurations, only the protocol and (SC8) the companion core nested (whose own files come from
    // :libs:protocol and :server:common), no former
    // nested Settings mod and no NeoForge part.
    // Since R2.3 every Unified class is compiled from Java: no class may reference the Kotlin runtime (kotlin/,
    // kotlinx/, including the Lkotlin/Metadata; annotation) and no Kotlin module file is packaged. The Kotlin runtime
    // itself was never allowed. Since R2.4 no descriptor may declare Fabric Language Kotlin or Kotlin for Forge.
    val client = listOf("--jar", if (legacy) "unified-client-*-fabric.jar" else "unified-client-*.jar", "--mod-id", "unified_client",
        "--require", "unified/client/fabric/UnifiedClientFabric.class",
        "--require", "unified/client/ClientBootstrap.class",
        "--require", "qol_unified.mixins.json", "--require", "unified_optimizations.mixins.json",
        "--require", "assets/qol_unified/lang/en_us.json", "--require", "assets/unified_optimizations/lang/en_us.json",
        "--require", "assets/unified_settings/lang/en_us.json",
        // Optional Mod Menu integration (FR1.1): its entry point class is present, Mod Menu is never bundled and no
        // descriptor relationship (depends, recommends, ...) names it.
        "--require", "unified/client/fabric/UnifiedModMenu.class", "--forbid-prefix", "com/terraformersmc/",
        "--forbid-dependency", "modmenu",
        // RV3 and RV4: the optional JEI, REI and EMI adapters are present; no viewer class (nor a library of theirs) is bundled and
        // no descriptor relationship names a viewer.
        // JEI of 1.21.2 to 1.21.10 lacks the search API the adapter implements: built without it.
        if (jeiSearch) "--require" else "--forbid-prefix", "unified/qol/viewer/UnifiedJeiPlugin.class",
        "--require", "unified/qol/viewer/UnifiedReiPlugin.class",
        if (emi) "--require" else "--forbid-prefix", "unified/qol/viewer/UnifiedEmiPlugin.class",
        "--forbid-prefix", "me/shedaniel/", "--forbid-prefix", "dev/architectury/", "--forbid-prefix", "dev/emi/",
        "--forbid-dependency", "jei", "--forbid-dependency", "roughlyenoughitems",
        "--forbid-dependency", "emi",
        // Unified Search (US2): the feature, its three Mixins and the bundled alias catalog; JEI is never bundled.
        "--require", "unified/qol/feature/unifiedsearch/UnifiedSearchFeature.class",
        "--require", "unified/qol/mixin/CreativeSearchMixin.class",
        "--require", "unified/qol/mixin/RecipeBookSearchMixin.class",
        "--require", "unified/qol/mixin/SessionSearchTreesMixin.class",
        "--require", "assets/qol_unified/search/aliases/pt_br.json", "--forbid-prefix", "mezz/",
        "--forbid-prefix", "unified/settings/platform/",
        "--forbid", "META-INF/unified_client.kotlin_module", "--forbid-reference", "kotlin/",
        "--forbid-reference", "kotlinx/", "--forbid-dependency", "fabric-language-kotlin",
        "--forbid-dependency", "kotlinforforge",
        // MV1: Unified Core's shared plain Java (libs/core, Java 21 floor) is compiled into the client, not nested.
        "--require", "unified/qol/core/config/ConfigurationService.class",
        // UPD2: the version rules are in the nested update library, once.
        "--forbid-prefix", "unified/core/version/", "--require", "unified/client/ClientUpdates.class",
        // SA3.1: Inventory Tabs hides a parent's storage slots behind a shown Shulker Box; without this Mixin hidden
        // slots would stay clickable, so its absence must fail packaging.
        "--require", "unified/qol/mixin/SlotHiddenMixin.class",
        "--require", "unified/qol/core/gui/ContainerViews.class",
        // SA3.2: hidden-parent input and packet guards, compact layout accessors, compact sort controls.
        "--require", "unified/qol/mixin/ContainerInputGuardMixin.class",
        "--require", "unified/qol/mixin/ContainerClickPacketGuardMixin.class",
        "--require", "unified/qol/mixin/SlotPositionAccessor.class",
        "--require", "unified/qol/mixin/ContainerViewGeometryAccessor.class",
        "--require", "unified/qol/mixin/ChestScreenRowsAccessor.class",
        // SA3.3: a shown Shulker Box's title replaces the parent's while the view lasts.
        "--require", "unified/qol/mixin/ScreenTitleAccessor.class",
        // ED0–ED2: Enhanced Debug, its version-adapted overlay, displayer, text and F3 + F6 row Mixins, the search accessor and the
        // shared color picker; without the Mixins colors and metrics would silently never draw.
        "--require", "unified/qol/feature/enhanceddebug/EnhancedDebugFeature.class",
        "--require", "unified/qol/mixin/DebugOverlayEraMixin.class",
        "--require", "unified/qol/mixin/DebugTextEraMixin.class",
        // Before 1.21.9 the overlay has no entries and there is no F3 + F6 screen, and a head needs a font of its own.
        *(if ("mc1_21_8" in targetAdapters) arrayOf(
            "--require", "unified/qol/feature/enhanceddebug/DebugLines.class",
            "--require", "unified/qol/feature/chatheads/HeadFont.class",
            "--require", "unified/qol/mixin/FontHeadsMixin.class",
            "--forbid", "unified/qol/mixin/DebugOptionsEntryEraMixin.class")
        else arrayOf(
            "--require", "unified/qol/mixin/DebugDisplayerEraMixin.class",
            "--require", "unified/qol/mixin/DebugOptionsEntryEraMixin.class",
            "--require", "unified/qol/mixin/DebugOptionsScreenAccessor.class")),
        "--require", "unified/qol/core/color/ColorPickerScreen.class",
        // Light1–3: without its two observers the Light Overlay would show changes late.
        "--require", "unified/qol/feature/lightoverlay/LightOverlayFeature.class",
        "--require", "unified/qol/mixin/LightOverlayLevelMixin.class",
        "--require", "unified/qol/mixin/LightOverlayChunkCacheMixin.class",
        // CA1–3: Container Access is one decision class and one Mixin on the player's right-click.
        "--require", "unified/qol/feature/containeraccess/ContainerAccess.class",
        "--require", "unified/qol/mixin/ContainerAccessUseMixin.class",
        // SA3.3: Inventory Sort is suspended (PO, 2026-12-14). No class of it, no class that names it (registration,
        // hooks, Mixins), and no resource with its translations or a Mixin of it may ship; its sources live in the
        // development-only src/suspended set, which the provenance rule also rejects.
        "--forbid-prefix", "unified/qol/feature/inventorysort/",
        "--forbid-reference", "unified/qol/feature/inventorysort/",
        "--forbid-text", "qol_unified.feature.inventory_sort.", "--forbid-text", "inventorysort",
        // SC8: the integrated-server host (IntegratedHost) runs the nested companion core.
        "--require", "unified/qol/core/companion/IntegratedHost.class",
        // SC9.3: the Unified Server settings module and its own translations.
        "--require", "unified/serversettings/UnifiedServerSettingsComponent.class",
        "--require", "assets/unified_client/lang/en_us.json",
        "--require", "assets/unified_client/lang/pt_br.json",
        "--nested", "unified-protocol-*.jar") +
        protocolDirs.flatMap { listOf("--nested-from", "unified-protocol-*.jar=${it.path}") } + serverCommon +
        nestedLicense("unified-protocol-*.jar") + updates + noSigning + licenseArgs("apache") +
        fromArgs(":client:common", ":client:fabric") + clientOnly +
        // R4: features and Settings name no loader; each adapter names its own only.
        listOf("unified/qol/**", "unified/optimizations/**", "unified/serversettings/**", "unified/settings/**",
            "unified/client/*").flatMap { scope -> listOf("net/fabricmc/", "net/neoforged/", "net/minecraftforge/",
            "unified/client/fabric/", "unified/client/neoforge/").flatMap { listOf("--isolate", "$scope=$it") } } +
        listOf("--isolate", "unified/client/fabric/**=net/neoforged/")
    val fabricOnly = listOf("--forbid", "META-INF/neoforge.mods.toml", "--forbid-prefix", "unified/client/neoforge/")
    // R4: the universal client adds the NeoForge adapter, its descriptor and Mixin configuration, and one jar-in-jar
    // list over the same nested libraries.
    val loaders = listOf(
        "--neoforge-mod", "unified.client.neoforge.UnifiedClientNeoForge", "--require", "META-INF/neoforge.mods.toml",
        "--require", "META-INF/jarjar/metadata.json", "--loader-only", "neoforge=unified_client.neoforge.mixins.json",
        "--isolate", "unified/client/neoforge/**=net/fabricmc/",
        "--require", "unified/client/neoforge/viewer/UnifiedReiNeoForge.class",
        "--from", project(":client:universal").layout.buildDirectory.dir("jarjar").get().asFile.path) +
        fromArgs(":client:neoforge")
    // R3 (docs/development/build-profiles.md): the production profile marker, no preview class, class that names one,
    // entrypoint or resource. The provenance rule rejects the preview source set as well.
    val profile = { set: String -> listOf("--same", "assets/unified_client/build-profile.txt="
        + project(if (set == "main") ":client:common" else ":client:fabric")
            .file("src/$set/resources/assets/unified_client/build-profile.txt").path) }
    // MV-Legacy: no class of a remapped JAR may still name Minecraft as Mojang does; Fabric Loader would not find it.
    val remapped = if (legacy) listOf("client/gui/", "client/player/", "core/", "network/", "resources/", "world/")
        .flatMap { listOf("--forbid-reference", "net/minecraft/$it") } else emptyList()
    addAll(client + remapped + (if (legacy) fabricOnly else loaders) + profile("main") + listOf("--forbid-prefix", "unified/qol/preview/",
        "--forbid-reference", "unified/qol/preview/", "--forbid-text", "qol_unified:preview_features",
        "--forbid-text", "+preview", "--forbid", "unified_client.preview.mixins.json",
        "--forbid-prefix", "assets/unified_preview/"))
    val previewSet = project(":client:fabric").sourceSets()["preview"].outputDirs()
    previewArgs.addAll(listOf("--dir", layout.projectDirectory.dir("$targetBuild/preview").asFile.path,
        "--expect", "unified-client-*-preview.jar") +
        developmentOutputArgs.chunked(2).filterNot { it[1].startsWith(":client:fabric:preview=") }.flatten() +
        client.map { if (it == "unified-client-*-fabric.jar") "unified-client-*-preview.jar" else it } + // 1.21.x client's name
        remapped + fabricOnly + profile("preview") + listOf("--require", "unified/qol/preview/PreviewFeatures.class") +
        previewSet.flatMap { listOf("--from", it.path) })
    // Server companions: the Fabric mod nests the protocol and (SC8) the companion core, and requires the SA3 menu lifecycle Mixin
    // (the trial spawner is read through the public TrialSpawnerStateData.pack()); the Paper plugin bundles the
    // protocol unpacked and never the Minecraft-based core. MV2.2: a port has the Fabric companion only.
    addAll(listOf("--jar", "server/unified-server-*-fabric.jar", "--mod-id", "unified_server",
        "--nested", "unified-protocol-*.jar", "--forbid-prefix", "unified/server/paper/", "--forbid", "paper-plugin.yml",
        "--require", "unified_server.mixins.json", "--forbid-prefix", "unified/server/common/") +
        protocolDirs.flatMap { listOf("--nested-from", "unified-protocol-*.jar=${it.path}") } + serverCommon +
        nestedLicense("unified-protocol-*.jar") + updates + noSigning + licenseArgs("apache") +
        fromArgs(":mods:server") + remapped + serverOnly)
    // R4: the Forge JARs. like everywhere else the libraries and the companion core are nested, so that Forge
    // starts with client and server installed (gradle/forge-nested.gradle). Forge has its own descriptor, a pack.mcmeta and Mixin configurations declared in the manifest; only its adapter names Forge.
    if (withForge) {
        fun forgeOutputs(module: String) = listOf("classes/java/main", "resources/main")
            .flatMap { listOf("--from", layout.projectDirectory.file("$module/forge/$targetBuild/$it").asFile.path) }
        val forgeOnly = listOf("--require", "META-INF/mods.toml", "--require", "pack.mcmeta", "--forbid", "fabric.mod.json",
            "--forbid", "META-INF/neoforge.mods.toml", "--forbid", "paper-plugin.yml", "--forbid", "plugin.yml",
            "--forbid-prefix", "META-INF/jars/", "--forbid-reference", "kotlin/") +
            listOf("net/fabricmc/", "net/neoforged/", "org/bukkit/", "io/papermc/").flatMap { listOf("--forbid-reference", it) } +
            listOf("unified/protocol/", "unified/release/", "unified/update/", "unified/core/version/", "unified/server/common/")
                .flatMap { listOf("--forbid-prefix", it) } +
            listOf("--isolate", "unified/server/common/**=net/minecraftforge/", "--require", "META-INF/jarjar/metadata.json",
                "--allow", "META-INF/jarjar/metadata.json") + noSigning + licenseArgs("apache") +
            listOf("protocol" to protocolDirs, "server-common" to serverCommonDirs,
                "updates" to project(":libs:updates").sourceSets()["main"].outputDirs()).flatMap { (name, dirs) ->
                val glob = "unified-$name-*.jar"
                listOf("--nested", glob) + dirs.flatMap { listOf("--nested-from", "$glob=${it.path}") } + nestedLicense(glob)
            }
        // Below Forge 60 exactly MixinExtras' official artifact (client/forge/build.gradle checks its SHA-256).
        val nestsMixinExtras = licensing.resolve("mixinextras").let { extras -> listOf("--nested", "mixinextras-forge-0.5.5.jar",
            "--from", extras.path) + listOf("--same", "META-INF/LICENSE_MixinExtras=${extras.resolve("META-INF/LICENSE_MixinExtras").path}") }
        // RV4: the only recipe viewer with a Forge build in range is JEI for 1.21.1.
        val forgeViewers = listOf("mezz/", "me/shedaniel/", "dev/emi/").flatMap { listOf("--forbid-prefix", it) } +
            (if (clientTarget == "1.21.1") listOf("--require", "unified/qol/viewer/UnifiedJeiPlugin.class",
                "--forbid-prefix", "unified/qol/viewer/UnifiedRei", "--forbid-prefix", "unified/qol/viewer/UnifiedEmi")
            else listOf("--forbid-prefix", "unified/qol/viewer/"))
        addAll(listOf("--jar", "forge/unified-client-*-forge.jar", "--mod-id", "unified_client",
            "--forge-mod", "unified.client.forge.UnifiedClientForge",
            "--require", "assets/unified_client/lang/en_us.json", "--require", "assets/unified_client/lang/pt_br.json",
            "--require", "assets/qol_unified/search/aliases/pt_br.json", "--require", "qol_unified.mixins.json",
            "--require", "unified_optimizations.mixins.json", "--require", "unified_client.forge.mixins.json",
            "--forbid-prefix", "unified/client/fabric/", "--forbid-prefix", "unified/client/neoforge/",
            "--forbid-prefix", "unified/qol/feature/inventorysort/", "--forbid-text", "inventorysort",
            "--forbid-text", "qol_unified.feature.inventory_sort.", "--forbid-prefix", "unified/qol/preview/",
            "--forbid-prefix", "unified/test/") + forgeViewers + profile("main") + forgeOnly + fromArgs(":client:common") + forgeOutputs("client") +
            (if (forgeMixinExtras) nestsMixinExtras else listOf()) +
            listOf("unified/qol/**", "unified/optimizations/**", "unified/serversettings/**", "unified/settings/**",
                "unified/client/*").flatMap { listOf("--isolate", "$it=net/minecraftforge/", "--isolate", "$it=unified/client/forge/") })
        addAll(listOf("--jar", "forge/unified-server-*-forge.jar", "--mod-id", "unified_server",
            "--forge-mod", "unified.server.forge.UnifiedServerForge", "--require", "unified_server.mixins.json",
            "--require", "unified/server/mixin/ServerMenuMixin.class", "--forbid", "unified/server/UnifiedServerFabric.class",
            "--forbid-prefix", "unified/server/neoforge/", "--forbid-prefix", "unified/server/paper/",
            "--forbid-prefix", "unified/client/", "--isolate", "unified/server/mixin/**=net/minecraftforge/") +
            forgeOnly + fromArgs(":mods:server") + forgeOutputs("server") + serverOnly)
    }
    // SA4 (A2, PO 2026-12-19): Paper's internals (Minecraft, CraftBukkit) and the companion core may be referenced only
    // by the Shulker Access adapter, unified/server/paper/shulker/; the API-only Paper classes and the library loader
    // never; the adapter never references a loader or Mixin; the engine in the core never references Paper.
    val paperApiOnly = listOf("unified/server/paper/*", "unified/server/paper/boot/**").flatMap { scope ->
        listOf("net/minecraft/", "com/mojang/", "org/bukkit/craftbukkit/", "unified/server/common/")
            .flatMap { listOf("--isolate", "$scope=$it") }
    }
    val paperAdapter = listOf("net/fabricmc/", "net/neoforged/", "net/minecraftforge/", "org/spongepowered/")
        .flatMap { listOf("--isolate", "unified/server/paper/**=$it") }
    /** The separate Paper JAR, the same contract on every target. */
    fun paperPlugin() {
        // SA4: the fallback also carries the Shulker Access adapter and, flattened, only the engine package of the core.
        addAll(listOf("--jar", "server/unified-server-*-paper.jar", "--paper-main", "unified.server.paper.UnifiedServerPaper",
            "--require", "unified/protocol/server/CompanionEndpoint.class", "--forbid", "fabric.mod.json",
            "--require", "unified/server/paper/shulker/PaperShulkerAccess.class",
            "--require", "unified/server/common/shulker/ShulkerEngine.class",
            "--confine", "unified/server/common/=unified/server/common/shulker/",
            "--forbid", "META-INF/neoforge.mods.toml") + paperAdapter + paperApiOnly +
            listOf("org/bukkit/", "io/papermc/", "net/fabricmc/").flatMap { listOf("--isolate", "unified/server/common/**=$it") } +
            listOf("--require", "unified/update/UpdateChecker.class", "--require", "unified/release/trusted-keys.txt") +
            noSigning + licenseArgs("gpl") +
            fromArgs(":plugins:paper", ":plugins:paper-shulker", ":server:common", ":libs:protocol", ":libs:updates") +
            serverOnly)
    }
    if (legacy) {
        // NeoForge: the same classes under Mojang's names, its adapter, and its own jar-in-jar copies of the libraries.
        val jarJar = listOf("protocol" to protocolDirs, "server-common" to serverCommonDirs,
            "updates" to project(":libs:updates").sourceSets()["main"].outputDirs()).flatMap { (name, dirs) ->
            val glob = "*.unified-$name-*.jar"
            listOf("--nested", glob) + dirs.flatMap { listOf("--nested-from", "$glob=${it.path}") } + nestedLicense(glob)
        }
        val neoforgeOnly = listOf("--require", "META-INF/neoforge.mods.toml", "--require", "META-INF/jarjar/metadata.json",
            "--allow", "META-INF/jarjar/metadata.json", "--forbid", "fabric.mod.json", "--forbid", "META-INF/mods.toml",
            "--forbid-prefix", "META-INF/jars/", "--forbid-reference", "kotlin/", "--forbid-reference", "net/fabricmc/",
            "--forbid-reference", "net/minecraftforge/", "--forbid-reference", "org/bukkit/", "--forbid-reference", "net/minecraft/class_") +
            noSigning + licenseArgs("apache") + jarJar
        addAll(listOf("--jar", "unified-client-*-neoforge.jar", "--mod-id", "unified_client",
            "--neoforge-mod", "unified.client.neoforge.UnifiedClientNeoForge",
            "--require", "assets/unified_client/lang/en_us.json", "--require", "assets/unified_client/lang/pt_br.json",
            "--require", "assets/qol_unified/search/aliases/pt_br.json", "--require", "qol_unified.mixins.json",
            "--require", "unified_optimizations.mixins.json", "--require", "unified_client.neoforge.mixins.json",
            "--forbid-prefix", "unified/client/fabric/", "--forbid-prefix", "unified/client/forge/",
            "--forbid-prefix", "unified/qol/feature/inventorysort/", "--forbid-text", "inventorysort",
            "--forbid-text", "qol_unified.feature.inventory_sort.", "--forbid-prefix", "unified/qol/preview/",
            "--forbid-prefix", "unified/test/",
            // RV4: the same adapters as on Fabric, plus the class REI finds by its annotation; no viewer bundled.
            "--forbid-prefix", "mezz/", "--forbid-prefix", "me/shedaniel/", "--forbid-prefix", "dev/emi/",
            if (jeiSearch) "--require" else "--forbid-prefix", "unified/qol/viewer/UnifiedJeiPlugin.class",
            if (emi) "--require" else "--forbid-prefix", "unified/qol/viewer/UnifiedEmiPlugin.class",
            "--require", "unified/client/neoforge/viewer/UnifiedReiNeoForge.class") + profile("main") + neoforgeOnly + fromArgs(":client:common", ":client:neoforge") +
            listOf("unified/qol/**", "unified/optimizations/**", "unified/serversettings/**", "unified/settings/**",
                "unified/client/*").flatMap { listOf("--isolate", "$it=net/neoforged/", "--isolate", "$it=unified/client/neoforge/") })
        val sharedServer = project(":server:neoforge").sourceSets()["shared"].outputDirs()
        addAll(listOf("--jar", "server/unified-server-*-neoforge.jar", "--mod-id", "unified_server",
            "--neoforge-mod", "unified.server.neoforge.UnifiedServerNeoForge", "--require", "unified_server.mixins.json",
            "--require", "unified/server/mixin/ServerMenuMixin.class", "--forbid", "unified/server/UnifiedServerFabric.class",
            "--forbid-prefix", "unified/server/paper/", "--forbid-prefix", "unified/client/",
            "--isolate", "unified/server/mixin/**=net/neoforged/") + neoforgeOnly + fromArgs(":server:neoforge") +
            sharedServer.flatMap { listOf("--from", it.path) } + serverOnly)
        // The rule against client classes reads Mojang's names, so it runs on the JARs before they are remapped.
        for (jar in listOf("unified-server-fabric-*.jar", "unified-server-common-*.jar")) namedArgs.addAll(listOf("--expect", jar))
        for ((jar, module) in listOf("unified-server-fabric-*.jar" to ":mods:server", "unified-server-common-*.jar" to ":server:common"))
            namedArgs.addAll(listOf("--jar", jar, "--mod-id", if (module == ":mods:server") "unified_server" else "unified_server_common") +
                fromArgs(module) + licenseArgs("apache") + serverOnly)
        if (paperTarget) paperPlugin()
        return@buildList
    }
    // R4-S1: the universal Unified Server JAR (Q-U2, Q-U6): the Fabric companion unchanged (descriptor, classes,
    // nested protocol and companion core) plus the Paper adapter and its library loader; one integrity manifest
    // covering every nested library; the NeoForge adapter over the same libraries; each adapter isolated from the other platform.
    val universalMetadata = project(":server:universal").layout.buildDirectory.dir("universal-metadata").get().asFile
    addAll(listOf("--jar", universal, "--mod-id", "unified_server",
        "--require", "unified/server/UnifiedServerFabric.class", "--require", "fabric.mod.json",
        "--paper-main", "unified.server.paper.UnifiedServerPaper",
        "--paper-loader", "unified.server.paper.boot.UnifiedServerPaperLoader",
        "--require", "META-INF/unified/server-libraries.txt", "--require", "META-INF/unified/server-platforms.properties",
        "--library-manifest", "META-INF/unified/server-libraries.txt",
        "--nested", "unified-protocol-*.jar",
        "--forbid", "plugin.yml", "--forbid", "META-INF/mods.toml",
        "--neoforge-mod", "unified.server.neoforge.UnifiedServerNeoForge", "--require", "META-INF/neoforge.mods.toml",
        "--require", "META-INF/jarjar/metadata.json", "--isolate", "unified/server/neoforge/**=net/fabricmc/",
        "--isolate", "unified/server/neoforge/**=org/bukkit/", "--isolate", "unified/server/neoforge/**=io/papermc/",
        "--isolate", "unified/server/*=net/neoforged/", "--isolate", "unified/server/mixin/**=net/fabricmc/",
        "--isolate", "unified/server/mixin/**=net/neoforged/",
        "--require", "unified_server.mixins.json", "--forbid-prefix", "unified/server/common/",
        "--from", universalMetadata.path,
        "--require", "unified/server/paper/shulker/PaperShulkerAccess.class") + paperAdapter + paperApiOnly +
        listOf("org/bukkit/", "io/papermc/", "unified/server/paper/").flatMap { listOf("--isolate", "unified/server/*=$it") } +
        protocolDirs.flatMap { listOf("--nested-from", "unified-protocol-*.jar=${it.path}") } + serverCommon +
        nestedLicense("unified-protocol-*.jar") + updates + noSigning + licenseArgs("gpl") +
        fromArgs(":mods:server", ":server:neoforge", ":plugins:paper", ":plugins:paper-shulker") + serverOnly)
    if (paperTarget) paperPlugin()
}

val verifierDir = layout.projectDirectory.dir("gradle/verification")
val verifierJava = project(":libs:protocol").extensions.getByType<JavaToolchainService>()
    .launcherFor { languageVersion = JavaLanguageVersion.of(25) }.map { it.executablePath.asFile.path }

/** MV-Legacy: the server JARs under Mojang's names contain no client class; see distContract. */
val namedJars = layout.projectDirectory.dir("$targetBuild/named")
val collectNamedJars = if (!legacy) null else tasks.register<Sync>("collectNamedJars") {
    for (module in listOf(":mods:server", ":server:common")) from(project(module).tasks.named("jar"))
    into(namedJars)
}
val verifyNamedJars = if (collectNamedJars == null) null else tasks.register<Exec>("verifyNamedJars") {
    inputs.dir(verifierDir)
    inputs.files(collectNamedJars)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.file("ArchiveVerifier.java").asFile.path, "--dir", namedJars.asFile.path) + namedArgs)
}

/**
 * Checks what collectJars produced against [distContract]: exactly the expected JARs, every file of each JAR produced
 * by its production source sets (so no test, game-test, fixture, benchmark or probe class or Mixin configuration),
 * descriptors, entry points, Mixin configurations and classes, nested libraries, no platform or Kotlin runtime classes,
 * no duplicate entries, server JARs free of client code. Rules: docs/development/packaging-guard.md.
 */
val verifyDist by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verifies the contents of dist/."
    inputs.files(mainOutputs(":client:common", ":client:fabric", ":mods:server", ":libs:protocol", ":libs:updates", ":server:common"))
    inputs.files(mainOutputs(":client:neoforge", ":server:neoforge"))
    if (verifyNamedJars != null) dependsOn(verifyNamedJars)
    else inputs.files(mainOutputs(":plugins:paper", ":plugins:paper-shulker"))
    inputs.dir(verifierDir)
    inputs.dir(distribution)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.file("ArchiveVerifier.java").asFile.path) + distContract)
    val checkedPath = distribution.asFile.path
    doLast { logger.lifecycle("$checkedPath verified") }
}

/** R3: the preview client, in build/preview/ and never in dist/; nothing in `build` or a release depends on it. */
val verifyPreview by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verifies the preview client in build/preview/."
    dependsOn(":client:fabric:previewJar")
    inputs.dir(verifierDir)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.file("ArchiveVerifier.java").asFile.path) + previewArgs)
}
tasks.register("assemblePreview") {
    group = "build"
    description = "Builds and verifies the preview client (build/preview/)."
    dependsOn(verifyPreview)
}

/**
 * Negative tests of the guard: copies dist/ to a temporary directory, breaks one rule at a time (development class,
 * stray Mixin configuration, duplicate entry, unexpected file, ...) and requires verifyDist's contract to reject each
 * copy; dist/ itself is never touched and the copies are deleted afterwards.
 */
val verifyDistNegative by tasks.registering(Exec::class) {
    group = "verification"
    description = "Checks that the dist/ contract rejects broken copies of the real artifacts."
    dependsOn(verifyDist)
    inputs.dir(verifierDir)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.file("ArchiveVerifierTest.java").asFile.path, if (legacy) "legacy" else if (paperTarget) "dist" else "fabric",
        layout.buildDirectory.dir("tmp/verifyDistNegative").get().asFile.path) + distContract)
}

/** Tests of the build-time name table of the obfuscated targets (gradle/names); every use of the table runs them first. */
val verifyNameTable by tasks.registering(Exec::class) {
    group = "verification"
    description = "Tests the name table that legacy targets apply to the shared sources."
    val dir = layout.projectDirectory.dir("gradle/names")
    val passed = layout.buildDirectory.file("tmp/verifyNameTable.passed").get().asFile
    inputs.dir(dir)
    outputs.file(passed)
    executable = verifierJava.get()
    args(dir.file("NameTableTest.java").asFile.path)
    doLast { passed.writeText("") }
}
tasks.check { dependsOn(verifyNameTable) }

/** BL-SA1: tests of the check below, which every legacy target runs first. */
val verifyRuntimeNamesTest by tasks.registering(Exec::class) {
    group = "verification"
    description = "Tests verifyRuntimeNames."
    val dir = layout.projectDirectory.dir("gradle/names")
    val passed = layout.buildDirectory.file("tmp/verifyRuntimeNamesTest.passed").get().asFile
    inputs.dir(dir)
    outputs.file(passed)
    executable = verifierJava.get()
    args(dir.file("RuntimeNamesTest.java").asFile.path)
    doLast { passed.writeText("") }
}
tasks.check { dependsOn(verifyRuntimeNamesTest) }

if (legacy) {
    val verifyRuntimeNames = tasks.register<Exec>("verifyRuntimeNames") {
        group = "verification"
        description = "Checks the game fields that code looks up by name against the mappings of Minecraft $clientTarget."
        dependsOn(verifyRuntimeNamesTest)
        val tool = layout.projectDirectory.file("gradle/names/RuntimeNames.java").asFile
        val classes = files(listOf(":server:common", ":mods:server", ":client:common", ":client:fabric")
            .map { project(it).sourceSets()["main"].output.classesDirs })
        // The mappings with which Loom gives the JARs Fabric's names.
        val mappings = net.fabricmc.loom.LoomGradleExtension.get(project(":server:common")).mappingConfiguration.tinyMappings.toFile()
        inputs.files(classes, tool, mappings)
        outputs.upToDateWhen { false }
        executable = verifierJava.get()
        args(tool.path, "--mappings", mappings.path)
        argumentProviders.add { classes.files.filter { it.isDirectory }.flatMap { listOf("--classes", it.path) } }
    }
    verifyDist { dependsOn(verifyRuntimeNames) }
}

tasks.build {
    dependsOn(collectJars)
}

tasks.clean {
    delete(distribution)
}

// SC9.3.1 acceptance build isolation. `prepareAcceptanceLaunch` builds everything the named launch tasks depend on,
// once and sequentially, before scenarios run concurrently. (`<task> -x <task>` built nothing: -x also excludes the
// dependencies only that task needs.) With `unified.acceptance.launchOnly`, a launch must find all of that up to
// date: a compile, copy, archive or adapter task that would rewrite shared build outputs fails instead of racing
// another scenario's compile.
val prepareAcceptanceLaunch by tasks.registering {
    description = "Builds the dependencies of the acceptance launch tasks in unified.acceptance.prepareTasks."
    val paths = providers.gradleProperty("unified.acceptance.prepareTasks")
        .map { value -> value.split(',').map(String::trim).filter(String::isNotEmpty) }.orElse(emptyList())
    dependsOn(java.util.concurrent.Callable { paths.get().map { path -> tasks.getByPath(path).taskDependencies } })
}
