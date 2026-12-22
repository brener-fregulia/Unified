plugins {
    id("net.fabricmc.fabric-loom")
}

// RV2 (docs/discovery/rm3-recipe-viewers.md): an isolated prototype of Unified Search inside JEI and REI, and its game
// test. Development only: no version, never published, in no product JAR. It compiles against the viewers' published
// API artifacts alone, so it cannot reach their internals. The viewers themselves load only through the runner's
// verified test mods (tests/acceptance/compatibility-mods.json, groups jei and rei).
version = "0.0.0"

val target = project.extra["clientMinecraft"] as String
val acceptanceProfile = providers.environmentVariable("UNIFIED_ACCEPTANCE_PROFILE").orNull
val fabricClient = project(":client:fabric")
val clientJar = fabricClient.tasks.named<Jar>("jar")
val frozenClientJar = project.extra["frozenClientJar"] as File?

sourceSets.main {
    java.srcDir(rootProject.file("tests/acceptance/java"))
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
}

dependencies {
    minecraft("com.mojang:minecraft:$target")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}")
    compileOnly(project(":client:fabric"))
    val jei = if (target == "26.4") "jei-26.4.1-common-api:32.5.0.18" else "jei-26.3-common-api:31.25.0.136"
    compileOnly("mezz.jei:$jei") { isTransitive = false }
    val rei = if (target == "26.4") "26.4.827" else "26.3.825"
    compileOnly("me.shedaniel:RoughlyEnoughItems-api:$rei") { isTransitive = false }
    compileOnly("me.shedaniel.cloth:basic-math:0.6.1") { isTransitive = false } // the API's Rectangle and Point
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

loom {
    runs {
        register("gameTestViewers") {
            client()
            name("Recipe viewer prototype")
            runDir(acceptanceProfile ?: "build/run-gametest-viewers")
            if (acceptanceProfile != null) {
                property("unified.acceptance.case", providers.environmentVariable("UNIFIED_ACCEPTANCE_CASE").get())
                property("org.lwjgl.openal.libname", providers.environmentVariable("UNIFIED_ACCEPTANCE_OPENAL").get())
            }
            property("fabric.client.gametest")
            property("fabric.client.gametest.modid", "unified_recipe_viewers_test")
            property("fabric.addMods", (frozenClientJar ?: clientJar.get().archiveFile.get().asFile).absolutePath)
            ideConfigGenerated(false)
        }
    }
}

tasks.matching { it.name == "runGameTestViewers" }.configureEach {
    if (frozenClientJar == null) dependsOn(clientJar)
    val runDir = file(acceptanceProfile ?: "build/run-gametest-viewers")
    doFirst {
        // REI's player setting "Input Method": the prototype's method must be the selected one (REI has no public call
        // to select it). A test seed in REI's own configuration file; REI fills in every other value.
        val config = runDir.resolve("config/roughlyenoughitems/config.json5")
        config.parentFile.mkdirs()
        config.writeText("{\n  \"functionality\": { \"inputMethod\": \"unified_viewers:unified\" }\n}\n")
    }
}
