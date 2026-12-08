// NeoForge adapter of the universal client spike: only its @Mod entry, platform and one NeoForge-only Mixin. Compiled
// against NeoForge with ModDevGradle; the shared classes are compile-only here and packaged by :universal:client.
plugins {
    id("net.neoforged.moddev")
}

version = providers.gradleProperty("universal_version").get()

val common = project(":universal:client-common")
evaluationDependsOn(common.path)

neoForge {
    version = property("neoforge_version") as String
}

dependencies {
    compileOnly(common.the<SourceSetContainer>()["main"].output)
    compileOnly(project(":universal:shared"))
}
