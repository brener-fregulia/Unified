// Fabric adapter: entry points and platform hooks only. The shared classes come from the common project chosen by
// spike_common (mdg or loom) and from :plain, are grouped into this mod for the dev run, and are packaged into the JAR.
plugins {
    id("net.fabricmc.fabric-loom")
}

val commonPath = ":common-" + providers.gradleProperty("spike_common").get()
evaluationDependsOn(commonPath)
evaluationDependsOn(":plain")
val commonMain = project(commonPath).the<SourceSetContainer>()["main"]
val plainMain = project(":plain").the<SourceSetContainer>()["main"]

dependencies {
    "minecraft"("com.mojang:minecraft:${property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    implementation("net.fabricmc:fabric-language-kotlin:${property("fabric_kotlin_version")}")
    // Class directories, not the common project's own dependencies (which differ per common build).
    implementation(commonMain.output)
    implementation(plainMain.output)
}

loom {
    mods {
        register("unified_mlspike") {
            sourceSet(sourceSets.main.get())
            // The SourceSet overloads: the (name, projectPath) form only accepts Loom projects (it resolves their
            // loomExportedClasspath variant), which common-mdg and :plain are not.
            sourceSet(commonMain)
            // sourceSet(plainMain)
        }
    }
    runs {
        named("client") {
            runDir = "run"
            vmArg("-Dunified_mlspike.autoExit=true")
            isIdeConfigGenerated = false
        }
        named("server") { isIdeConfigGenerated = false }
    }
}

tasks.jar {
    from(commonMain.output)
    from(plainMain.output)
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "loader_version" to project.property("loader_version"),
        "minecraft_version" to project.property("minecraft_version"),
        "fabric_kotlin_version" to project.property("fabric_kotlin_version"),
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}
