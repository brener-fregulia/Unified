import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

plugins {
    id("net.fabricmc.fabric-loom")
}

// Development-only runtime tests for the optional server companion (never published, no version of its own). The mods
// under test are the real production JARs, nested protocol library included, added with fabric.addMods; the projects
// are compile-only here so the copies that run are the ones Fabric resolves from those JARs. Each scenario runs a
// singleplayer world (integrated server, in-memory connection) and an in-process dedicated server joined over a real
// local network connection (fabric-client-gametest-api-v1 TestWorldBuilder.createServer()).
version = "0.0.0"

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")
    implementation("net.fabricmc:fabric-language-kotlin:${providers.gradleProperty("fabric_kotlin_version").get()}")
    compileOnly(project(":libs:protocol"))
    compileOnly(project(":mods:qol"))
    compileOnly(project(":mods:server"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

val qolJar = project(":mods:qol").tasks.named<Jar>("jar")
val serverJar = project(":mods:server").tasks.named<Jar>("jar")
val paperPluginJar = project(":plugins:paper").tasks.named<Jar>("jar")
val scenarios = mapOf(
    "Companion" to listOf(qolJar, serverJar),
    "QolOnly" to listOf(qolJar),
    "ServerOnly" to listOf(serverJar),
    // SC4: a real Paper server process (PaperScenario); the client has QoL or nothing, never a Fabric companion.
    "Paper" to listOf(qolJar),
    "PaperNoQol" to listOf(),
)

// SC4: the Paper server the Paper scenarios start in its own process, pinned and checked like any other input.
// Paper 26.3 build 273, the latest STABLE build on 2026-12-03 (fill.papermc.io/v3/projects/paper/versions/26.3).
val paperServer = layout.buildDirectory.file("paper/paper-26.3-273.jar")
val downloadPaperServer by tasks.registering {
    description = "Downloads the pinned Paper server JAR for the SC4 network test (checksum verified)."
    val target = paperServer
    outputs.file(target)
    doLast {
        val url = "https://fill-data.papermc.io/v1/objects/" +
            "2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364/paper-26.3-273.jar"
        val expected = "2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364"
        val file = target.get().asFile
        file.parentFile.mkdirs()
        val temporary = File(file.path + ".part")
        URI(url).toURL().openStream().use { input ->
            Files.copy(input, temporary.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(temporary.readBytes())
        val actual = digest.joinToString("") { "%02x".format(it) }
        if (actual != expected) {
            temporary.delete()
            throw GradleException("Paper server checksum mismatch: $actual")
        }
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

loom {
    runs {
        scenarios.forEach { (name, jars) ->
            register("gameTest$name") {
                client()
                name("Unified Server runtime ($name)")
                runDir("build/run-gametest-$name")
                property("fabric.client.gametest")
                property("fabric.client.gametest.modid", "unified_server_runtime_test")
                property("unified_server.test.scenario", name)
                if (jars.isNotEmpty()) {
                    property("fabric.addMods", jars.joinToString(File.pathSeparator) {
                        it.get().archiveFile.get().asFile.absolutePath
                    })
                }
                if (name.startsWith("Paper")) {
                    property("unified_server.test.paper.server", paperServer.get().asFile.absolutePath)
                    property("unified_server.test.paper.plugin",
                        paperPluginJar.get().archiveFile.get().asFile.absolutePath)
                    // Isolated: only this test uses it, and its eula.txt is accepted (or not) by a person, never here.
                    property("unified_server.test.paper.dir",
                        layout.buildDirectory.dir("run-paper").get().asFile.absolutePath)
                }
                ideConfigGenerated(false)
            }
        }
    }
}

scenarios.forEach { (name, jars) ->
    tasks.matching { it.name == "runGameTest$name" }.configureEach {
        dependsOn(jars)
        if (name.startsWith("Paper")) {
            dependsOn(downloadPaperServer, paperPluginJar)
        }
    }
}
