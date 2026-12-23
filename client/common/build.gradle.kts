plugins {
    id("net.fabricmc.fabric-loom")
}

// Unified Client, loader-independent part (multi-loader architecture §5; R1): the client bootstrap (unified.client) and
// the Settings system (unified.settings). Compiled by Loom against the client-only vanilla Minecraft JAR: no Fabric
// Loader, Fabric API or NeoForge on the class path, so a loader import fails to compile. Never published on its own:
// ../fabric compiles these sources into the client JAR; ../neoforge (interim, not distributed) packages these classes.
// QoL and Optimizations still call Fabric API directly and live in ../fabric until R4 puts their hooks behind
// ClientPlatform. Version and name: ../gradle.properties.
version = property("mod_version${extra["targetSuffix"]}") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = (property("archives_base_name") as String) + "-common"
}

@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main { addAdapters(java, "client/common-java") } // MV2.3: unified.client.era

// The client-only Minecraft JAR is not merged with the server JAR, so Loom adds no Fabric @Environment annotations
// to it and javac has no reference to a missing Fabric class (MDA1b §20.9).
loom {
    clientOnlyMinecraftJar()
}

dependencies {
    minecraft("com.mojang:minecraft:${project.extra["clientMinecraft"] as String}")
    implementation(project(":libs:updates")) // UPD2: provided by each loader's client JAR

    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    val testRunDir = layout.buildDirectory.dir("test-run")
    workingDir(testRunDir)
    doFirst { testRunDir.get().asFile.mkdirs() }
    // RM2: the in-game documentation routes must match the website's feature catalog.
    val websiteFeatures = rootProject.file("website/src/features.ts")
    inputs.file(websiteFeatures)
    systemProperty("unified.website.features", websiteFeatures.absolutePath)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
    // Keeps the shared code free of javac warnings, including the EnvType one above. "classfile" is off: it reports
    // annotations missing from third-party class files (Gson's errorprone annotations, R2.3), not this code.
    options.compilerArgs.addAll(listOf("-Xlint:all,-classfile", "-Werror"))
}
