plugins {
    id("net.neoforged.moddev")
}

// Development-only NeoForge runtime smoke test for Unified Settings (MDA1c; never published, no version of its own).
// The test mod nests the real unified-settings-neoforge JAR with jarJar, as a NeoForge Unified mod will, and is run
// two ways: `runClient` (ModDevGradle development client) and as a packaged install
// (tests/packaged/settings.sh). See SettingsNeoForgeRuntimeTest for the checks.
version = "0.0.0"

repositories {
    maven("https://thedarkcolour.github.io/KotlinForForge/") {
        name = "KotlinForForge"
        content { includeGroup("thedarkcolour") }
    }
}

evaluationDependsOn(":libs:settings:neoforge")
evaluationDependsOn(":libs:settings:common")
val settingsVersion = project(":libs:settings").property("mod_version") as String
val settingsMain = project(":libs:settings:neoforge").the<SourceSetContainer>()["main"]
val commonMain = project(":libs:settings:common").the<SourceSetContainer>()["main"]

neoForge {
    version = providers.gradleProperty("neoforge_version").get()
    mods {
        create("unified_settings_neoforge_test") {
            sourceSet(sourceSets.main.get())
        }
        // The library as one mod in the development client: its adapter and the common classes it packages.
        create("unified_settings") {
            sourceSet(settingsMain)
            sourceSet(commonMain)
        }
    }
    runs {
        create("client") {
            client()
            gameDirectory = file("run")
            systemProperty("unified_settings.test.libraryVersion", settingsVersion)
            // Kotlin for Forge 6.5.0 declares `logoFile`; NeoForge shows a warning screen for it in development only.
            systemProperty("neoforge.warnings.logofile.hide", "true")
            ideName = ""
        }
    }
}

dependencies {
    implementation("thedarkcolour:kotlinforforge-neoforge:${providers.gradleProperty("kotlinforforge_version").get()}")
    // Development client: the library's class directories, grouped as one mod above. The packaged test mod nests
    // the built JAR instead.
    implementation(settingsMain.output)
    implementation(commonMain.output)
    // Nested as a NeoForge Unified mod will nest it; NeoForge's JarJar picks one copy (the newest) per game.
    jarJar(project(":libs:settings:neoforge"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

val toolchains = extensions.getByType<JavaToolchainService>()
tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
    javaExecutable = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
}

tasks.processResources {
    val props = mapOf("settings_version" to settingsVersion)
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

// The development client starts from a seed: the accessibility onboarding is skipped and config/unified_settings
// holds an existing configuration (written in today's format) that the test must read and keep.
tasks.matching { it.name == "runClient" }.configureEach {
    val runDir = layout.projectDirectory.dir("run").asFile
    val seed = """
        {
          "schemaVersion": 1,
          "opening_behavior": "last_feature",
          "last_module": "unified_settings_neoforge_test",
          "last_feature": "alpha",
          "experimental_features_enabled": true,
          "x_future_key": "kept"
        }
    """.trimIndent() + "\n"
    doFirst {
        runDir.resolve("config/unified_settings").mkdirs()
        runDir.resolve("options.txt").writeText("onboardAccessibility:false\n")
        runDir.resolve("config/unified_settings/config.json").writeText(seed)
        runDir.resolve("unified_settings_neoforge_test-report.txt").delete()
    }
    // The game exits normally either way; the report decides.
    doLast {
        val report = runDir.resolve("unified_settings_neoforge_test-report.txt")
        val lines = if (report.isFile) report.readLines() else emptyList()
        check("verdict=PASS" in lines && "shutdown=clean" in lines) {
            "Unified Settings NeoForge runtime test failed: " + (lines.firstOrNull { it.startsWith("failures=") }
                ?: "no report at $report")
        }
    }
}
