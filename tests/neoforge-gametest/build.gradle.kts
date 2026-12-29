plugins {
    id("net.neoforged.moddev")
}

// Development-only client game tests of Unified Client on NeoForge (R4; never published, no version of its own). The
// scenarios are the ones :client:fabric runs: the same compiled classes, not a copy. What drives them is Fabric API's
// client game-test module, whose classes and Mixins touch Minecraft only; this project loads them on NeoForge and
// replaces the few Fabric calls they make (src/main/java/net/fabricmc: a facade of my own over NeoForge).
version = "0.0.0"

val clientProjects = listOf(":client:neoforge", ":client:common", ":libs:protocol", ":libs:updates", ":server:common")
(clientProjects + ":client:fabric" + ":tests:settings-runtime" + ":tests:recipe-viewers").forEach { evaluationDependsOn(it) }
fun sources(path: String, set: String = "main") = project(path).the<SourceSetContainer>()[set]
val clientSets = clientProjects.map { sources(it) }
val scenarios = listOf("devFixtures", "gametest", "preview").map { sources(":client:fabric", it) } +
    sources(":tests:settings-runtime") + sources(":tests:recipe-viewers")

val dnsProbe = sources(":client:fabric", "dnsprobe")

val backgroundMain = project(":tests:background-window" + if (rootProject.extra["glfw"] == true) "-glfw" else "")
    .the<SourceSetContainer>()["main"]
val gametestApi: Configuration by configurations.creating
repositories {
    exclusiveContent {
        forRepository { maven("https://maven.fabricmc.net/") { name = "Fabric" } }
        filter { includeGroupByRegex("net\\.fabricmc.*") }
    }
    exclusiveContent { // RV4: the annotation REI finds its plugins by on NeoForge
        forRepository { maven("https://maven.shedaniel.me/") { name = "shedaniel" } }
        filter { includeGroup("me.shedaniel") }
    }
}
dependencies {
    // The version Unified's Fabric build already uses; its other modules are not loaded.
    gametestApi("net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}")
    clientSets.forEach { implementation(it.output) }
    scenarios.forEach { compileOnly(it.output) }
    compileOnly((project.extra["reiApi"] as String).replace("-api:", "-api-neoforge:")) { isTransitive = false }
}
// Before 26.1 the published module names Minecraft in Fabric's intermediary; Loom's copy for :client:fabric has Mojang's
// names, its Mixin targets included, and NeoForge and Forge run those.
val gametestJar = (if (rootProject.extra["legacy"] == true) sources(":client:fabric", "devFixtures").compileClasspath
    else gametestApi.incoming.files).filter { it.name.startsWith("fabric-client-gametest-api-v1") }
dependencies {
    compileOnly(gametestJar)
    compileOnly(backgroundMain.output)
}

/**
 * Fabric's module for 1.21.4 and earlier finds its Mixin targets through a reference map in Fabric's intermediary names.
 * Fabric Loader translates those names when a development game starts; NeoForge does not, so they are translated here,
 * with the mappings Loom already made for :client:fabric.
 */
val gametestNames: Map<String, String> by lazy {
    val loom = project(":client:fabric").extensions.getByType<net.fabricmc.loom.api.LoomGradleExtensionAPI>()
        as net.fabricmc.loom.LoomGradleExtension
    loom.mappingConfiguration.tinyMappings.toFile().useLines { lines ->
        lines.map { it.split('\t').filter { part -> part.isNotEmpty() } }.filter { it.size >= 4 }
            .filter { it[0] == "c" || it[0] == "m" || it[0] == "f" }.map { it[it.size - 2] to it.last() }.toMap()
    }
}
val intermediary = Regex("""net/minecraft/class_\d+(\$(class_)?\d+)*|(method|field)_\d+""")

val contents by tasks.registering(Sync::class) {
    inputs.property("adaptation", 3) // raise when a filter below changes: Gradle does not track filters
    // Only there: the actions that translate cannot be stored in the configuration cache, which 1.21.x does not use.
    val translate = rootProject.extra["legacy"] == true
    into(layout.buildDirectory.dir("contents"))
    from({ gametestJar.map { zipTree(it) } }) {
        exclude("fabric.mod.json", "META-INF/**")
        // Fabric's own start-up registrations; GameTests does them with NeoForge's events.
        exclude("net/fabricmc/fabric/impl/client/gametest/FabricClientGameTestImpl.class")
        // NeoForge's KeyMapping already has the public getKey() that the module's accessor adds: same body.
        filesMatching("fabric-client-gametest-api-v1.mixins.json") {
            filter { it.replace("\"requireAnnotations\": true", "\"requireAnnotations\": false") }
        }
        if (translate) filesMatching("*refmap.json") {
            filter { line -> intermediary.replace(line) { gametestNames[it.value] ?: it.value } }
        }
    }
    for (set in scenarios) from(set.output) { exclude("fabric.mod.json") }
    from(backgroundMain.output) {
        exclude("fabric.mod.json")
        // A target whose NeoForge creates the window in its own handler has its own form of the Mixin (1.21.4).
        @Suppress("UNCHECKED_CAST")
        if ((rootProject.extra["targetAdapters"] as List<String>).any {
                rootProject.file("targets/$it/client/neoforge-window-java/unified/test/background/mixin/GlfwWindowMixin.java").exists()
            }) exclude("**/GlfwWindowMixin.class")
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE // tests/acceptance/java is compiled into several scenario sets
    // Loom leaves the intermediary name of a member that a Mixin of that module only reaches through its target.
    val module = layout.buildDirectory.dir("contents/net/fabricmc")
    if (translate) doLast {
        module.get().asFile.walkTopDown().filter { it.extension == "class" }.forEach { file ->
            val writer = org.objectweb.asm.ClassWriter(0)
            org.objectweb.asm.ClassReader(file.readBytes()).accept(org.objectweb.asm.commons.ClassRemapper(writer,
                object : org.objectweb.asm.commons.Remapper(org.objectweb.asm.Opcodes.ASM9) {
                    override fun mapMethodName(owner: String, name: String, descriptor: String) = gametestNames[name] ?: name
                    override fun mapFieldName(owner: String, name: String, descriptor: String) = gametestNames[name] ?: name
                }), 0)
            file.writeBytes(writer.toByteArray())
        }
    }
}
@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main {
    resources.srcDir(contents)
    addAdapters(java, "client/neoforge-gametest") // GameTestSync
    addAdapters(java, "client/neoforge-window-java") // the background-window Mixin where NeoForge has its own handler
}

/** Scenario name, entry class, the property that names the scenario (as in client/fabric/build.gradle.kts). */
val core = "unified.qol.dev.CoreGameTest"
val runsOf = listOf("main", "restart", "newer", "corrupt", "foodhud", "effecthud", "armorhud", "itemtooltip",
    "chatheads", "keyboardmap", "targetinfo", "soundcontrol", "soundcontrolrestart", "shulkerpreview", "settings",
    "settingsrestart", "zoom", "containeraccess", "lightoverlay", "mousetweaks", "inventorysort", "inventorysearch",
    "inventorytabs", "enhancedstats", "enhanceddebug", "enhanceddebugrestart", "unifiedsearch",
    "companiontcp")
    .associateWith { core to "qol_unified.dev.scenario" } +
    listOf("fastipping", "fastquit").associateWith {
        "unified.optimizations.gametest.OptimizationsGameTest" to "unified_optimizations.test.scenario" } +
    // RV4: the recipe viewer scenario; -Punified.viewers=<none|jei|rei|emi> names the viewer (see below).
    mapOf("viewers" to ("unified.viewers.ViewersGameTest" to "unified.viewers.run"))
val restarts = mapOf("restart" to "main", "soundcontrolrestart" to "soundcontrol", "settingsrestart" to "settings",
    "enhanceddebugrestart" to "enhanceddebug")

/**
 * RV4: the recipe viewer of this run, from the pinned and verified test mods (tests/acceptance/compatibility-mods.json,
 * group <viewer>-neoforge); tests/acceptance/compat_mods.py fetches and checks them.
 */
val viewerGroup = providers.gradleProperty("unified.viewers").orElse("none").get()
val viewerEvidence: File = layout.buildDirectory.dir("viewer-evidence/$viewerGroup").get().asFile

neoForge {
    version = project.extra["neoforge"] as String
    mods {
        create("unified_client") { clientSets.forEach { sourceSet(it) } }
        create("unified_neoforge_gametest") { sourceSet(sourceSets.main.get()) }
    }
    runs {
        for ((scenario, entry) in runsOf) {
            create("gameTest" + scenario.replaceFirstChar { it.uppercase() }) {
                client()
                gameDirectory = file("${layout.buildDirectory.get().asFile.path}/run-gametest-" + (restarts[scenario] ?: scenario))
                systemProperty("fabric.client.gametest", "true")
                // NeoForge's development-only GPU checks: vanilla itself keeps a default skin's texture view across a
                // resource reload (PlayerSkinRenderCache), which they reject. Fabric and players' games have no such
                // check, and the heads still draw correctly there (Settings screenshot 21f).
                for (name in listOf("Gl", "Blaze3D", "RenderPearl")) { // up to 26.2, 26.3, since 26.4
                    systemProperty("neoforge.disable${name}Validation", "true")
                }
                systemProperty("unified.test.entry", entry.first)
                systemProperty(entry.second, scenario)
                if (scenario == "viewers") {
                    systemProperty("unified.acceptance.case", if (viewerGroup == "none") "RV3-NONE" else "RV4-" + viewerGroup.uppercase())
                    environment("UNIFIED_ACCEPTANCE_PROFILE", viewerEvidence.path) // verdict.txt
                }
                // A game that crashed ends; NeoForge would open an error window on the desktop and wait for a click.
                environment("CI", "true")
                // Named here, so the configuration cache follows it (tests/packaged/dedicated.py picks a free port).
                providers.environmentVariable("UNIFIED_TEST_SERVER_PORT").orNull
                    ?.let { environment("UNIFIED_TEST_SERVER_PORT", it) }
                // Fast IP Ping counts reverse lookups with a resolver on the boot class path, as on Fabric.
                if (scenario == "fastipping") {
                    jvmArgument("-Xbootclasspath/a:" + (dnsProbe.output.classesDirs.files + dnsProbe.output.resourcesDir!!)
                        .joinToString(File.pathSeparator))
                }
                ideName = ""
            }
        }
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}
tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
}
val toolchains = extensions.getByType<JavaToolchainService>()
tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
    javaExecutable = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
}

// NeoForge 21.0 nests MixinExtras 0.3.5, which skips @WrapMethod without a word: Fabric's test module needs it. Tests
// only: a JAR in mods/ nests 0.4.1, and NeoForge loads the newest copy. Unified's own Mixins use nothing newer than
// 0.3.5, and the packaged start runs with what NeoForge brings.
if (providers.gradleProperty("unified.mc").orNull == "1.21") {
    val mixinExtras = configurations.create("newerMixinExtras") { isTransitive = false }
    dependencies { mixinExtras("io.github.llamalad7:mixinextras-neoforge:0.4.1") }
    val holder = tasks.register<Jar>("mixinExtrasHolder") {
        archiveFileName = "mixinextras-holder.jar"
        destinationDirectory = layout.buildDirectory.dir("holder")
        manifest.attributes("FMLModType" to "GAMELIBRARY", "Automatic-Module-Name" to "unified.test.holder")
        from(mixinExtras) { into("META-INF/jarjar") }
        from(resources.text.fromString("""{"jars": [{"identifier": {"group": "io.github.llamalad7", "artifact": "mixinextras-neoforge"},
            "version": {"range": "[0.4.1,)", "artifactVersion": "0.4.1"},
            "path": "META-INF/jarjar/mixinextras-neoforge-0.4.1.jar", "isObfuscated": false}]}""")) {
            into("META-INF/jarjar")
            rename { "metadata.json" }
        }
    }
    tasks.withType<net.neoforged.moddevgradle.internal.RunGameTask>().configureEach {
        val jar = holder.flatMap { it.archiveFile }
        inputs.file(jar)
        val mods = gameDirectory.map { it.dir("mods").asFile }
        doFirst { jar.get().asFile.copyTo(mods.get().resolve("mixinextras-holder.jar"), overwrite = true) }
    }
}

// No early loading window: it is not the game's own window, so the test window rules (focus, placement) and the
// game-test Mixins do not cover it. No version check: a test run needs no network.
tasks.matching { it.name == "runGameTestViewers" }.configureEach {
    val evidence = viewerEvidence
    doFirst {
        evidence.deleteRecursively() // each run writes its own verdict
        evidence.mkdirs()
    }
}
tasks.withType<net.neoforged.moddevgradle.internal.RunGameTask>().configureEach {
    dependsOn(dnsProbe.output)
    // The Java the target's players have, as for the server game tests: NeoForge 21.0 cannot read Java 25's classes.
    javaLauncher = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(rootProject.extra["javaRelease"].toString()) }
    val config = gameDirectory.map { it.file("config/fml.toml").asFile }
    doFirst {
        config.get().apply { parentFile.mkdirs() }.writeText("earlyWindowControl = false\nversionCheck = false\n")
    }
}
tasks.matching { it.name == "runGameTestViewers" }.configureEach {
    val mods = layout.buildDirectory.dir("run-gametest-viewers/mods").get().asFile
    val configs = mods.resolveSibling("config")
    val script = rootProject.file("tests/acceptance/compat_mods.py").path
    val command = listOf("python3", "-I", script, viewerGroup + "-neoforge", project.extra["clientMinecraft"] as String, mods.path)
    val group = viewerGroup
    doFirst {
        // The scenario chooses Unified's method in REI; a run must not start with the choice of the one before. This runs
        // before the action above, which writes fml.toml.
        configs.deleteRecursively()
        configs.mkdirs()
        // NeoForge 26.x puts a screen before the title for REI's @OnlyIn. Only here: a warning about Unified alone still
        // stops every other scenario.
        configs.resolve("neoforge-client.toml").writeText("showLoadWarnings = false\n")
        mods.deleteRecursively()
        mods.mkdirs()
        if (group != "none") {
            check(ProcessBuilder(command).inheritIO().start().waitFor() == 0) { "no verified $group for this target" }
        }
    }
}
