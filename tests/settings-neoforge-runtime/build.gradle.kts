plugins {
    id("net.neoforged.moddev")
}

// Development-only NeoForge runtime smoke test of the Unified Client Settings system (MDA1c; since R4 the
// complete NeoForge client; never published, no version of its own). It runs next to the unified_client mod two ways:
// `runClient` (ModDevGradle development client) and as a packaged install of the two JARs (tests/packaged/settings.sh).
// See SettingsNeoForgeRuntimeTest for the checks.
version = "0.0.0"

// The client as one mod: its adapter, the common classes and the nested libraries of its JAR.
val background = ":tests:background-window" + if (rootProject.extra["glfw"] == true) "-glfw" else ""
evaluationDependsOn(background)
val backgroundMain = project(background).the<SourceSetContainer>()["main"]
val clientParts = listOf(":client:neoforge", ":client:common", ":libs:protocol", ":libs:updates", ":server:common")
clientParts.forEach { evaluationDependsOn(it) }
val clientVersion = project(":client").property("mod_version${project.extra["targetSuffix"]}") as String
val clientSets = clientParts.map { project(it).the<SourceSetContainer>()["main"] }

neoForge {
    version = project.extra["neoforge"] as String
    mods {
        create("unified_settings_neoforge_test") {
            sourceSet(sourceSets.main.get())
        }
        create("unified_client") { clientSets.forEach { sourceSet(it) } }
    }
    runs {
        create("client") {
            client()
            gameDirectory = file("run")
            systemProperty("unified_client.test.version", clientVersion)
            ideName = ""
        }
    }
}

// AT4: the test window never takes focus; the Fabric tests load the same Mixin as a mod of its own.
val addAdapters: (SourceDirectorySet, String) -> Unit by rootProject.extra
/** A target whose NeoForge creates the window in its own handler has its own form of the Mixin (1.21.4). */
@Suppress("UNCHECKED_CAST")
val ownWindowMixin = (rootProject.extra["targetAdapters"] as List<String>).any {
    rootProject.file("targets/$it/client/neoforge-window-java/unified/test/background/mixin/GlfwWindowMixin.java").exists()
}
sourceSets.main {
    addAdapters(java, "client/neoforge-test-java")
    addAdapters(java, "client/neoforge-window-java")
    resources.srcDir(tasks.register<Sync>("backgroundWindow") {
        from(backgroundMain.output) {
            exclude("fabric.mod.json")
            if (ownWindowMixin) exclude("**/GlfwWindowMixin.class")
        }
        into(layout.buildDirectory.dir("background-window"))
    })
}

dependencies {
    if (ownWindowMixin) compileOnly(backgroundMain.output)
    // Development client: the client's class directories, grouped as one mod above. The packaged test installs the
    // universal Unified Client JAR next to this one instead.
    clientSets.forEach { implementation(it.output) }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

val toolchains = extensions.getByType<JavaToolchainService>()
tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
    javaExecutable = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
}

tasks.processResources {
    val props = mapOf("client_version" to clientVersion)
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
        // The early loading window is not the game's: the focus rule above does not cover it.
        runDir.resolve("config/fml.toml").writeText("earlyWindowControl = false\nversionCheck = false\n")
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
