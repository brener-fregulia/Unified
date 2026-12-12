// MV1 anchor proofs (docs/architecture/multi-version-client.md#mv1-results-2026-12-12): a separate Gradle build,
// one project per Minecraft target and loader, so each toolchain is configured on its own (Loom with or without
// remapping, ModDevGradle per NeoForge line). Not part of the root build, CI or any distributed JAR. Run it with
// ../gradlew -p targets <task>.
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
        gradlePluginPortal()
    }
    plugins {
        // 26.x: unobfuscated, no remapping. 1.21.11: the same Loom JAR's remapping variant (official mappings).
        id("net.fabricmc.fabric-loom") version providers.gradleProperty("loom_version").get()
        id("net.fabricmc.fabric-loom-remap") version providers.gradleProperty("loom_version").get()
        id("net.neoforged.moddev") version providers.gradleProperty("moddev_version").get()
    }
}

rootProject.name = "unified-mv1-targets"

// ModDevGradle stays the root build's pin; Loom is newer here (see gradle.properties).
val root = java.util.Properties().apply { file("../gradle.properties").reader().use { load(it) } }
for (key in listOf("moddev_version")) {
    check(root.getProperty(key) == providers.gradleProperty(key).get()) { "$key differs from ../gradle.properties" }
}

include("mc26_4:fabric", "mc26_4:neoforge", "mc1_21_11:fabric", "mc1_21_11:neoforge")
