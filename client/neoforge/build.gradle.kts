plugins {
    id("net.neoforged.moddev")
}

// Unified Client for NeoForge, interim (R1-R3): the NeoForge adapter plus the classes of ../common (bootstrap and
// Settings), compiled once by Loom against vanilla Minecraft (Q-MDA3). Mod id unified_client, as on Fabric. It starts
// Settings only (QoL and Optimizations still call Fabric API; R4), so it is NOT part of dist/ and not a player
// download: it exists for the development runtime test (tests/settings-neoforge-runtime). Version: ../gradle.properties.
version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = (property("archives_base_name") as String) + "-neoforge"
}

evaluationDependsOn(":client:common")
val commonMain = project(":client:common").the<SourceSetContainer>()["main"]
evaluationDependsOn(":libs:updates")
/** UPD2: compiled into this interim JAR (nesting comes with R4's production NeoForge client). */
val updatesMain = project(":libs:updates").the<SourceSetContainer>()["main"]

neoForge {
    version = providers.gradleProperty("neoforge_version").get()
    // MV1: NeoForge's libraries (FML's maven-artifact) on the unit-test class path, for MavenVersionOrderTest.
    addModdingDependenciesTo(sourceSets.test.get())
    mods {
        create("unified_client") {
            sourceSet(sourceSets.main.get())
            sourceSet(commonMain)
            sourceSet(updatesMain)
        }
    }
}

dependencies {
    implementation(commonMain.output)
    implementation(updatesMain.output)

    // MV1: FML's (Maven artifact) reading of Unified versions (MavenVersionOrderTest). maven-artifact comes with
    // NeoForge's own dependencies; nothing is added to the mod.
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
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
    from(updatesMain.output)
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version.toString(),
        "neoforge_version" to providers.gradleProperty("neoforge_version").get(),
        "minecraft_version" to providers.gradleProperty("minecraft_version").get(),
    )
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}
