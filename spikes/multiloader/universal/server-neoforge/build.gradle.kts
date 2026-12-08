// NeoForge adapter of the universal server spike: one @Mod class for both dists (dedicated server and client, where
// only the integrated server exists). Shared classes are compile-only here and packaged by :universal:server.
plugins {
    id("net.neoforged.moddev")
}

version = providers.gradleProperty("universal_version").get()

val common = project(":universal:server-common")
evaluationDependsOn(common.path)

neoForge {
    version = property("neoforge_version") as String
}

dependencies {
    compileOnly(common.the<SourceSetContainer>()["main"].output)
    compileOnly(project(":universal:shared"))
}
