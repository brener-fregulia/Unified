// Fabric adapter of the universal client spike: only its entry point, platform and one Fabric-only Mixin. Compiled
// against Fabric Loader and Fabric API; the shared classes are compile-only here and packaged by :universal:client.
plugins {
    id("net.fabricmc.fabric-loom")
}

version = providers.gradleProperty("universal_version").get()

val common = project(":universal:client-common")
evaluationDependsOn(common.path)

dependencies {
    "minecraft"("com.mojang:minecraft:${property("minecraft_version")}")
    implementation("net.fabricmc:fabric-loader:${property("loader_version")}")
    implementation("net.fabricmc.fabric-api:fabric-api:${property("fabric_api_version")}")
    compileOnly(common.the<SourceSetContainer>()["main"].output)
    compileOnly(project(":universal:shared"))
}
