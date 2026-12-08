plugins {
    id("net.neoforged.moddev")
}

// Unified Settings (Library) for NeoForge (MDA1c): the NeoForge adapter plus the classes of ../common, compiled once
// by Loom against vanilla Minecraft (Q-MDA3). Mod id unified_settings, as on Fabric. Not part of dist/ and not a
// player download: a NeoForge Unified mod will nest it with jarJar once one exists (multi-loader architecture §5).
// Version: ../gradle.properties.
version = property("mod_version") as String
// JarJar identifies a nested JAR by group and project name; every loader adapter project is named "neoforge", so the
// library gets a group of its own and its identifier stays unique once several Unified mods nest it.
group = providers.gradleProperty("maven_group").get() + ".unified_settings"

base {
    archivesName = (property("archives_base_name") as String) + "-neoforge"
}

repositories {
    maven("https://thedarkcolour.github.io/KotlinForForge/") {
        name = "KotlinForForge"
        content { includeGroup("thedarkcolour") }
    }
}

evaluationDependsOn(":libs:settings:common")
val commonMain = project(":libs:settings:common").the<SourceSetContainer>()["main"]

neoForge {
    version = providers.gradleProperty("neoforge_version").get()
    mods {
        create("unified_settings") {
            sourceSet(sourceSets.main.get())
            sourceSet(commonMain)
        }
    }
}

dependencies {
    // Kotlin runtime on NeoForge (the counterpart of Fabric Language Kotlin); players install Kotlin for Forge.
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

// ModDevGradle runs its NeoForm runtime on a Java 21 toolchain by default; this machine and CI have Java 25, which
// runs it fine (MDA1a §19.2).
val toolchains = extensions.getByType<JavaToolchainService>()
tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
    javaExecutable = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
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
