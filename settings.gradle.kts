pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
        gradlePluginPortal()
    }
    plugins {
        id("net.fabricmc.fabric-loom") version providers.gradleProperty("loom_version").get()
        id("org.jetbrains.kotlin.jvm") version providers.gradleProperty("kotlin_version").get()
        id("net.neoforged.moddev") version providers.gradleProperty("moddev_version").get()
    }
}

rootProject.name = "Unified"

// Independent Fabric mods. None depends on another; each builds its own JAR with its own version.
include(":mods:qol")
include(":mods:optimizations")
include(":mods:server")

// Optional server companion for Paper (SC4): an ordinary Paper plugin, plain Java, no Loom.
include(":plugins:paper")

// Unified Settings (Library): nested into each mod; never installed on its own.
// Unified Settings (Library), split for the multi-loader architecture (MDA1c): :libs:settings holds only the shared
// version (libs/settings/gradle.properties); :common is loader-independent, :fabric is the unified-settings JAR the
// Fabric mods nest, :neoforge the NeoForge adapter (not distributed yet).
include(":libs:settings:common")
include(":libs:settings:fabric")
include(":libs:settings:neoforge")
include(":libs:protocol")

// Development-only runtime tests (installation scenarios) for Unified Settings; never published.
include(":tests:settings-runtime")
include(":tests:settings-neoforge-runtime")
// Development-only runtime tests for the optional server companion (SC2); never published.
include(":tests:server-runtime")
