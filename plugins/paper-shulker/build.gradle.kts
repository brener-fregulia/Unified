import java.util.Properties

// SA4 (A2, approved by the PO 2026-12-19): the Paper adapter of Shulker Access, the only Unified code allowed to use
// Paper's server internals (NMS). It connects the one authoritative transaction engine of server/common (ShulkerEngine,
// VanillaStorage) to Paper; it never re-implements it. Compiled with Paper's official paperweight-userdev against the
// development bundle of the exact qualified Paper build. Its classes are packed into the Unified Server Paper JARs
// (never into a Fabric or client JAR); Minecraft, CraftBukkit and Paper classes are never bundled (verifyDist).
// Since Minecraft 26.1 the game is not obfuscated, so the compiled classes use the names Paper runs with: no
// reobfuscation step exists or is needed.
plugins {
    java
    id("io.papermc.paperweight.userdev")
}

/** The Paper product's version (one version per product, Q-R4): this module ships inside Unified Server Paper. */
val paperProduct = Properties().apply {
    rootProject.file("plugins/paper/gradle.properties").reader().use { load(it) }
}
// An obfuscated target has classes, names and a Java version of its own: the adapter is compiled against its Paper. The
// 26.x ports carry the classes of the qualified release, which refuse to attach anywhere else.
val legacy = rootProject.extra["legacy"] as Boolean
// 1.21.9 has no stable Paper build, so nothing of Paper is built there; the module keeps 26.3's versions.
val targetSuffix = if (legacy && rootProject.extra["paperTarget"] as Boolean) "_" + (rootProject.extra["paperMinecraft"] as String).replace('.', '_') else ""
version = paperProduct.getProperty("mod_version$targetSuffix")
@Suppress("UNCHECKED_CAST")
val minecraftProject = rootProject.extra["minecraftProject"] as (String) -> ProjectDependency
group = providers.gradleProperty("maven_group").get()

// Minecraft 26.x ships unobfuscated and Paper runs those names: the JAR is used as compiled, never reobfuscated
// (docs.papermc.io/paper/dev/userdev, MOJANG_PRODUCTION).
paperweight.reobfArtifactConfiguration = io.papermc.paperweight.userdev.ReobfArtifactConfiguration.MOJANG_PRODUCTION
// The tools of the bundles up to 1.21.8 read the JDK they run on and stop at Java 24: their set-up runs on Java 21.
if (rootProject.extra["paperMinecraft"] in setOf("1.21.8", "1.21.7", "1.21.6", "1.21.4", "1.21.3", "1.21.1", "1.21")) {
    paperweight.javaLauncher = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(21) }
}

dependencies {
    // Pinned: the development bundle of the one qualified build (gradle.properties here). Never a range or "+".
    paperweight.paperDevBundle(property("paper_dev_bundle$targetSuffix") as String)
    // The engine (vanilla classes only) and the protocol travel in the Paper JARs; they are provided at run time.
    compileOnly(minecraftProject(":server:common"))
    compileOnly(project(":libs:protocol"))

    testImplementation(minecraftProject(":server:common"))
    testImplementation(project(":libs:protocol"))
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-classfile", "-Werror"))
}

// The linkage audit reads class files with the JDK's own API, and only the build runs it.
tasks.compileTestJava { options.release = 25 }

tasks.test {
    useJUnitPlatform()
}

// A legacy target without a stable Paper build has no Paper JAR; the current release's API needs a newer Java there.
if (rootProject.extra["legacy"] as Boolean && !(rootProject.extra["paperTarget"] as Boolean)) {
    tasks.configureEach { enabled = false }
}
