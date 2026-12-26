pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases") { name = "NeoForged" }
        gradlePluginPortal()
    }
    plugins {
        id("net.neoforged.moddev") version providers.gradleProperty("moddev_version").get()
        // SA4 (A2, PO 2026-12-19): Paper's official userdev tooling for the Shulker Access NMS adapter only
        // (plugins/paper-shulker). 2.0.0-beta.24 is the latest on the Gradle Plugin Portal and the version
        // docs.papermc.io/paper/dev/userdev names (checked 2026-12-19).
        id("io.papermc.paperweight.userdev") version providers.gradleProperty("paperweight_version").get()
    }
}

rootProject.name = "Unified"

// Loom, one plugin per target family: Minecraft before 26.1 is obfuscated, so its targets use Loom's remapping variant
// (the same JAR and the same extension). Loom 1.19.4 cannot set up 26.4 (MV1); 1.21.11 uses the version MV1 proved.
dependencyResolutionManagement.versionCatalogs.create("tools") {
    val target = providers.gradleProperty("unified.mc").orNull ?: "26.3"
    val obfuscated = target.startsWith("1.")
    plugin("loom", if (obfuscated) "net.fabricmc.fabric-loom-remap" else "net.fabricmc.fabric-loom")
        .version(if (obfuscated || target.startsWith("26.4")) "1.20.2" else providers.gradleProperty("loom_version").get())
}

// Unified Client (R1): one client product, mod id unified_client (client/README.md). :common is loader-independent
// (bootstrap, Settings, QoL, Optimizations); :fabric and :neoforge are the loader adapters. Version:
// client/gradle.properties.
include(":client:common")
include(":client:fabric")
include(":client:neoforge")
// R4: the universal Unified Client JAR (unified-client-<version>.jar): assembly of the two adapters.
include(":client:universal")

// Unified Server Fabric: the optional server companion for Fabric (unchanged until server consolidation).
include(":mods:server")

// Unified Server Common (SC8): the vanilla-only companion core, nested into Unified Server Fabric and Unified Client
// (its integrated-server host); the first piece of R4's server/common.
include(":server:common")

// Unified Server for NeoForge: the loader adapter of the same companion core (SC9.4).
include(":server:neoforge")

// R4-S1: the universal Unified Server JAR (unified-server-<version>.jar): assembly of the Fabric and Paper companions.
include(":server:universal")

// Optional server companion for Paper (SC4): an ordinary Paper plugin, plain Java, no Loom.
include(":plugins:paper")
include(":plugins:paper-shulker")

// Unified Protocol (Library): plain Java, shared by the client and both server companions.
include(":libs:protocol")
include(":libs:core")
// UPD2: signed manifest verification and the opt-in update check, nested into the client and server companions.
include(":libs:updates")
// UPD1: release metadata, signing and the maintainer tool; in no product JAR.
include(":libs:release")

// Development-only runtime tests of the client's Settings system: the production client JAR on Fabric, and the
// interim NeoForge adapter; never published.
include(":tests:settings-runtime")
include(":tests:settings-neoforge-runtime")
// The shared client game-test scenarios on NeoForge (R4); never published.
include(":tests:neoforge-gametest")
// Development-only runtime tests for the optional server companion (SC2); never published.
include(":tests:server-runtime")
// RV2: development-only recipe viewer prototype (JEI, REI); never published, nothing of it is in a product JAR.
include(":tests:recipe-viewers")
include(":tests:background-window")
include(":tests:background-window-glfw")
include(":tests:launch-capture")
