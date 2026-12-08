// Assembles the ONE universal client JAR of the R0.1 spike from separately compiled parts (build strategy B):
// shared client classes (:universal:client-common, compiled against vanilla only), the Fabric adapter
// (:universal:client-fabric, compiled against Fabric) and the NeoForge adapter (:universal:client-neoforge, compiled
// against NeoForge), plus both loader descriptors, the shared and the two loader-only Mixin configurations, and the
// shared library nested once. No loader, Minecraft or Fabric API class is copied in; duplicates fail the build; the
// archive is reproducible (fixed timestamps and order), so its SHA-256 identifies it.
plugins {
    base
}

version = providers.gradleProperty("universal_version").get()

val common = project(":universal:client-common")
val fabric = project(":universal:client-fabric")
val neoforge = project(":universal:client-neoforge")
listOf(common, fabric, neoforge).forEach { evaluationDependsOn(it.path) }
fun mainOf(p: Project) = p.the<SourceSetContainer>()["main"]

val sharedJar = project(":universal:shared").tasks.named<Jar>("jar")
val nestedName = sharedJar.flatMap { it.archiveFileName }

val descriptors by tasks.registering(Copy::class) {
    val props = mapOf(
        "version" to project.version.toString(),
        "minecraft_version" to project.property("minecraft_version").toString(),
        "loader_version" to project.property("loader_version").toString(),
        "neoforge_version" to project.property("neoforge_version").toString(),
        "nested" to "META-INF/jars/" + nestedName.get(),
        "shared_version" to project(":universal:shared").version.toString(),
    )
    inputs.properties(props)
    from("src/main/resources")
    filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml", "META-INF/jarjar/metadata.json")) {
        expand(props)
    }
    into(layout.buildDirectory.dir("descriptors"))
}

val universalJar by tasks.registering(Jar::class) {
    group = "build"
    description = "The single universal client JAR (Fabric and NeoForge)."
    archiveBaseName = "unified-uspike-client"
    destinationDirectory = layout.buildDirectory.dir("libs")
    from(mainOf(common).output)
    // Adapter classes only; each adapter project contributes nothing else.
    from(mainOf(fabric).output.classesDirs)
    from(mainOf(neoforge).output.classesDirs)
    from(descriptors)
    from(sharedJar) { into("META-INF/jars") }
    duplicatesStrategy = DuplicatesStrategy.FAIL
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    manifest { attributes("Implementation-Title" to "unified-uspike-client", "Implementation-Version" to version) }
}

tasks.assemble { dependsOn(universalJar) }

// ---- R1a packaging guard (gradle/verification/ArchiveVerifier.java at the repository root) ----

val verifierDir = rootDir.resolve("../../gradle/verification").canonicalFile
val verifierJava = project(":universal:client-common").extensions.getByType<JavaToolchainService>()
    .launcherFor { languageVersion = JavaLanguageVersion.of(25) }.map { it.executablePath.asFile.path }
val libsDir = layout.buildDirectory.dir("libs").get().asFile.path

/** The universal client contract: everything packaged is produced by the parts' main source sets or is packaging. */
val universalContract: List<String> = buildList {
    addAll(listOf("--dir", libsDir, "--expect", "unified-uspike-client-*.jar", "--jar", "unified-uspike-client-*.jar"))
    (listOf(common, fabric, neoforge).flatMap { mainOf(it).output.classesDirs.files } +
        listOfNotNull(mainOf(common).output.resourcesDir) + descriptors.get().destinationDir)
        .forEach { addAll(listOf("--from", it.path)) }
    // Both loaders' descriptors and entry points, loader-only Mixin configurations, one nested library, no server.
    addAll(listOf("--mod-id", "unified_uspike", "--require", "fabric.mod.json", "--require", "META-INF/neoforge.mods.toml",
        "--require", "META-INF/jarjar/metadata.json", "--forbid", "paper-plugin.yml", "--forbid", "plugin.yml",
        "--neoforge-mod", "unified.uspike.client.neoforge.UniversalClientNeoForge",
        "--require", "unified/uspike/client/fabric/UniversalClientFabric.class",
        "--loader-only", "fabric=unified_uspike.fabric.mixins.json",
        "--loader-only", "neoforge=unified_uspike.neoforge.mixins.json",
        "--nested", "uspike-shared-*.jar", "--forbid-prefix", "unified/uspike/server/"))
}

val verifyUniversalJar by tasks.registering(Exec::class) {
    group = "verification"
    description = "Checks the universal client JAR against its packaging contract."
    dependsOn(universalJar)
    inputs.dir(verifierDir)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.resolve("ArchiveVerifier.java").path) + universalContract)
    doLast { logger.lifecycle("universal client JAR verified") }
}

/** Breaks copies of the JAR one rule at a time; each copy must be rejected (build/libs is never modified). */
val verifyUniversalJarNegative by tasks.registering(Exec::class) {
    group = "verification"
    dependsOn(verifyUniversalJar)
    inputs.dir(verifierDir)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.resolve("ArchiveVerifierTest.java").path, "universal-client",
        layout.buildDirectory.dir("tmp/verifyUniversalJarNegative").get().asFile.path) + universalContract)
}

// Comparison only (§17 of the R0.1 discovery): the same content split per loader, as MDA-R0 proposed, to measure what
// the universal JAR costs. Never a deliverable.
fun singleLoaderJar(name: String, adapter: Project, drop: List<String>) = tasks.registering(Jar::class) {
    archiveBaseName = "unified-uspike-client-$name-only"
    destinationDirectory = layout.buildDirectory.dir("compare")
    from(mainOf(common).output)
    from(mainOf(adapter).output.classesDirs)
    from(descriptors) { exclude(drop) }
    from(sharedJar) { into("META-INF/jars") }
    duplicatesStrategy = DuplicatesStrategy.FAIL
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    manifest { attributes("Implementation-Title" to "unified-uspike-client", "Implementation-Version" to version) }
}
val fabricOnlyJar by singleLoaderJar("fabric", fabric,
    listOf("META-INF/neoforge.mods.toml", "META-INF/jarjar/**", "unified_uspike.neoforge.mixins.json"))
val neoforgeOnlyJar by singleLoaderJar("neoforge", neoforge, listOf("fabric.mod.json", "unified_uspike.fabric.mixins.json"))
