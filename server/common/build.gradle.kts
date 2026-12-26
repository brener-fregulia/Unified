// Unified Server Common (SC8): the companion core both Unified Server Fabric and Unified Client's integrated-server
// host run (docs/architecture/unified-server-companion.md §14). Vanilla Minecraft and the protocol only: no Fabric
// API, no Mixin, no client class (server-only Minecraft JAR). Consumers nest it with include(), like the protocol;
// its own fabric.mod.json (id unified_server_common) lets Fabric Loader keep one copy when both JARs are installed.
plugins {
    alias(tools.plugins.loom)
}

version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main { addAdapters(java, "server/common-java") } // MV2.3: unified.server.common.era

loom {
    serverOnlyMinecraftJar()
}

dependencies {
    minecraft("com.mojang:minecraft:${project.extra["clientMinecraft"] as String}")
    // Provided by each consumer, which nests the protocol itself.
    compileOnly(project(":libs:protocol"))
    compileOnly(project(":libs:updates"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-classfile", "-Werror"))
}

// NeoForge: a nested library that uses Minecraft's classes belongs to the game layer. Fabric Loader ignores both.
tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "unified.server.common", "FMLModType" to "GAMELIBRARY")
    }
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "minecraft_version" to project.extra["clientMinecraft"] as String,
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") {
        expand(props)
    }
}
