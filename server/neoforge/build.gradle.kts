plugins {
    id("net.neoforged.moddev")
}

// Unified Server for NeoForge (docs/architecture/unified-server-companion.md §22.5): the NeoForge adapter
// (unified.server.neoforge) of the companion core in :server:common, and the menu Mixins of :mods:server, which name no
// loader. Java only. Same product version as Unified Server Fabric (mods/server/gradle.properties).
val fabricServer = project(":mods:server")
evaluationDependsOn(fabricServer.path)
version = fabricServer.version
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = "unified-server-neoforge"
}

val nested = listOf(":libs:protocol", ":libs:updates", ":server:common")
nested.forEach { evaluationDependsOn(it) }
val nestedMain = nested.map { project(it).the<SourceSetContainer>()["main"] }

@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit

/** What both loaders' JARs carry from :mods:server: the menu Mixins and their configuration, as the target has them. */
val shared by sourceSets.creating {
    java.srcDir(fabricServer.file("src/main/java"))
    addAdapters(java, "server/java")
    java.include("unified/server/mixin/**")
    resources.srcDir(fabricServer.file("src/main/resources"))
    resources.include("unified_server.mixins.json")
}

// Development-only: the server game tests of :mods:server, the same sources, on NeoForge's game-test server.
sourceSets.main { addAdapters(java, "server/neoforge-java") } // EraCommandPermissions
val gametest by sourceSets.creating {
    java.srcDir(fabricServer.file("src/gametest/java"))
    addAdapters(java, "server/test-java")
    addAdapters(java, "server/neoforge-test-java")
    resources.srcDir(fabricServer.file("src/gametest/resources"))
    resources.exclude("fabric.mod.json")
}

neoForge {
    version = project.extra["neoforge"] as String
    addModdingDependenciesTo(shared)
    addModdingDependenciesTo(gametest)
    mods {
        create("unified_server") {
            sourceSet(sourceSets.main.get())
            sourceSet(shared)
            nestedMain.forEach { sourceSet(it) }
        }
        create("unified_server_gametest") { sourceSet(gametest) }
    }
    runs {
        create("gameTestServer") {
            type = "gameTestServer"
            gameDirectory = layout.buildDirectory.dir("run-gametest-server")
            systemProperty("neoforge.enabledGameTestNamespaces", "unified_server_gametest")
            sourceSet = gametest
            ideName = ""
        }
    }
}

dependencies {
    nestedMain.forEach { set ->
        implementation(set.output)
        "sharedCompileOnly"(set.output)
        "gametestImplementation"(set.output)
    }
    "gametestImplementation"(sourceSets.main.get().output)
    "gametestImplementation"(shared.output)
    // Before 26.1 the companion core's published JAR has Fabric's intermediary names; NeoForge runs Mojang's.
    nested.forEach { path ->
        jarJar(if (path == ":server:common" && rootProject.extra["legacy"] as Boolean)
            project(mapOf("path" to path, "configuration" to "namedElements")) else project(path))
    }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
}
tasks.compileJava { options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror")) }

// The tests run on the Java the target's players have: 21 for 1.21.x, whose NeoForge betas cannot read newer classes.
tasks.withType<JavaExec>().matching { it.name.startsWith("run") }.configureEach {
    javaLauncher = project.extensions.getByType<JavaToolchainService>().launcherFor {
        languageVersion = JavaLanguageVersion.of(rootProject.extra["javaRelease"].toString())
    }
}

// ModDevGradle runs its NeoForm runtime on a Java 21 toolchain by default; Java 25 runs it fine (MDA1a §19.2).
val toolchains = extensions.getByType<JavaToolchainService>()
tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
    javaExecutable = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
tasks.jar {
    from(shared.output)
    from(rootProject.layout.projectDirectory.dir("gradle/licensing/apache"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "neoforge_version" to project.extra["neoforge"] as String,
        "neoforge_note" to project.extra["neoforgeNote"] as String,
        "minecraft_version" to project.extra["clientMinecraft"] as String,
    )
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}
