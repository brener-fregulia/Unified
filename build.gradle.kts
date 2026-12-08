// Project Unified: an aggregator for independent Fabric mods (docs/architecture/monorepo.md).
// Loom is declared once here so all modules share one plugin classloader; each module applies it itself.
plugins {
    base
    id("net.fabricmc.fabric-loom") apply false
    id("org.jetbrains.kotlin.jvm") apply false
    id("net.neoforged.moddev") apply false
}

// ---- dist/: the production JARs of every module, collected by the root build ----

/**
 * Resolves exactly one artifact per listed module: its runtime JAR variant (the `jar` task output), without
 * transitive dependencies, so sources, fixtures, tests and third-party libraries never appear. Gradle derives the
 * producing tasks from this configuration, so only the listed modules' JARs are built for it.
 */
fun Configuration.productionJars() {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
    }
}

val distJars: Configuration by configurations.creating { productionJars() }

/** Server-side companions: collected apart, in dist/server/, so they are never mistaken for client mods. */
val distServerJars: Configuration by configurations.creating { productionJars() }

dependencies {
    distJars(project(":mods:qol"))
    distJars(project(":mods:optimizations"))
    // The library also travels nested inside each mod; this copy is for inspection, not for installing.
    distJars(project(":libs:settings:fabric"))
    // Unified Server Fabric and Unified Server Paper; the protocol library travels inside each (no separate download).
    distServerJars(project(":mods:server"))
    distServerJars(project(":plugins:paper"))
}

/**
 * Copies the JARs unchanged into dist/ (client mods and the library) and dist/server/ (server companions); Sync
 * removes anything else in both, e.g. JARs of older versions.
 */
val collectJars by tasks.registering(Sync::class) {
    group = "build"
    description = "Collects the production JARs of all Unified modules into dist/ and dist/server/."
    from(distJars)
    from(distServerJars) {
        into("server")
    }
    into(layout.projectDirectory.dir("dist"))
    // Always sync: Gradle's up-to-date check does not notice files added to dist/ by hand, and the copy is small.
    outputs.upToDateWhen { false }
    finalizedBy(verifyDist)
}

// ---- R1a packaging guard: gradle/verification/ArchiveVerifier.java checks dist/ against explicit contracts ----

// The contracts below read the subprojects' source sets, so evaluate them first.
subprojects.forEach { evaluationDependsOn(it.path) }

fun Project.sourceSets() = extensions.getByType<SourceSetContainer>()

/** A source set's output directories (classes of every language, processed resources). */
fun SourceSet.outputDirs(): List<File> = output.classesDirs.files.toList() + listOfNotNull(output.resourcesDir)

/** Main output of the listed projects: what a production JAR may contain. */
fun mainOutputs(vararg paths: String): FileCollection =
    files(paths.map { project(it).sourceSets()["main"].output })

fun fromArgs(vararg paths: String): List<String> =
    paths.flatMap { project(it).sourceSets()["main"].outputDirs() }.flatMap { listOf("--from", it.path) }

/**
 * Output directories of every non-production source set (tests, game tests, fixtures, benchmarks, probes) and of the
 * runtime-test projects. Not task inputs, so nothing extra is compiled: when they exist, a class from them is reported
 * as development content by name; the guarantee itself is the provenance rule (`--from`).
 */
val developmentOutputArgs: List<String> = subprojects.filter { it.extensions.findByType<SourceSetContainer>() != null }
    .flatMap { p ->
        p.sourceSets().filter { it.name != "main" || p.path.startsWith(":tests:") }
            .flatMap { s -> s.outputDirs().map { listOf("--forbid-from", "${p.path}:${s.name}=${it.path}") } }
    }.flatten()

/** The production contract of dist/ (current per-mod layout; the universal layout of Q-U3 comes with R1). */
val distContract: List<String> = buildList {
    addAll(listOf("--dir", layout.projectDirectory.dir("dist").asFile.path))
    listOf("unified-qol-*.jar", "unified-optimizations-*.jar", "unified-settings-*.jar",
        "server/unified-server-fabric-*.jar", "server/unified-server-paper-*.jar").forEach { addAll(listOf("--expect", it)) }
    addAll(developmentOutputArgs)
    val clientOnly = listOf("--forbid-prefix", "unified/server/", "--forbid", "paper-plugin.yml", "--forbid", "plugin.yml")
    val serverOnly = listOf("--forbid-reference", "net/minecraft/client/", "--forbid-reference", "com/mojang/blaze3d/",
        "--forbid-prefix", "unified/qol/", "--forbid-prefix", "unified/optimizations/", "--forbid-prefix", "unified/settings/")
    // Client mods. Kotlin-compiled classes are production classes until R2; the Kotlin runtime itself never is.
    addAll(listOf("--jar", "unified-qol-*.jar", "--mod-id", "qol_unified",
        "--nested", "unified-settings-*.jar", "--nested", "unified-protocol-*.jar") + fromArgs(":mods:qol") + clientOnly)
    addAll(listOf("--jar", "unified-optimizations-*.jar", "--mod-id", "unified_optimizations",
        "--nested", "unified-settings-*.jar") + fromArgs(":mods:optimizations") + clientOnly)
    // The standalone Settings copy (inspection only).
    addAll(listOf("--jar", "unified-settings-*.jar", "--mod-id", "unified_settings") +
        fromArgs(":libs:settings:fabric") + clientOnly)
    // Server companions: the Fabric mod nests the protocol; the Paper plugin bundles it unpacked.
    addAll(listOf("--jar", "server/unified-server-fabric-*.jar", "--mod-id", "unified_server",
        "--nested", "unified-protocol-*.jar", "--forbid-prefix", "unified/server/paper/", "--forbid", "paper-plugin.yml") +
        fromArgs(":mods:server") + serverOnly)
    addAll(listOf("--jar", "server/unified-server-paper-*.jar", "--paper-main", "unified.server.paper.UnifiedServerPaper",
        "--require", "unified/protocol/server/CompanionEndpoint.class", "--forbid", "fabric.mod.json",
        "--forbid", "META-INF/neoforge.mods.toml") + fromArgs(":plugins:paper", ":libs:protocol") + serverOnly)
}

val verifierDir = layout.projectDirectory.dir("gradle/verification")
val verifierJava = project(":libs:protocol").extensions.getByType<JavaToolchainService>()
    .launcherFor { languageVersion = JavaLanguageVersion.of(25) }.map { it.executablePath.asFile.path }

/**
 * Checks what collectJars produced against [distContract]: exactly the expected JARs, every file of each JAR produced
 * by its production source sets (so no test, game-test, fixture, benchmark or probe class or Mixin configuration),
 * descriptors, entry points, Mixin configurations and classes, nested libraries, no platform or Kotlin runtime classes,
 * no duplicate entries, server JARs free of client code. Rules: docs/development/packaging-guard.md.
 */
val verifyDist by tasks.registering(Exec::class) {
    group = "verification"
    description = "Verifies the contents of dist/."
    inputs.files(mainOutputs(":mods:qol", ":mods:optimizations", ":libs:settings:fabric", ":mods:server",
        ":plugins:paper", ":libs:protocol"))
    inputs.dir(verifierDir)
    inputs.dir(layout.projectDirectory.dir("dist"))
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.file("ArchiveVerifier.java").asFile.path) + distContract)
    doLast { logger.lifecycle("dist/ verified") }
}

/**
 * Negative tests of the guard: copies dist/ to a temporary directory, breaks one rule at a time (development class,
 * stray Mixin configuration, duplicate entry, unexpected file, ...) and requires verifyDist's contract to reject each
 * copy; dist/ itself is never touched and the copies are deleted afterwards.
 */
val verifyDistNegative by tasks.registering(Exec::class) {
    group = "verification"
    description = "Checks that the dist/ contract rejects broken copies of the real artifacts."
    dependsOn(verifyDist)
    inputs.dir(verifierDir)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.file("ArchiveVerifierTest.java").asFile.path, "dist",
        layout.buildDirectory.dir("tmp/verifyDistNegative").get().asFile.path) + distContract)
}

tasks.build {
    dependsOn(collectJars)
}

tasks.clean {
    delete(layout.projectDirectory.dir("dist"))
}
