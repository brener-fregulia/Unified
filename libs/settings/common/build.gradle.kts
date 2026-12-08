plugins {
    id("net.fabricmc.fabric-loom")
    id("org.jetbrains.kotlin.jvm")
}

// Unified Settings, loader-independent part (multi-loader architecture §5, MDA1c): models, configuration,
// validation, provider registry, workspace screen and the shared entry points. Compiled by Loom against vanilla
// Minecraft only: no Fabric Loader, Fabric API or NeoForge on the class path, so a loader import fails to compile.
// Never published on its own: the Fabric adapter compiles these sources into unified-settings, the NeoForge adapter
// packages these classes into unified-settings-neoforge. Version and name: ../gradle.properties.
version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = (property("archives_base_name") as String) + "-common"
}

// Settings is client-only. The client-only Minecraft JAR is not merged with the server JAR, so Loom adds no Fabric
// @Environment(EnvType.CLIENT) annotations to it: javac then has no reference to a missing Fabric class and no longer
// warns "unknown enum constant EnvType.CLIENT" (MDA1b §20.9) without any Fabric dependency or suppressed warning.
loom {
    clientOnlyMinecraftJar()
}

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")

    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    val testRunDir = layout.buildDirectory.dir("test-run")
    workingDir(testRunDir)
    doFirst { testRunDir.get().asFile.mkdirs() }
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_25
        // The module name the library has always had (META-INF/<name>.kotlin_module), on both loaders.
        moduleName = "io.github.brener_fregulia_unified-settings"
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
    // Keeps the shared code free of the EnvType warning above (and any other javac warning).
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}
