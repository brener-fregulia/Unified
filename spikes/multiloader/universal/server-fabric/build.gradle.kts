// Fabric adapter of the universal server spike: one "main" entrypoint (runs in dedicated servers and in clients,
// where only the integrated server exists). Shared classes are compile-only here and packaged by :universal:server.
plugins {
    id("net.fabricmc.fabric-loom")
}

version = providers.gradleProperty("universal_version").get()

val common = project(":universal:server-common")
evaluationDependsOn(common.path)

loom {
    serverOnlyMinecraftJar()
}

dependencies {
    "minecraft"("com.mojang:minecraft:${property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    compileOnly(common.the<SourceSetContainer>()["main"].output)
    compileOnly(project(":universal:shared"))
}
