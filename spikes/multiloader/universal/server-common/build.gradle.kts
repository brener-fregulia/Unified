// Shared server code of the universal server spike, compiled once against Loom's server-only vanilla 26.3 JAR (so no
// client class can be referenced). ServerCore itself uses no Minecraft class, so the Paper adapter can call it;
// only the Mixin and its plugin touch Minecraft, and Paper never loads them.
plugins {
    id("net.fabricmc.fabric-loom")
}

version = providers.gradleProperty("universal_version").get()

loom {
    serverOnlyMinecraftJar()
}

dependencies {
    "minecraft"("com.mojang:minecraft:${property("minecraft_version")}")
    compileOnly(project(":universal:shared"))
    compileOnly("net.fabricmc:sponge-mixin:${property("mixin_version")}")
}

tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Xlint:-processing", "-Werror"))
}
