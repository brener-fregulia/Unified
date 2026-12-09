plugins {
    id("net.neoforged.moddev")
}

// Unified Client for NeoForge, interim (R1-R3): the NeoForge adapter plus the classes of ../common (bootstrap and
// Settings), compiled once by Loom against vanilla Minecraft (Q-MDA3). Mod id unified_client, as on Fabric. It starts
// Settings only (QoL and Optimizations still call Fabric API; R4), so it is NOT part of dist/ and not a player
// download: it exists for the development runtime test (tests/settings-neoforge-runtime). Version: ../gradle.properties.
version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = (property("archives_base_name") as String) + "-neoforge"
}

repositories {
    maven("https://thedarkcolour.github.io/KotlinForForge/") {
        name = "KotlinForForge"
        content { includeGroup("thedarkcolour") }
    }
}

evaluationDependsOn(":client:common")
val commonMain = project(":client:common").the<SourceSetContainer>()["main"]

neoForge {
    version = providers.gradleProperty("neoforge_version").get()
    mods {
        create("unified_client") {
            sourceSet(sourceSets.main.get())
            sourceSet(commonMain)
        }
    }
}

dependencies {
    // Kotlin runtime on NeoForge (the counterpart of Fabric Language Kotlin). No Unified class needs it since R2.3
    // (Settings in Java); the declaration stays until R2.4 removes the Kotlin runtime dependencies.
    implementation("thedarkcolour:kotlinforforge-neoforge:${providers.gradleProperty("kotlinforforge_version").get()}")
    implementation(commonMain.output)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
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
    from(commonMain.output)
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "neoforge_version" to providers.gradleProperty("neoforge_version").get(),
        "minecraft_version" to providers.gradleProperty("minecraft_version").get(),
        "kotlinforforge_version" to providers.gradleProperty("kotlinforforge_version").get(),
    )
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}
