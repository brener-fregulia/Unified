plugins {
    alias(tools.plugins.loom)
}

// RV3 (unified-search-v1.md §17): the packaged Unified Client beside the real JEI and REI, or neither. Development only:
// no version, never published, in no product JAR. The probes compile against the viewers' published API artifacts alone.
// The viewers themselves load only through the runner's verified test mods (tests/acceptance/compatibility-mods.json,
// groups jei and rei). The RV2 prototype this module held is at commit 913c97a.
version = "0.0.0"

val target = project.extra["clientMinecraft"] as String
val acceptanceProfile = providers.environmentVariable("UNIFIED_ACCEPTANCE_PROFILE").orNull
val fabricClient = project(":client:fabric")
@Suppress("UNCHECKED_CAST")
val productionJar = rootProject.extra["productionJar"] as (String) -> TaskProvider<AbstractArchiveTask>
val clientJar = productionJar(":client:fabric")
val frozenClientJar = project.extra["frozenClientJar"] as File?

@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main {
    java.srcDir(rootProject.file("tests/acceptance/java"))
    // The target's test-only constructors (key events), as :client:fabric's game tests use them.
    addAdapters(java, "client/test-java")
    addAdapters(java, "viewers/java")
}

repositories {
    exclusiveContent {
        forRepository { maven("https://maven.blamejared.com/") { name = "BlameJared" } }
        filter { includeGroup("mezz.jei") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.shedaniel.me/") { name = "shedaniel" } }
        filter { includeGroup("me.shedaniel"); includeGroup("me.shedaniel.cloth") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.terraformersmc.com/") { name = "EMI" } }
        filter { includeGroup("dev.emi") }
    }
}

@Suppress("UNCHECKED_CAST")
val mod = rootProject.extra["modConfiguration"] as (String) -> String
@Suppress("UNCHECKED_CAST")
val minecraftProject = rootProject.extra["minecraftProject"] as (String) -> Dependency
dependencies {
    minecraft("com.mojang:minecraft:$target")
    add(mod("implementation"), "net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    add(mod("implementation"), "net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}")
    compileOnly(minecraftProject(":client:fabric"))
    // gradle.properties, the same as :client:fabric's
    for ((configuration, api) in listOf("compileOnly" to "jeiApi", mod("compileOnly") to "reiApi", "compileOnly" to "reiMath")) {
        (add(configuration, project.extra[api] as String) as ModuleDependency).isTransitive = false
    }
    (project.extra["emiVersion"] as String?)?.let { add(mod("compileOnly"), "dev.emi:emi-fabric:$it:api") }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
}

loom {
    runs {
        register("gameTestViewers") {
            client()
            name("Recipe viewers")
            runDir(acceptanceProfile ?: "build/run-gametest-viewers")
            if (acceptanceProfile != null) {
                property("unified.acceptance.case", providers.environmentVariable("UNIFIED_ACCEPTANCE_CASE").get())
                property("org.lwjgl.openal.libname", providers.environmentVariable("UNIFIED_ACCEPTANCE_OPENAL").get())
            }
            property("fabric.client.gametest")
            property("fabric.client.gametest.modid", "unified_recipe_viewers_test")
            // Another mod replaces JEI's search storage (RV3-JEI-REPLACED).
            providers.gradleProperty("unified.viewers.replaceStorage").orNull
                ?.let {
                    property("unified.viewers.replaceStorage", it)
                    property("fabric.debug.loadLate", "unified_recipe_viewers_test") // JEI calls plugins in mod order
                }
            property("fabric.addMods", (rootProject.extra["addedMods"] as (List<File>) -> String)(
                listOf(frozenClientJar ?: clientJar.get().archiveFile.get().asFile)))
            ideConfigGenerated(false)
        }
    }
}

tasks.matching { it.name == "runGameTestViewers" }.configureEach {
    if (frozenClientJar == null) dependsOn(clientJar)
}
