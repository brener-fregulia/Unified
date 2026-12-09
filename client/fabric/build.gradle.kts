plugins {
    id("net.fabricmc.fabric-loom")
    // Every Unified source is Java since R2.3; the Kotlin plugin and configuration stay until R2.4 removes them.
    id("org.jetbrains.kotlin.jvm")
}

// Unified Client for Fabric (R1): the one production client JAR, mod id unified_client. One Loom compilation of
//   - ../common (bootstrap and Settings, loader-independent; compiled again alone there to prove it needs no loader),
//   - the Fabric adapter (unified.client.fabric),
//   - Unified: QoL (unified.qol) and Unified: Optimizations (unified.optimizations), which still call Fabric API
//     directly and move to ../common when R4 puts their hooks behind ClientPlatform.
// Version and name: ../gradle.properties.
version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

sourceSets.main {
    java.srcDir("../common/src/main/java")
    resources.srcDir("../common/src/main/resources")
}

// Development-only source sets; never in the distributable JAR (the jar task packages only main, and verifyDist
// rejects any file that main did not produce).
// QoL fixture mod: sample features and the QoL client game tests.
val devFixtures: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}
// Optimizations client game tests.
val gametest: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}
// DNS probe for the fastipping game test: a counting java.net resolver provider. The JDK loads resolver providers
// through the system class loader, so it goes on the boot class path of that run only.
val dnsprobe: SourceSet by sourceSets.creating

loom {
    mods {
        register("unified_client") {
            sourceSet(sourceSets.main.get())
        }
        register("qol_unified_dev") {
            sourceSet(devFixtures)
        }
        register("unified_optimizations_gametest") {
            sourceSet(gametest)
        }
    }
    runs {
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
                "chatheads" to "build/run-gametest-chatheads",
                "keyboardmap" to "build/run-gametest-keyboardmap",
                "targetinfo" to "build/run-gametest-targetinfo",
                "soundcontrol" to "build/run-gametest-soundcontrol",
                "soundcontrolrestart" to "build/run-gametest-soundcontrol",
                "shulkerpreview" to "build/run-gametest-shulkerpreview",
                "settings" to "build/run-gametest-settings",
                "settingsrestart" to "build/run-gametest-settings",
                "zoom" to "build/run-gametest-zoom",
                "mousetweaks" to "build/run-gametest-mousetweaks",
                "inventorysearch" to "build/run-gametest-inventorysearch",
                "inventorytabs" to "build/run-gametest-inventorytabs",
                "enhancedstats" to "build/run-gametest-enhancedstats",
                // Creates the benchmark world fixture (docs/benchmarks/methodology.md); not a test of Unified.
                "benchfixture" to "build/run-gametest-benchfixture",
                // Focused Settings timings for benchmarks/bench.py features (R2.3); not a pass/fail test of behavior.
                "settingsbench" to "build/run-gametest-settingsbench")) {
            register("gameTest" + scenario.replaceFirstChar { it.uppercase() }) {
                client()
                name("Game Test ($scenario)")
                source(devFixtures)
                runDir(dir)
                property("fabric.client.gametest")
                property("fabric.client.gametest.modid", "qol_unified_dev")
                property("qol_unified.dev.scenario", scenario)
                ideConfigGenerated(false)
            }
        }
        // Optimizations client game tests, each in its own disposable game directory.
        for (scenario in listOf("fastipping", "fastquit")) {
            register("gameTest" + scenario.replaceFirstChar { it.uppercase() }) {
                client()
                name("Game Test ($scenario)")
                source(gametest)
                runDir("build/run-gametest-$scenario")
                property("fabric.client.gametest")
                property("fabric.client.gametest.modid", "unified_optimizations_gametest")
                property("unified_optimizations.test.scenario", scenario)
                if (scenario == "fastipping") {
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
                    property("fabric.addMods", jars.split(File.pathSeparator).joinToString(File.pathSeparator) {
                        file(it).absolutePath
                    })
                    ideConfigGenerated(false)
                }
            }
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")

    // Fabric Language Kotlin, a separate mod the player installs, is still declared (fabric.mod.json) although no
    // Unified class references Kotlin since R2.3; never bundled into this JAR. R2.4 removes the dependency.
    implementation("net.fabricmc:fabric-language-kotlin:${providers.gradleProperty("fabric_kotlin_version").get()}")

    // Unified Protocol (Library): plain Java, nested (jar-in-jar); Fabric loads one copy for the client and Unified
    // Server Fabric when both are installed (docs/architecture/unified-server-companion.md). Used only when a server
    // answers (Target Info).
    implementation(project(":libs:protocol"))
    include(project(":libs:protocol"))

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
    // ComponentBoundariesTest reads the client sources (import direction between packages).
    systemProperty("unified.clientDir", rootProject.projectDir.resolve("client").path)
    inputs.dir("../common/src/main").withPathSensitivity(PathSensitivity.RELATIVE)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir("../common/src/main/kotlin") }
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25
        moduleName = "unified_client"
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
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

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "minecraft_version" to providers.gradleProperty("minecraft_version").get(),
        "loader_version" to providers.gradleProperty("loader_version").get(),
        "fabric_kotlin_version" to providers.gradleProperty("fabric_kotlin_version").get(),
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") {
        expand(props)
    }
}

// Keep the development source sets compiling in CI without packaging them.
tasks.check {
    dependsOn(devFixtures.classesTaskName, gametest.classesTaskName, dnsprobe.classesTaskName)
}
// A "restart" scenario reuses the directory its seed scenario wrote, so it never runs before that scenario when both
// are requested, whatever the concurrency settings (the launch gate serialises them but does not order them).
for ((restart, seed) in listOf("Restart" to "Main", "Soundcontrolrestart" to "Soundcontrol",
        "Settingsrestart" to "Settings")) {
    tasks.matching { it.name == "runGameTest$restart" }.configureEach { mustRunAfter("runGameTest$seed") }
}
tasks.matching { it.name == "runGameTestFastipping" }.configureEach {
    dependsOn(dnsprobe.classesTaskName)
}
