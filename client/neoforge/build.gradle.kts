plugins {
    id("net.neoforged.moddev")
}

// Unified Client for NeoForge (R4): the NeoForge adapter (unified.client.neoforge) plus the classes and resources of
// ../common (bootstrap, Settings, QoL, Optimizations, Unified Server settings), compiled once by Loom against vanilla
// Minecraft (Q-MDA3). Mod id unified_client, as on Fabric. Version: ../gradle.properties.
version = property("mod_version${extra["targetSuffix"]}") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = (property("archives_base_name") as String) + "-neoforge"
}

evaluationDependsOn(":client:common")
val commonMain = project(":client:common").the<SourceSetContainer>()["main"]
/** Nested (jar-in-jar), as in the Fabric JAR, so FML loads one copy when a server companion carries them too. */
val nested = listOf(":libs:protocol", ":libs:updates", ":server:common")
nested.forEach { evaluationDependsOn(it) }
val nestedMain = nested.map { project(it).the<SourceSetContainer>()["main"] }

neoForge {
    version = project.extra["neoforge"] as String
    // MV1: NeoForge's libraries (FML's maven-artifact) on the unit-test class path, for MavenVersionOrderTest.
    addModdingDependenciesTo(sourceSets.test.get())
    mods {
        create("unified_client") {
            sourceSet(sourceSets.main.get())
            sourceSet(commonMain)
            nestedMain.forEach { sourceSet(it) }
        }
    }
}

// RV4: REI's API in NeoForge's form, for the one class REI finds by its annotation; compile-only.
repositories {
    exclusiveContent {
        forRepository { maven("https://maven.shedaniel.me/") { name = "shedaniel" } }
        filter { includeGroup("me.shedaniel") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.fabricmc.net/") { name = "Fabric" } }
        filter { includeGroup("net.fabricmc") }
    }
}

dependencies {
    compileOnly((project.extra["reiApi"] as String).replace("-api:", "-api-neoforge:")) { isTransitive = false }
    // REI's classes carry Fabric's @Environment, an annotation javac wants to see (-Werror). Any use of Fabric by this
    // module still fails: verifyDist rejects a reference to net/fabricmc from it.
    compileOnly("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}") { isTransitive = false }
    implementation(commonMain.output)
    nestedMain.forEach { implementation(it.output) }
    // Before 26.1 the companion core's published JAR has Fabric's intermediary names; NeoForge runs Mojang's.
    nested.forEach { path ->
        jarJar(if (path == ":server:common" && rootProject.extra["legacy"] as Boolean)
            project(mapOf("path" to path, "configuration" to "namedElements")) else project(path))
    }

    // MV1: FML's (Maven artifact) reading of Unified versions (MavenVersionOrderTest). maven-artifact comes with
    // NeoForge's own dependencies; nothing is added to the mod.
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// What NeoForge or Minecraft names differently in another release (unified.client.neoforge.EraNeoForge).
@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main { addAdapters(java, "client/neoforge-java") }
sourceSets.test { java.srcDir("../common/src/mixinTest/java") } // against NeoForge's patched Minecraft

tasks.test {
    useJUnitPlatform()
    systemProperty("unified.mixinConfigs", listOf("qol_unified", "unified_optimizations", "unified_client.neoforge")
        .joinToString(",") { "$it.mixins.json" })
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

// ModDevGradle runs its NeoForm runtime on a Java 21 toolchain by default; Java 25 runs it fine (MDA1a §19.2).
val toolchains = extensions.getByType<JavaToolchainService>()
tasks.withType<net.neoforged.nfrtgradle.NeoFormRuntimeTask>().configureEach {
    javaExecutable = toolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
tasks.jar {
    from(commonMain.output)
    from(rootProject.layout.projectDirectory.dir("gradle/licensing/apache"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "neoforge_version" to project.extra["neoforge"] as String,
        "neoforge_note" to project.extra["neoforgeNote"] as String,
        "minecraft_version" to project.extra["clientMinecraft"] as String,
    )
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}
