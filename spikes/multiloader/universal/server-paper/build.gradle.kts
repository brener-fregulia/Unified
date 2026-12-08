// Paper adapter of the universal server spike: a JavaPlugin plus a PluginLoader that puts the nested shared library
// on the plugin class path. Compiled against paper-api only (no Minecraft internals, no Mixin).
plugins {
    `java-library`
}

version = providers.gradleProperty("universal_version").get()

repositories {
    // Same repository as plugins/paper (paper-api and its com.mojang/net.md-5 dependencies).
    maven("https://repo.papermc.io/repository/maven-public/") { name = "PaperMC" }
}

val common = project(":universal:server-common")
evaluationDependsOn(common.path)

dependencies {
    compileOnly("io.papermc.paper:paper-api:${property("paper_api_version")}")
    compileOnly(common.the<SourceSetContainer>()["main"].output)
    compileOnly(project(":universal:shared"))
}
