plugins {
    alias(tools.plugins.loom)
}

// Development-only runtime tests of the client's Settings system (never published, no version of its own). The mod
// under test is the real production client JAR, added with fabric.addMods; the client is compile-only here so the
// copy that runs is the one Fabric loads from that JAR.
version = "0.0.0"

@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main {
    addAdapters(java, "client/test-java")
    java.srcDir(rootProject.file("tests/acceptance/java"))
}
val acceptanceProfile = providers.environmentVariable("UNIFIED_ACCEPTANCE_PROFILE").orNull

@Suppress("UNCHECKED_CAST")
val mod = rootProject.extra["modConfiguration"] as (String) -> String
@Suppress("UNCHECKED_CAST")
val minecraftProject = rootProject.extra["minecraftProject"] as (String) -> Dependency
dependencies {
    minecraft("com.mojang:minecraft:${project.extra["clientMinecraft"] as String}")
    add(mod("implementation"), "net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    add(mod("implementation"), "net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}")
    compileOnly(minecraftProject(":client:fabric"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
}

val fabricClient = project(":client:fabric")
@Suppress("UNCHECKED_CAST")
val productionJar = rootProject.extra["productionJar"] as (String) -> TaskProvider<AbstractArchiveTask>
val clientJar = productionJar(":client:fabric")
// MV2.1: the runner's read-only copy of the verified JAR, when given (root build.gradle.kts).
val frozenClientJar = project.extra["frozenClientJar"] as File?
val modMenuVersion = project.extra["clientMenu"] as String
val modMenuJar = fabricClient.layout.buildDirectory.file("modmenu-runtime/modmenu-$modMenuVersion.jar")
val scenarios = listOf("Client", "Modmenu")

loom {
    runs {
        scenarios.forEach { name ->
            register("gameTest$name") {
                client()
                name("Unified Settings runtime ($name)")
                runDir(acceptanceProfile ?: "build/run-gametest-$name")
                if (acceptanceProfile != null) {
                    property("unified.acceptance.case", providers.environmentVariable("UNIFIED_ACCEPTANCE_CASE").get())
                    property("org.lwjgl.openal.libname", providers.environmentVariable("UNIFIED_ACCEPTANCE_OPENAL").get())
                }
                property("fabric.client.gametest")
                property("fabric.client.gametest.modid", "unified_settings_runtime_test")
                property("unified_settings.test.scenario", name)
                property("unified_client.test.version", fabricClient.version.toString())
                val jars = listOf(frozenClientJar ?: clientJar.get().archiveFile.get().asFile) +
                    if (name == "Modmenu") listOf(modMenuJar.get().asFile) else emptyList()
                property("fabric.addMods", (rootProject.extra["addedMods"] as (List<File>) -> String)(jars))
                ideConfigGenerated(false)
            }
        }
    }
}

scenarios.forEach { name ->
    tasks.matching { it.name == "runGameTest$name" }.configureEach {
        if (frozenClientJar == null) dependsOn(clientJar)
        if (name == "Modmenu") {
            dependsOn(":client:fabric:prepareModMenuRuntime")
        }
        // Seed a fresh options.txt in which the former QoL settings key is bound to K, to test its migration. The data
        // version matches the target so vanilla will load the binding without a legacy options conversion.
        val dataVersion = (project.extra["clientMinecraft"] as String).let { mapOf("1.21" to 3953, "1.21.1" to 3955, "1.21.2" to 4080, "1.21.3" to 4082, "1.21.4" to 4189, "1.21.5" to 4325, "1.21.6" to 4435, "1.21.7" to 4438, "1.21.8" to 4440, "1.21.9" to 4554, "1.21.10" to 4556, "1.21.11" to 4671, "26.1" to 4786, "26.1.1" to 4788, "26.1.2" to 4790,
            "26.2" to 4903, "26.3" to 5023, "26.4" to 5136, "26.4.1" to 5141).getValue(it) }
        val runDir = file(acceptanceProfile ?: "build/run-gametest-$name")
        doFirst {
            runDir.mkdirs()
            runDir.resolve("options.txt").writeText("version:$dataVersion\nmaxFps:30\nshowSubtitles:true\nnarrator:0\nkey_key.qol_unified.open_settings:key.keyboard.k\n")
        }
    }
}
