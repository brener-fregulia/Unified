plugins {
    id("net.fabricmc.fabric-loom")
    id("org.jetbrains.kotlin.jvm")
}

// Unified Settings (Library) for Fabric: the unified-settings JAR every Unified Fabric mod nests, unchanged in name,
// mod id and contents since before the multi-loader split (MDA1c). It compiles the loader-independent sources of
// ../common together with the Fabric adapter (UnifiedSettingsClient, LoaderSettingsPlatform), so the Fabric
// artifact is one Loom compilation as before; ../common compiles the same sources alone against vanilla Minecraft to
// prove they need no loader. Version and name: ../gradle.properties.
version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

sourceSets.main {
    resources.srcDir("../common/src/main/resources")
}

loom {
    mods {
        register("unified_settings") {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")
    implementation("net.fabricmc:fabric-language-kotlin:${providers.gradleProperty("fabric_kotlin_version").get()}")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir("../common/src/main/kotlin") }
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25
        moduleName = "io.github.brener_fregulia_unified-settings"
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "minecraft_version" to providers.gradleProperty("minecraft_version").get(),
        "loader_version" to providers.gradleProperty("loader_version").get(),
        "fabric_kotlin_version" to providers.gradleProperty("fabric_kotlin_version").get(),
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") {
        expand(props)
    }
}
