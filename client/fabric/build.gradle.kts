import java.util.zip.ZipFile

plugins {
    alias(tools.plugins.loom)
}

// Unified Client for Fabric (R1): the one production client JAR, mod id unified_client. One Loom compilation of
//   - ../common (bootstrap, Settings, QoL, Optimizations and Unified Server settings, loader-independent; compiled
//     again alone there to prove they need no loader),
//   - the Fabric adapter (unified.client.fabric): ClientPlatform and LoaderHooks over Fabric Loader and Fabric API.
// Version and name: ../gradle.properties.
version = property("mod_version${extra["targetSuffix"]}") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

// MV2.2: version-specific adapter classes (same names, one directory per Minecraft target) isolate the API
// differences between 26.3 and 26.4; feature logic stays in the shared sources (docs/architecture/multi-version-client.md).
@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main {
    addAdapters(java, "client/java")
    addAdapters(java, "client/fabric-java")
    addAdapters(java, "client/common-java")
    java.srcDir("../common/src/main/java")
    resources.srcDir("../common/src/main/resources")
    // MV1: Unified Core's plain Java (feature lifecycle, configuration, Optimizations config, Sound Control rules,
    // versions), compiled into the client like the common sources. :libs:core builds the same sources at the Java 21
    // floor, so they stay usable by the 1.21.x targets.
    java.srcDir("../../libs/core/src/main/java")
    resources.srcDir("../../libs/core/src/main/resources")
    // The version rules come with the nested :libs:updates, which the server companions share.
    java.exclude("unified/core/version/**")
    resources.exclude("unified/core/version/**")
}

// Development-only source sets; never in the distributable JAR (the jar task packages only main, and verifyDist
// rejects any file that main did not produce).
// QoL fixture mod: sample features and the QoL client game tests.
// SA3.3: suspended features (Inventory Sort, PO 2026-12-14) keep their sources, specification and tests here, compiled
// only into the development fixture mod and the unit tests; the production source set never sees them, so verifyDist's
// provenance rule rejects any of their classes in a distributed JAR.
val suspendedJava = file("src/suspended/java")
// R3: features approved for preview builds only (docs/development/build-profiles.md). previewJar adds this set to the
// production JAR; main cannot see it and the production JAR never contains it.
val preview: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}
val devFixtures: SourceSet by sourceSets.creating {
    java.srcDir(rootProject.file("tests/acceptance/java"))
    java.srcDir(suspendedJava)
    resources.srcDir("src/suspended/resources")
    addAdapters(java, "client/test-java")
    addAdapters(java, "client/dev-java") // the development fixtures' version-specific Mixins
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output + preview.output
}
// CH2 control: the reference mod without Unified Client, even during packaged acceptance.
val chatReference: SourceSet by sourceSets.creating {
    java.srcDir(rootProject.file("tests/acceptance/java"))
    addAdapters(java, "client/test-java")
    // Compile only: a version's test adapters may name the client's input types (before 1.21.9).
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath - sourceSets.main.get().output
}
// Optimizations client game tests.
val gametest: SourceSet by sourceSets.creating {
    java.srcDir(rootProject.file("tests/acceptance/java"))
    addAdapters(java, "client/test-java")
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}
// DNS probe for the fastipping game test: a counting java.net resolver provider. The JDK loads resolver providers
// through the system class loader, so it goes on the boot class path of that run only.
val dnsprobe: SourceSet by sourceSets.creating
val dnsprobeJar by tasks.registering(Jar::class) { // the same as a Java agent, for the NeoForge and Forge runs
    archiveFileName = "dnsprobe.jar"
    destinationDirectory = layout.buildDirectory.dir("test-libs")
    manifest.attributes("Premain-Class" to "unified.optimizations.dnsprobe.CountingDns")
    from(dnsprobe.output)
}
sourceSets.test { addAdapters(java, "client/test-java"); addAdapters(java, "client/unit-java"); java.srcDir("../common/src/mixinTest/java"); java.srcDir(suspendedJava); resources.srcDir("src/suspended/resources") }

val productionJar = rootProject.extra["productionJar"] as (String) -> TaskProvider<out AbstractArchiveTask>
// MV2.1 acceptance runs the production archive alongside the development test mod; since MV2.2 on every target, so
// acceptance games always load the runner's frozen copy of the verified JAR.
val legacy = rootProject.extra["legacy"] as Boolean
val packagedAcceptance = providers.environmentVariable("UNIFIED_ACCEPTANCE_PROFILE").isPresent
if (packagedAcceptance) {
    val frozen = extra["frozenClientJar"] as File?
    for (fixture in listOf(devFixtures, gametest)) {
        fixture.runtimeClasspath = (fixture.runtimeClasspath - sourceSets.main.get().output) +
            // A remapped JAR is not a class path entry here: Fabric Loader maps it back for fabric.addMods (see below).
            (if (legacy) files() else if (frozen != null) files(frozen) else files(productionJar(":client:fabric")))
    }
    if (frozen == null) tasks.matching { it.name.startsWith("runGameTest") }.configureEach { dependsOn(productionJar(":client:fabric")) }
}

// Mod Menu (FR1.1): compile-only for the optional integration (UnifiedModMenu); never bundled or declared as a
// dependency. Its JAR reaches a game only through modMenuRuntime, copied for the gameTestModmenu run below, so every
// other run (and every packaged test) starts Unified without Mod Menu.
repositories {
    // Exclusive: com.terraformersmc is looked up only here, never on Maven Central (whose rate limits, HTTP 429, would
    // otherwise fail the build), and this repository serves nothing else.
    exclusiveContent {
        forRepository {
            maven("https://maven.terraformersmc.com/releases/") { name = "TerraformersMC" }
        }
        filter { includeGroup("com.terraformersmc") }
    }
    // RV3 (Q-RV1 [Approved 2026-12-22]): the recipe viewers' public APIs, compile-only, each from its publisher's own
    // repository and nothing else from there.
    exclusiveContent {
        forRepository { maven("https://maven.blamejared.com/") { name = "BlameJared" } }
        filter { includeGroup("mezz.jei") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.shedaniel.me/") { name = "shedaniel" } }
        filter { includeGroup("me.shedaniel"); includeGroup("me.shedaniel.cloth") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.terraformersmc.com/") { name = "EMI" } }
        filter { includeGroup("dev.emi") }
    }
}
val modMenuRuntime: Configuration by configurations.creating {
    isTransitive = false // Mod Menu nests its own Fabric API modules and Text Placeholder API
}
val modMenuVersion = project.extra["clientMenu"] as String
val modMenuRuntimeDir = layout.buildDirectory.dir("modmenu-runtime")
val modMenuGameDir = layout.projectDirectory.dir("build/run-gametest-modmenu")
val prepareModMenuRuntime by tasks.registering(Sync::class) {
    from(modMenuRuntime)
    into(modMenuRuntimeDir)
    // The test game must not reach the network: Mod Menu's update checker is turned off before it starts.
    val modMenuConfig = modMenuGameDir.file("config/modmenu.json").asFile
    doLast {
        modMenuConfig.parentFile.mkdirs()
        modMenuConfig.writeText("{\n  \"update_checker\": false\n}\n")
    }
}

val addedMods = rootProject.extra["addedMods"] as (List<File>) -> String
/** The mods a run adds; on an obfuscated target the packaged client is one of them. */
fun testMods(vararg mods: File): String {
    val client = if (!legacy || !packagedAcceptance) emptyList()
        else listOf(extra["frozenClientJar"] as File? ?: productionJar(":client:fabric").get().archiveFile.get().asFile)
    return addedMods(client + mods)
}

fun net.fabricmc.loom.configuration.ide.RunConfigSettings.acceptanceDirectory(defaultDir: String) {
    val acceptanceProfile = providers.environmentVariable("UNIFIED_ACCEPTANCE_PROFILE").orNull
    runDir(acceptanceProfile ?: defaultDir)
    if (acceptanceProfile != null) {
        property("unified.acceptance.case", providers.environmentVariable("UNIFIED_ACCEPTANCE_CASE").get())
        property("org.lwjgl.openal.libname", providers.environmentVariable("UNIFIED_ACCEPTANCE_OPENAL").get())
    }
}

loom {
    mods {
        if (!packagedAcceptance) register("unified_client") {
            sourceSet(sourceSets.main.get())
        }
        register("ch2_control") {
            sourceSet(chatReference)
        }
        register("qol_unified_dev") {
            sourceSet(devFixtures)
            sourceSet(preview)
        }
        register("unified_optimizations_gametest") {
            sourceSet(gametest)
        }
    }
    runs {
        register("gameTestChatheadsControl") {
            client()
            source(chatReference)
            acceptanceDirectory("build/run-gametest-chatheads-control")
            property("fabric.client.gametest")
            property("fabric.client.gametest.modid", "ch2_control")
            ideConfigGenerated(false)
        }
        // Manual QA with sample features, in a disposable game directory.
        register("fixtureClient") {
            client()
            name("Fixture Client")
            source(devFixtures)
            runDir("run-fixtures")
        }
        // QoL client game tests. "main" seeds a fresh configuration; "restart" reuses it.
        for ((scenario, dir) in listOf(
                "main" to "build/run-gametest",
                "restart" to "build/run-gametest",
                "newer" to "build/run-gametest-newer",
                "corrupt" to "build/run-gametest-corrupt",
                "foodhud" to "build/run-gametest-foodhud",
                "effecthud" to "build/run-gametest-effecthud",
                "armorhud" to "build/run-gametest-armorhud",
                "itemtooltip" to "build/run-gametest-itemtooltip",
                "chatheads" to "build/run-gametest-chatheads",
                "chatheadscoexist" to "build/run-gametest-chatheads-coexist",
                "chatheadssaved" to "build/run-gametest-chatheads-coexist",
                "chatheadsrestore" to "build/run-gametest-chatheads-coexist",
                "keyboardmap" to "build/run-gametest-keyboardmap",
                "targetinfo" to "build/run-gametest-targetinfo",
                "soundcontrol" to "build/run-gametest-soundcontrol",
                "soundcontrolrestart" to "build/run-gametest-soundcontrol",
                "shulkerpreview" to "build/run-gametest-shulkerpreview",
                "settings" to "build/run-gametest-settings",
                "settingsrestart" to "build/run-gametest-settings",
                "zoom" to "build/run-gametest-zoom",
                "containeraccess" to "build/run-gametest-containeraccess",
                "lightoverlay" to "build/run-gametest-lightoverlay",
                "mousetweaks" to "build/run-gametest-mousetweaks",
                "inventorysort" to "build/run-gametest-inventorysort",
                "inventorysearch" to "build/run-gametest-inventorysearch",
                "inventorytabs" to "build/run-gametest-inventorytabs",
                // SA3.3: the same tabs with the real InventoryProfilesNext, loaded only through the runner's verified
                // compatibility mods (tests/acceptance/compatibility-mods.json).
                "inventorytabsipn" to "build/run-gametest-inventorytabs-ipn",
                "enhancedstats" to "build/run-gametest-enhancedstats",
                "enhanceddebug" to "build/run-gametest-enhanceddebug",
                "enhanceddebugrestart" to "build/run-gametest-enhanceddebug",
                "unifiedsearch" to "build/run-gametest-unifiedsearch",
                // Creates the benchmark world fixture (docs/benchmarks/methodology.md); not a test of Unified.
                "benchfixture" to "build/run-gametest-benchfixture",
                // Focused Settings timings for benchmarks/bench.py features (R2.3); not a pass/fail test of behavior.
                "settingsbench" to "build/run-gametest-settingsbench")) {
            register("gameTest" + scenario.replaceFirstChar { it.uppercase() }) {
                client()
                name("Game Test ($scenario)")
                source(devFixtures)
                acceptanceDirectory(dir)
                property("fabric.client.gametest")
                property("fabric.client.gametest.modid", "qol_unified_dev")
                property("qol_unified.dev.scenario", scenario)
                ideConfigGenerated(false)
            }
        }
        if (legacy) configureEach {
            if (name != "gameTestChatheadsControl") testMods().takeIf { it.isNotEmpty() }?.let { property("fabric.addMods", it) }
        }
        // Unified with Mod Menu (FR1.1): the only run that loads Mod Menu, added from build/modmenu-runtime.
        register("gameTestModmenu") {
            client()
            name("Game Test (modmenu)")
            source(devFixtures)
            acceptanceDirectory("build/run-gametest-modmenu")
            property("fabric.client.gametest")
            property("fabric.client.gametest.modid", "qol_unified_dev")
            property("qol_unified.dev.scenario", "modmenu")
            property("fabric.addMods", testMods(modMenuRuntimeDir.get().file("modmenu-$modMenuVersion.jar").asFile))
            ideConfigGenerated(false)
        }
        // Optimizations client game tests, each in its own disposable game directory.
        // AT3: "multiplayer" joins Fabric's in-process dedicated server; it runs only in a PO-authorized EULA fixture.
        for (scenario in listOf("fastipping", "fastquit", "multiplayer")) {
            register("gameTest" + scenario.replaceFirstChar { it.uppercase() }) {
                client()
                name("Game Test ($scenario)")
                source(gametest)
                acceptanceDirectory("build/run-gametest-$scenario")
                property("fabric.client.gametest")
                property("fabric.client.gametest.modid", "unified_optimizations_gametest")
                property("unified_optimizations.test.scenario", scenario)
                if (scenario == "fastipping" || scenario == "multiplayer") {
                    vmArg("-Xbootclasspath/a:" + layout.buildDirectory.dir("classes/java/dnsprobe").get().asFile.absolutePath +
                        File.pathSeparator + dnsprobe.output.resourcesDir!!.absolutePath)
                }
                ideConfigGenerated(false)
            }
        }
        // Optional comparison runs, each only when a downloaded JAR is passed; nothing is added to the build.
        // -PappleSkinJar=<path> (FH-AC-15), -PjadeJar=<path> (TI-AC-16), -PchatHeadsJar=<path> (CH-AC-15, CH-AC-17),
        // -PcontrollingJars=<Controlling jar><path separator><Searchables jar> (keyboard_map with Controlling).
        // Each entry: Gradle property, run name, scenario, game directory (unchanged from the former QoL build).
        val optional = listOf(
            listOf("appleSkinJar", "gameTestAppleskin", "appleskin", "build/run-gametest-appleskin"),
            listOf("controllingJars", "gameTestKeyboardmapControlling", "keyboardmap",
                "build/run-gametest-keyboardmap-controlling"),
            listOf("jadeJar", "gameTestTargetinfoJade", "targetinfo_jade", "build/run-gametest-targetinfo-jade"),
            listOf("chatHeadsJar", "gameTestChatheadsReference", "chatheads_reference",
                "build/run-gametest-chatheads-reference"))
        for ((property, task, scenario, dir) in optional) {
            providers.gradleProperty(property).orNull?.let { jars ->
                register(task) {
                    client()
                    name("Game Test ($task)")
                    source(devFixtures)
                    runDir(dir)
                    property("fabric.client.gametest")
                    property("fabric.client.gametest.modid", "qol_unified_dev")
                    property("qol_unified.dev.scenario", scenario)
                    property("fabric.addMods", testMods(*jars.split(File.pathSeparator).map { file(it) }.toTypedArray()))
                    ideConfigGenerated(false)
                }
            }
        }
    }
}

@Suppress("UNCHECKED_CAST")
val mod = rootProject.extra["modConfiguration"] as (String) -> String
@Suppress("UNCHECKED_CAST")
val minecraftProject = rootProject.extra["minecraftProject"] as (String) -> Dependency
dependencies {
    minecraft("com.mojang:minecraft:${project.extra["clientMinecraft"] as String}")
    add(mod("implementation"), "net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    add(mod("implementation"), "net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}")

    // Unified Protocol (Library): plain Java, nested (jar-in-jar); Fabric loads one copy for the client and Unified
    // Server Fabric when both are installed (docs/architecture/unified-server-companion.md). Used only when a server
    // answers (Target Info).
    implementation(project(":libs:protocol"))
    include(project(":libs:protocol"))
    // Unified Updates (Library), UPD2: signed manifest verification and the opt-in check; nested like the protocol.
    implementation(project(":libs:updates"))
    include(project(":libs:updates"))
    // Unified Server Common (SC8): the companion core the integrated-server host runs (IntegratedHost), the same nested
    // library Unified Server Fabric carries; Fabric loads one copy when both are installed.
    implementation(minecraftProject(":server:common"))
    include(project(":server:common"))

    // Optional Mod Menu integration: compile-only (see modMenuRuntime above).
    add(mod("compileOnly"), "com.terraformersmc:modmenu:$modMenuVersion")
    modMenuRuntime("com.terraformersmc:modmenu:$modMenuVersion")
    // Optional JEI and REI integrations (RV3): the published API artifacts alone, so the adapters cannot reach viewer
    // internals; never bundled, never declared as a dependency.
    // JEI publishes its API under Mojang's names; REI's needs remapping where Minecraft is obfuscated.
    for ((configuration, api) in listOf("compileOnly" to "jeiApi", mod("compileOnly") to "reiApi")) {
        (add(configuration, project.extra[api] as String) as ModuleDependency).isTransitive = false
    }
    (project.extra["emiVersion"] as String?)?.let { add(mod("compileOnly"), "dev.emi:emi-fabric:$it:api") }

    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    // Keep log files written during tests out of the project directory.
    val testRunDir = layout.buildDirectory.dir("test-run")
    workingDir(testRunDir)
    doFirst { testRunDir.get().asFile.mkdirs() }
    systemProperty("unified.mixinConfigs", "qol_unified.mixins.json,unified_optimizations.mixins.json")
    // ComponentBoundariesTest reads the client sources (import direction between packages).
    systemProperty("unified.clientDir", rootProject.projectDir.resolve("client").path)
    inputs.dir("../common/src/main").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("../../libs/core/src/main").withPathSensitivity(PathSensitivity.RELATIVE)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
}

// Deterministic archive (R1a §6): fixed timestamps and order; a duplicate entry fails the build.
tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
tasks.jar {
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

// R3: the preview build is the production JAR, unchanged, plus the preview source set: its features, its Mixin
// configuration when it has one, the profile marker, a "+preview" version and its entrypoint. There is no property to
// forget: `jar`, dist/ and everything distributed are always the production build.
val previewMetadata by tasks.registering {
    val production = productionJar(":client:fabric").flatMap { it.archiveFile } // not processResources: packaging adds the nested "jars"
    val mixins = file("src/preview/resources/unified_client.preview.mixins.json")
    val output = layout.buildDirectory.file("preview-metadata/fabric.mod.json")
    val version = project.version.toString()
    inputs.file(production)
    inputs.files(mixins)
    inputs.property("version", version)
    outputs.file(output)
    doLast {
        fun String.once(old: String, new: String): String {
            check(split(old).size == 2) { "fabric.mod.json: expected exactly one $old" }
            return replace(old, new)
        }
        var json = ZipFile(production.get().asFile).use { jar ->
            jar.getInputStream(jar.getEntry("fabric.mod.json")).readBytes().decodeToString()
        }
        json = json.once("\"version\":\"$version\"", "\"version\":\"$version+preview\"")
            .once("\"name\":\"Unified\"", "\"name\":\"Unified (Preview)\"")
            .once("\"entrypoints\":{",
                "\"entrypoints\":{\"qol_unified:preview_features\":[\"unified.qol.preview.PreviewFeatures\"],")
        if (mixins.isFile) json = json.once("\"mixins\":[", "\"mixins\":[\"unified_client.preview.mixins.json\",")
        output.get().asFile.writeText(json)
    }
}
val previewJar by tasks.registering(Zip::class) {
    group = "build"
    description = "Builds the preview client: the production JAR plus the preview-only source set."
    archiveBaseName = base.archivesName
    archiveVersion = project.version.toString()
    archiveClassifier = "preview"
    archiveExtension = "jar"
    destinationDirectory = rootProject.layout.projectDirectory.dir(
        layout.buildDirectory.get().asFile.relativeTo(projectDir).path + "/preview")
    from(zipTree(productionJar(":client:fabric").flatMap { it.archiveFile })) {
        exclude("fabric.mod.json", "assets/unified_client/build-profile.txt")
    }
    from(preview.output)
    from(previewMetadata)
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "minecraft_version" to project.extra["clientMinecraft"] as String,
        "loader_version" to providers.gradleProperty("loader_version").get(),
    )
    // MV2.3: no JEI with the search API the plugin implements runs on 26.1 and 26.1.1 (gradle.properties), so it is not
    // registered there: JEI would fail to load the class.
    // JEI of 1.21.2 to 1.21.10 offers neither a name for a storage nor its own storage to wrap: not registered either.
    val jei = rootProject.extra["jeiSearch"] as Boolean &&
        (rootProject.extra["legacy"] as Boolean || "mc26_1_0" !in rootProject.extra["targetAdapters"] as List<*>)
    inputs.properties(props)
    val emi = project.extra["emiVersion"] != null // RV4: no official EMI elsewhere
    inputs.property("jei", jei)
    inputs.property("emi", emi)
    filesMatching("fabric.mod.json") {
        expand(props)
        if (!jei) filter { line -> if ("\"jei_mod_plugin\"" in line) null else line }
        if (!emi) filter { line -> if ("\"emi\": [" in line) null else line }
    }
}

// The test enchantment's loot condition, in the format of the target's own data packs (vanilla smite.json).
tasks.named<ProcessResources>(devFixtures.processResourcesTaskName) {
    val adapters = rootProject.extra["targetAdapters"] as List<*>
    val renames = buildMap {
        if ("mc26_2" in adapters) put("\"type\": \"minecraft:entity_properties\"", "\"condition\": \"minecraft:entity_properties\"")
        if ("mc26_1" in adapters) put("\"minecraft:entity_type\":", "\"type\":")
    }
    inputs.property("renames", renames)
    filesMatching("data/**/enchantment/*.json") {
        if (renames.isNotEmpty()) filter { line -> renames.entries.fold(line) { l, (old, new) -> l.replace(old, new) } }
    }
}

// Keep the development source sets compiling in CI without packaging them.
tasks.check {
    dependsOn(preview.classesTaskName, devFixtures.classesTaskName, gametest.classesTaskName, dnsprobe.classesTaskName, chatReference.classesTaskName)
}
// A "restart" scenario reuses the directory its seed scenario wrote, so it never runs before that scenario when both
// are requested, whatever the concurrency settings (the launch gate serialises them but does not order them).
for ((restart, seed) in listOf("Restart" to "Main", "Soundcontrolrestart" to "Soundcontrol",
        "Settingsrestart" to "Settings")) {
    tasks.matching { it.name == "runGameTest$restart" }.configureEach { mustRunAfter("runGameTest$seed") }
}
tasks.matching { it.name == "runGameTestModmenu" }.configureEach {
    dependsOn(prepareModMenuRuntime)
}
tasks.matching { it.name == "runGameTestFastipping" || it.name == "runGameTestMultiplayer" }.configureEach {
    dependsOn(dnsprobe.classesTaskName)
}
