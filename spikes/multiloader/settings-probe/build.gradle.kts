// Read-only probe: compiles the production Unified Settings sources that have no Fabric import, directly or through
// a file that has one, against vanilla 26.3 (ModDevGradle NeoForm-only mode). Nothing is packaged or run.
plugins {
    id("net.neoforged.moddev")
    id("org.jetbrains.kotlin.jvm")
}

neoForge {
    neoFormVersion = property("neoform_version") as String
}

// Fabric-coupled: UnifiedSettingsClient (adapter), WorkspacePreferences (config dir), ProviderRegistry (entrypoint
// discovery); ExperimentalFeatures and UnifiedSettingsScreen reach them. These five are excluded.
val fabricCoupled = listOf(
    "unified/settings/UnifiedSettingsClient.kt",
    "unified/settings/config/WorkspacePreferences.kt",
    "unified/settings/registry/ProviderRegistry.kt",
    "unified/settings/api/ExperimentalFeatures.kt",
    "unified/settings/ui/UnifiedSettingsScreen.kt",
)
kotlin {
    jvmToolchain(25)
    sourceSets.main {
        kotlin.srcDir("../../../libs/settings/src/main/kotlin")
        kotlin.exclude(fabricCoupled)
    }
}

dependencies {
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:${property("kotlin_version")}")
}
