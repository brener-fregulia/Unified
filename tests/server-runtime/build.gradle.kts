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
val scenarios = mapOf(
    "Companion" to listOf(qolJar, serverJar),
    "QolOnly" to listOf(qolJar),
    "ServerOnly" to listOf(serverJar),
)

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
                property("fabric.addMods", jars.joinToString(File.pathSeparator) {
                    it.get().archiveFile.get().asFile.absolutePath
                })
                ideConfigGenerated(false)
            }
        }
    }
}

scenarios.forEach { (name, jars) ->
    tasks.matching { it.name == "runGameTest$name" }.configureEach {
        dependsOn(jars)
    }
}
