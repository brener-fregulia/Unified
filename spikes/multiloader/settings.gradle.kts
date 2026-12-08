// MDA1a multi-loader feasibility spike (docs/discovery/multiloader-rust-first.md §19). A separate Gradle build:
// it is not part of the root settings.gradle.kts, CI or any production JAR. Run it with
// ../../gradlew -p spikes/multiloader <task>.
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
        gradlePluginPortal()
    }
    plugins {
        // Loom and Kotlin must match ../../gradle.properties (checked in build.gradle.kts).
        id("net.fabricmc.fabric-loom") version "1.19.4"
        id("org.jetbrains.kotlin.jvm") version "2.4.21"
        id("net.neoforged.moddev") version providers.gradleProperty("moddev_version").get()
    }
}

rootProject.name = "unified-multiloader-spike"
// settings-probe and settings-seams (MDA1a/MDA1b Settings prototypes) were retired in MDA1c: libs/settings now has
// the common, Fabric and NeoForge projects they prototyped (Q-MDA16).
include("plain", "common-mdg", "common-loom", "fabric", "neoforge")
// R0.1 universal-JAR spike (Java only): one client JAR for Fabric and NeoForge, one server JAR for Fabric, NeoForge
// and Paper, each assembled from separately compiled adapters (universal/README.md).
include(
    "universal:shared",
    "universal:client-common", "universal:client-fabric", "universal:client-neoforge", "universal:client",
    "universal:server-common", "universal:server-fabric", "universal:server-neoforge", "universal:server-paper",
    "universal:server",
)
