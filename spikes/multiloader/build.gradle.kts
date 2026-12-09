import java.util.Properties

plugins {
    id("net.fabricmc.fabric-loom") apply false
    id("net.neoforged.moddev") apply false
    id("org.jetbrains.kotlin.jvm") apply false
}

// Fabric versions come from the monorepo's own gradle.properties, so the spike tests the real setup. Since R2.4 the
// monorepo declares no Kotlin; this historical spike keeps the Kotlin it was measured with (MDA1a/MDA1b), pinned here
// and in settings.gradle.kts.
val shared = Properties().apply {
    rootDir.resolve("../../gradle.properties").reader().use { load(it) }
    putIfAbsent("kotlin_version", "2.4.21")
    putIfAbsent("fabric_kotlin_version", "1.14.2+kotlin.2.4.21")
}
check(shared["loom_version"] == "1.19.4" && shared["kotlin_version"] == "2.4.21") {
    "spike plugin versions in settings.gradle.kts are out of date with ../../gradle.properties"
}

subprojects {
    shared.forEach { (k, v) -> extensions.extraProperties.set(k.toString(), v) }
    group = "unified.spike"
    version = providers.gradleProperty("spike_version").get()

    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
        maven("https://thedarkcolour.github.io/KotlinForForge/") {
            name = "KotlinForForge"
            content { includeGroup("thedarkcolour") }
        }
        mavenCentral()
    }

    plugins.withType<JavaPlugin> {
        extensions.configure<JavaPluginExtension> { toolchain.languageVersion = JavaLanguageVersion.of(25) }
        tasks.withType<JavaCompile>().configureEach {
            options.release = 25
            options.encoding = "UTF-8"
        }
    }

    // ModDevGradle runs its NeoForm runtime tool on a Java 21 toolchain by default (downloadAssets fails on a machine
    // with only Java 25 and 27, and toolchain downloads are not configured). Java 25 runs it fine.
    plugins.withId("net.neoforged.moddev") {
        val toolchains = extensions.getByType<JavaToolchainService>()
        tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
            javaExecutable = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
                .map { it.executablePath.asFile.absolutePath }
        }
    }
}
