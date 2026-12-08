// Project Unified: Unified Client, the optional Unified Server companions and their shared protocol
// (docs/architecture/monorepo.md).

import java.nio.file.Files
import java.nio.file.Path
import java.time.Duration

// Loom is declared once here so all modules share one plugin classloader; each module applies it itself.
plugins {
    base
    id("net.fabricmc.fabric-loom") apply false
    id("org.jetbrains.kotlin.jvm") apply false
    id("net.neoforged.moddev") apply false
}

// ---- Development resource limits ----

// Development resource limits (AGENTS.md "Development resource limits", Product Owner 2026-12-08), enforced for
// every Minecraft instance this build launches: Loom and ModDevGradle game runs in every subproject and the Paper
// processes of :tests:server-runtime. Configured before the subprojects are evaluated, so its actions run
// after each project's own launch preparation (for example the seeds that write options.txt).
//
// - At most 3 test instances at once on the machine, dedicated and Paper servers included. Inside one build a
//   shared build service runs game tasks one at a time (-Punified.test.maxInstances=2 or 3 allows more); before each
//   launch, a gate counts this user's running test instances machine-wide and waits while the limit would be
//   exceeded, so separate builds and the packaged tests (tests/packaged/mclaunch.py, same rules) share it.
// - Every launched JVM carries -Dunified.test.instance=<task>, which is how the gate recognises its own processes;
//   Fabric game tests without it (older checkouts) are counted too. Nothing without one of these markers is ever
//   counted or touched, so the Product Owner's own instances and Prism Launcher are out of scope by construction.
// - Orphans (a marked process whose launcher, the Gradle daemon or mclaunch.py, is gone) are stopped before a launch:
//   SIGTERM first (the game's shutdown hook runs), then a forced stop after 20 s.
// - Client runs get maxFps:30 in their options.txt before launch (not VSync). Only these development game
//   directories are written; production code and personal instances are never changed. The one exception, an
//   explicitly authorised graphical performance benchmark, passes -Punified.test.uncappedFps=true.
// - Automated runs time out (default 30 min, -Punified.test.timeoutMinutes=N); Gradle then stops the game process.
//   Interactive runs (runClient, runServer, runFixtureClient) have no timeout.

/** Serializes game launches inside one build (maxParallelUsages). Holds no state. */
abstract class TestInstanceSlots : BuildService<BuildServiceParameters.None>

/** Adds the marker the launch gate recognises. */
class TestInstanceMarker(@get:Input val id: String) : CommandLineArgumentProvider {
    override fun asArguments(): Iterable<String> = listOf("-Dunified.test.instance=$id")
}

/**
 * Runs just before a game process starts: stops orphaned test instances, waits until [needed] more instances keep
 * the machine at 3 or fewer, and caps a client's frame rate in [clientGameDir]/options.txt (null: a server). The run
 * tasks set their working directory only when they execute, so the game directory comes from the run configuration.
 */
class BeforeTestLaunch(
    private val clientGameDir: File?,
    private val capFps: Boolean,
    private val needed: Int,
) : Action<Task> {
    override fun execute(task: Task) {
        val log = task.logger
        if (Path.of("/proc").toFile().isDirectory) {
            stopOrphans(log)
            val deadline = System.nanoTime() + Duration.ofMinutes(60).toNanos()
            var announced = false
            while (true) {
                val running = testInstances().size
                if (running + needed <= MAX_INSTANCES) break
                if (!announced) {
                    log.lifecycle("${task.path}: $running test instance(s) running (limit $MAX_INSTANCES); waiting")
                    announced = true
                }
                if (System.nanoTime() > deadline) {
                    throw GradleException("${task.path}: no test instance slot freed in 60 minutes")
                }
                Thread.sleep(5_000)
            }
        } else {
            log.warn("${task.path}: no /proc; machine-wide test instance limit not checked")
        }
        val gameDir = clientGameDir
        if (gameDir != null && capFps) {
            gameDir.mkdirs()
            val options = gameDir.resolve("options.txt")
            val kept = if (options.isFile) options.readLines().filterNot { it.startsWith("maxFps:") } else emptyList()
            options.writeText((kept + "maxFps:$MAX_FPS").joinToString("\n", postfix = "\n"))
            log.info("${task.path}: frame rate capped at $MAX_FPS FPS in $options")
        }
    }

    private fun stopOrphans(log: Logger) {
        for (pid in testInstances()) {
            val parent = parentOf(pid)
            val launcher = parent?.let { cmdline(it) } ?: ""
            if (LAUNCHERS.any { it in launcher }) continue
            val handle = ProcessHandle.of(pid).orElse(null) ?: continue
            log.warn("Stopping orphaned test instance $pid (launcher ${parent ?: "gone"})")
            handle.destroy()
            try {
                handle.onExit().get(20, java.util.concurrent.TimeUnit.SECONDS)
            } catch (e: java.util.concurrent.TimeoutException) {
                handle.destroyForcibly()
            }
        }
    }

    companion object {
        const val MAX_INSTANCES = 3
        const val MAX_FPS = 30
        private val MARKERS = listOf("-Dunified.test.instance=", "-Dfabric.client.gametest")
        private val LAUNCHERS = listOf("GradleDaemon", "GradleWorkerMain", "mclaunch.py", "-Dunified.test.instance=",
            "-Dfabric.client.gametest")
        private val user = System.getProperty("user.name")

        /** This user's running test instances (marked JVMs), never anything of Prism Launcher. */
        fun testInstances(): List<Long> {
            val self = ProcessHandle.current().pid()
            val out = ArrayList<Long>()
            val entries = Path.of("/proc").toFile().listFiles() ?: return out
            for (entry in entries) {
                val pid = entry.name.toLongOrNull() ?: continue
                if (pid == self) continue
                val owner = try { Files.getOwner(entry.toPath()).name } catch (e: Exception) { continue }
                if (owner != user) continue
                val cmd = cmdline(pid) ?: continue
                if (MARKERS.any { it in cmd } && "prismlauncher" !in cmd.lowercase()) out.add(pid)
            }
            return out
        }

        fun cmdline(pid: Long): String? = try {
            String(Files.readAllBytes(Path.of("/proc/$pid/cmdline"))).replace('\u0000', ' ')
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
    }
}

val requested = providers.gradleProperty("unified.test.maxInstances").map { it.toInt() }.getOrElse(1)
val slots = gradle.sharedServices.registerIfAbsent("unifiedTestInstances", TestInstanceSlots::class) {
    maxParallelUsages = requested.coerceIn(1, BeforeTestLaunch.MAX_INSTANCES)
}
val capFps = !providers.gradleProperty("unified.test.uncappedFps").map { it.toBoolean() }.getOrElse(false)
val timeoutMinutes = providers.gradleProperty("unified.test.timeoutMinutes").map { it.toLong() }.getOrElse(30L)
// Started by hand and closed by a person: no timeout. (:tests:settings-neoforge-runtime:runClient is automated.)
val interactive = setOf("runClient", "runServer", "runFixtureClient")

/** A client run's game directory, or null for a server run. */
fun Project.clientGameDir(task: Task): File? {
    if (task is net.neoforged.moddevgradle.internal.RunGameTask) {
        return if (task.name == "runServer") null else task.gameDirectory.get().asFile
    }
    val loom = extensions.findByType(net.fabricmc.loom.api.LoomGradleExtensionAPI::class.java) ?: return null
    val run = loom.runConfigs.firstOrNull { "run" + it.name.replaceFirstChar(Char::uppercase) == task.name }
        ?: throw GradleException("${task.path}: no Loom run configuration")
    return if (run.environment == "server") null else file(run.runDir)
}

subprojects {
    // Loom's and ModDevGradle's run tasks (both named RunGameTask, both JavaExec).
    tasks.withType<JavaExec>().matching { it.javaClass.name.contains("RunGameTask") }.configureEach {
        usesService(slots)
        jvmArgumentProviders.add(TestInstanceMarker(path))
        // A Paper scenario's client starts a Paper server process: two instances.
        val needed = if (name.startsWith("runGameTestPaper")) 2 else 1
        doFirst(BeforeTestLaunch(project.clientGameDir(this), capFps, needed))
        if (name !in interactive || project.path == ":tests:settings-neoforge-runtime") {
            timeout = Duration.ofMinutes(timeoutMinutes)
        }
    }
    tasks.matching { it.name == "runPaperBenchmark" }.configureEach {
        usesService(slots)
        doFirst(BeforeTestLaunch(null, capFps, 1))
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

val distJars: Configuration by configurations.creating { productionJars() }

/** Server-side companions: collected apart, in dist/server/, so they are never mistaken for the client. */
val distServerJars: Configuration by configurations.creating { productionJars() }

dependencies {
    // Unified Client (R1): the one client JAR. Fabric only for now; the interim NeoForge adapter is not distributed.
    distJars(project(":client:fabric"))
    // Unified Server Fabric and Unified Server Paper; the protocol library travels inside each (no separate download).
    distServerJars(project(":mods:server"))
    distServerJars(project(":plugins:paper"))
}

/**
 * Copies the JARs unchanged into dist/ (the client) and dist/server/ (server companions); Sync removes anything else in
 * both, e.g. JARs of older versions or the former per-mod client JARs.
 */
val collectJars by tasks.registering(Sync::class) {
    group = "build"
    description = "Collects the production JARs into dist/ (Unified Client) and dist/server/ (server companions)."
    from(distJars)
    from(distServerJars) {
        into("server")
    }
    into(layout.projectDirectory.dir("dist"))
    // Always sync: Gradle's up-to-date check does not notice files added to dist/ by hand, and the copy is small.
    outputs.upToDateWhen { false }
    finalizedBy(verifyDist)
}

// ---- R1a packaging guard: gradle/verification/ArchiveVerifier.java checks dist/ against explicit contracts ----

// The contracts below read the subprojects' source sets, so evaluate them first.
subprojects.forEach { evaluationDependsOn(it.path) }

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
        p.sourceSets().filter { it.name != "main" || p.path.startsWith(":tests:") }
            .flatMap { s -> s.outputDirs().map { listOf("--forbid-from", "${p.path}:${s.name}=${it.path}") } }
    }.flatten()

/**
 * The production contract of dist/ (R1: one client JAR; the server layout stays transitional until server
 * consolidation and dedicated-server validation, Q-U2/Q-U3).
 */
val distContract: List<String> = buildList {
    addAll(listOf("--dir", layout.projectDirectory.dir("dist").asFile.path))
    listOf("unified-client-*.jar", "server/unified-server-fabric-*.jar", "server/unified-server-paper-*.jar")
        .forEach { addAll(listOf("--expect", it)) }
    addAll(developmentOutputArgs)
    val clientOnly = listOf("--forbid-prefix", "unified/server/", "--forbid", "paper-plugin.yml", "--forbid", "plugin.yml")
    val serverOnly = listOf("--forbid-reference", "net/minecraft/client/", "--forbid-reference", "com/mojang/blaze3d/",
        "--forbid-prefix", "unified/qol/", "--forbid-prefix", "unified/optimizations/", "--forbid-prefix", "unified/settings/")
    val protocolDirs = project(":libs:protocol").sourceSets()["main"].outputDirs()
    // Unified Client: one mod (unified_client), one entry point, QoL and Optimizations Mixin configurations, only the
    // protocol nested (whose own files come from :libs:protocol), no former nested Settings mod and no NeoForge part.
    // Kotlin-compiled classes are production classes until R2; the Kotlin runtime itself never is.
    addAll(listOf("--jar", "unified-client-*.jar", "--mod-id", "unified_client",
        "--require", "unified/client/fabric/UnifiedClientFabric.class",
        "--require", "unified/client/ClientBootstrap.class",
        "--require", "qol_unified.mixins.json", "--require", "unified_optimizations.mixins.json",
        "--require", "assets/qol_unified/lang/en_us.json", "--require", "assets/unified_optimizations/lang/en_us.json",
        "--require", "assets/unified_settings/lang/en_us.json",
        "--forbid", "META-INF/neoforge.mods.toml", "--forbid-prefix", "unified/client/neoforge/",
        "--forbid-prefix", "unified/settings/platform/",
        "--nested", "unified-protocol-*.jar") +
        protocolDirs.flatMap { listOf("--nested-from", "unified-protocol-*.jar=${it.path}") } +
        fromArgs(":client:fabric") + clientOnly)
    // Server companions: the Fabric mod nests the protocol; the Paper plugin bundles it unpacked.
    addAll(listOf("--jar", "server/unified-server-fabric-*.jar", "--mod-id", "unified_server",
        "--nested", "unified-protocol-*.jar", "--forbid-prefix", "unified/server/paper/", "--forbid", "paper-plugin.yml") +
        protocolDirs.flatMap { listOf("--nested-from", "unified-protocol-*.jar=${it.path}") } +
        fromArgs(":mods:server") + serverOnly)
    addAll(listOf("--jar", "server/unified-server-paper-*.jar", "--paper-main", "unified.server.paper.UnifiedServerPaper",
        "--require", "unified/protocol/server/CompanionEndpoint.class", "--forbid", "fabric.mod.json",
        "--forbid", "META-INF/neoforge.mods.toml") + fromArgs(":plugins:paper", ":libs:protocol") + serverOnly)
}

val verifierDir = layout.projectDirectory.dir("gradle/verification")
val verifierJava = project(":libs:protocol").extensions.getByType<JavaToolchainService>()
    .launcherFor { languageVersion = JavaLanguageVersion.of(25) }.map { it.executablePath.asFile.path }

/**
 * Checks what collectJars produced against [distContract]: exactly the expected JARs, every file of each JAR produced
 * by its production source sets (so no test, game-test, fixture, benchmark or probe class or Mixin configuration),
 * descriptors, entry points, Mixin configurations and classes, nested libraries, no platform or Kotlin runtime classes,
 * no duplicate entries, server JARs free of client code. Rules: docs/development/packaging-guard.md.
 */
val verifyDist by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verifies the contents of dist/."
    inputs.files(mainOutputs(":client:fabric", ":mods:server", ":plugins:paper", ":libs:protocol"))
    inputs.dir(verifierDir)
    inputs.dir(layout.projectDirectory.dir("dist"))
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.file("ArchiveVerifier.java").asFile.path) + distContract)
    doLast { logger.lifecycle("dist/ verified") }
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
    args(listOf(verifierDir.file("ArchiveVerifierTest.java").asFile.path, "dist",
        layout.buildDirectory.dir("tmp/verifyDistNegative").get().asFile.path) + distContract)
}

tasks.build {
    dependsOn(collectJars)
}

tasks.clean {
    delete(layout.projectDirectory.dir("dist"))
}
