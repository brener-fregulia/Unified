// NeoForge adapter: entry points and platform hooks only. Same shared classes as the Fabric adapter (see there).
plugins {
    id("net.neoforged.moddev")
}

val commonPath = ":common-" + providers.gradleProperty("spike_common").get()
evaluationDependsOn(commonPath)
evaluationDependsOn(":plain")
evaluationDependsOn(":settings-seams")
val commonMain = project(commonPath).the<SourceSetContainer>()["main"]
val plainMain = project(":plain").the<SourceSetContainer>()["main"]
// MDA1b: production Unified Settings sources through two loader seams, demonstrated on NeoForge only.
val settingsMain = project(":settings-seams").the<SourceSetContainer>()["main"]

neoForge {
    version = property("neoforge_version") as String

    mods {
        create("unified_mlspike") {
            sourceSet(sourceSets.main.get())
            sourceSet(commonMain)
            sourceSet(plainMain)
            sourceSet(settingsMain)
        }
    }
    runs {
        create("client") {
            client()
            gameDirectory = file("run")
            systemProperty("unified_mlspike.autoExit", "true")
            // Kotlin for Forge 6.5.0 still declares `logoFile`; NeoForge 26.3.0.119 turns that into a loading
            // warning screen in development only (LogoFileWarningsHandler returns early in production).
            systemProperty("neoforge.warnings.logofile.hide", "true")
            ideName = ""
        }
    }
}

dependencies {
    // Kotlin runtime for NeoForge, the counterpart of Fabric Language Kotlin. Players install it as a mod.
    implementation("thedarkcolour:kotlinforforge-neoforge:${property("kotlinforforge_version")}")
    implementation(commonMain.output)
    implementation(plainMain.output)
    implementation(settingsMain.output)
}

tasks.jar {
    from(commonMain.output)
    from(plainMain.output)
    from(settingsMain.output)
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "neoforge_version" to project.property("neoforge_version"),
        "minecraft_version" to project.property("minecraft_version"),
        "kotlinforforge_version" to project.property("kotlinforforge_version"),
    )
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}
