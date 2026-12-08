// Assembles the ONE universal server JAR of the R0.1 spike (build strategy B): the platform-neutral core and the
// shared server Mixin (:universal:server-common), the Fabric, NeoForge and Paper adapters (each compiled against its
// own platform only), the three platform descriptors and the shared library nested once (META-INF/jars/, read by
// Fabric and NeoForge directly and extracted by the Paper loader). Duplicates fail; the archive is reproducible.
plugins {
    base
}

version = providers.gradleProperty("universal_version").get()

val common = project(":universal:server-common")
val fabric = project(":universal:server-fabric")
val neoforge = project(":universal:server-neoforge")
val paper = project(":universal:server-paper")
listOf(common, fabric, neoforge, paper).forEach { evaluationDependsOn(it.path) }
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
    filesMatching(listOf("fabric.mod.json", "paper-plugin.yml", "META-INF/neoforge.mods.toml",
            "META-INF/jarjar/metadata.json")) {
        expand(props)
    }
    into(layout.buildDirectory.dir("descriptors"))
}

val universalJar by tasks.registering(Jar::class) {
    group = "build"
    description = "The single universal server JAR (Fabric, NeoForge and Paper)."
    archiveBaseName = "unified-uspike-server"
    destinationDirectory = layout.buildDirectory.dir("libs")
    from(mainOf(common).output)
    from(mainOf(fabric).output.classesDirs)
    from(mainOf(neoforge).output.classesDirs)
    from(mainOf(paper).output.classesDirs)
    from(descriptors)
    from(sharedJar) { into("META-INF/jars") }
    duplicatesStrategy = DuplicatesStrategy.FAIL
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    manifest { attributes("Implementation-Title" to "unified-uspike-server", "Implementation-Version" to version) }
}

tasks.assemble { dependsOn(universalJar) }

// ---- R1a packaging guard (gradle/verification/ArchiveVerifier.java at the repository root) ----

val verifierDir = rootDir.resolve("../../gradle/verification").canonicalFile
val verifierJava = project(":universal:server-common").extensions.getByType<JavaToolchainService>()
    .launcherFor { languageVersion = JavaLanguageVersion.of(25) }.map { it.executablePath.asFile.path }
val libsDir = layout.buildDirectory.dir("libs").get().asFile.path

/** The universal server contract: everything packaged is produced by the parts' main source sets or is packaging. */
val universalContract: List<String> = buildList {
    addAll(listOf("--dir", libsDir, "--expect", "unified-uspike-server-*.jar", "--jar", "unified-uspike-server-*.jar"))
    (listOf(common, fabric, neoforge, paper).flatMap { mainOf(it).output.classesDirs.files } +
        listOfNotNull(mainOf(common).output.resourcesDir) + descriptors.get().destinationDir)
        .forEach { addAll(listOf("--from", it.path)) }
    // Three descriptors and entry points, one nested library, no client code, UI, graphics or client Mixins.
    addAll(listOf("--mod-id", "unified_userver", "--require", "fabric.mod.json", "--require", "META-INF/neoforge.mods.toml",
        "--require", "META-INF/jarjar/metadata.json", "--forbid", "plugin.yml",
        "--neoforge-mod", "unified.uspike.server.neoforge.UniversalServerNeoForge",
        "--require", "unified/uspike/server/fabric/UniversalServerFabric.class",
        "--paper-main", "unified.uspike.server.paper.UniversalServerPaper",
        "--paper-loader", "unified.uspike.server.paper.UniversalServerPaperLoader",
        "--nested", "uspike-shared-*.jar", "--forbid-prefix", "unified/uspike/client/",
        "--forbid-reference", "net/minecraft/client/", "--forbid-reference", "com/mojang/blaze3d/", "--no-client-mixins"))
}

val verifyUniversalJar by tasks.registering(Exec::class) {
    group = "verification"
    description = "Checks the universal server JAR against its packaging contract."
    dependsOn(universalJar)
    inputs.dir(verifierDir)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.resolve("ArchiveVerifier.java").path) + universalContract)
    doLast { logger.lifecycle("universal server JAR verified") }
}

/** Breaks copies of the JAR one rule at a time; each copy must be rejected (build/libs is never modified). */
val verifyUniversalJarNegative by tasks.registering(Exec::class) {
    group = "verification"
    dependsOn(verifyUniversalJar)
    inputs.dir(verifierDir)
    outputs.upToDateWhen { false }
    executable = verifierJava.get()
    args(listOf(verifierDir.resolve("ArchiveVerifierTest.java").path, "universal-server",
        layout.buildDirectory.dir("tmp/verifyUniversalJarNegative").get().asFile.path) + universalContract)
}
