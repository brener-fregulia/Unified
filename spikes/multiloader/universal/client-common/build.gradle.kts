// Shared client code of the universal client spike, compiled once against Loom's client-only vanilla 26.3 JAR (no
// Fabric Loader, no Fabric API, no NeoForge on the class path: a loader import here is a compile error).
plugins {
    id("net.fabricmc.fabric-loom")
}

version = providers.gradleProperty("universal_version").get()

loom {
    clientOnlyMinecraftJar()
}

dependencies {
    "minecraft"("com.mojang:minecraft:${property("minecraft_version")}")
    compileOnly(project(":universal:shared"))
    compileOnly("net.fabricmc:sponge-mixin:${property("mixin_version")}")
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Werror"))
}
