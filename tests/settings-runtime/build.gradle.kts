plugins {
    id("net.fabricmc.fabric-loom")
}

// Development-only runtime tests of the client's Settings system (never published, no version of its own). The mod
// under test is the real production client JAR, added with fabric.addMods; the client is compile-only here so the
// copy that runs is the one Fabric loads from that JAR.
version = "0.0.0"

sourceSets.main {
    java.srcDir(rootProject.file("tests/acceptance/java"))
}
val acceptanceProfile = providers.environmentVariable("UNIFIED_ACCEPTANCE_PROFILE").orNull

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")
    compileOnly(project(":client:fabric"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

val fabricClient = project(":client:fabric")
val clientJar = fabricClient.tasks.named<Jar>("jar")
val modMenuVersion = providers.gradleProperty("modmenu_version").get()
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
                property("unified_client.test.version", project(":client").property("mod_version") as String)
                val jars = listOf(clientJar.get().archiveFile.get().asFile) +
                    if (name == "Modmenu") listOf(modMenuJar.get().asFile) else emptyList()
                property("fabric.addMods", jars.joinToString(File.pathSeparator) { it.absolutePath })
                ideConfigGenerated(false)
            }
        }
    }
}

scenarios.forEach { name ->
    tasks.matching { it.name == "runGameTest$name" }.configureEach {
        dependsOn(clientJar)
        if (name == "Modmenu") {
            dependsOn(":client:fabric:prepareModMenuRuntime")
        }
        // Seed a fresh options.txt in which the former QoL settings key is bound to K, to test its migration. The data
        // version is Minecraft 26.3's, so the options load without being treated as a pre-1.13 file.
        val runDir = file(acceptanceProfile ?: "build/run-gametest-$name")
        doFirst {
            runDir.mkdirs()
            runDir.resolve("options.txt").writeText("version:5023\nmaxFps:30\nshowSubtitles:true\nnarrator:0\nkey_key.qol_unified.open_settings:key.keyboard.k\n")
        }
    }
}
