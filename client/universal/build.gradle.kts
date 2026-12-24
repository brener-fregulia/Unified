import java.util.zip.ZipFile

// R4 (Q-U1, Q-U5): the universal Unified Client JAR, unified-client-<version>.jar, for Fabric and NeoForge. Assembly
// only, no sources of its own: the production Fabric JAR (shared classes, Fabric adapter, nested libraries, unchanged)
// and the NeoForge adapter's own classes, descriptor and Mixin configuration. Each loader reads its own descriptor and
// enters only its own adapter. The nested libraries exist once, in META-INF/jars, which NeoForge's jar-in-jar list
// points at. Duplicates fail; the archive is reproducible. Design: docs/discovery/universal-jar-feasibility.md.
plugins {
    base
}

val fabricProject = project(":client:fabric")
val neoforgeProject = project(":client:neoforge")
evaluationDependsOn(fabricProject.path)
evaluationDependsOn(neoforgeProject.path)

version = fabricProject.version
group = providers.gradleProperty("maven_group").get()
require(neoforgeProject.version == fabricProject.version) { "The client adapters' versions differ" }

val fabricJar = fabricProject.tasks.named<Jar>("jar")
val neoforgeMain = neoforgeProject.the<SourceSetContainer>()["main"]

/** NeoForge's jar-in-jar list over the Fabric JAR's nested libraries. */
val jarJarList by tasks.registering {
    val input = fabricJar.flatMap { it.archiveFile }
    val out = layout.buildDirectory.dir("jarjar")
    val owner = group.toString()
    inputs.file(input)
    inputs.property("group", owner)
    outputs.dir(out)
    doLast {
        val libraries = ZipFile(input.get().asFile).use { zip ->
            zip.entries().asSequence().map { it.name }.filter { it.startsWith("META-INF/jars/") && it.endsWith(".jar") }
                .sorted().toList()
        }
        require(libraries.isNotEmpty()) { "no nested library in the Fabric JAR" }
        val jars = libraries.map { path ->
            val (artifact, version) = Regex("""META-INF/jars/([a-z-]+)-(\d.*)\.jar""").matchEntire(path)?.destructured
                ?: throw GradleException("unexpected nested library name $path")
            mapOf("identifier" to mapOf("group" to owner, "artifact" to artifact),
                "version" to mapOf("range" to "[$version,)", "artifactVersion" to version),
                "path" to path, "isObfuscated" to false)
        }
        out.get().asFile.resolve("META-INF/jarjar").apply { mkdirs() }.resolve("metadata.json")
            .writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(mapOf("jars" to jars))) + "\n")
    }
}

/** Loom's manifest as a file: Jar.manifest cannot read inside an archive that a task has yet to build. */
val fabricManifest by tasks.registering(Sync::class) {
    from(fabricJar.map { zipTree(it.archiveFile) }) { include("META-INF/MANIFEST.MF") }
    into(layout.buildDirectory.dir("fabric-manifest"))
    includeEmptyDirs = false
}

val universalJar by tasks.registering(Jar::class) {
    group = "build"
    description = "The universal Unified Client JAR (Fabric and NeoForge)."
    archiveBaseName = "unified-client"
    destinationDirectory = layout.buildDirectory.dir("libs")
    val fabric = fabricJar.map { zipTree(it.archiveFile) }
    from(fabric) { exclude("META-INF/MANIFEST.MF") }
    from(neoforgeMain.output)
    from(jarJarList)
    // Loom's manifest (its Mixin compatibility attributes are Fabric Loader's); NeoForge needs none of its own.
    dependsOn(fabricManifest)
    manifest.from(layout.buildDirectory.file("fabric-manifest/META-INF/MANIFEST.MF"))
    duplicatesStrategy = DuplicatesStrategy.FAIL
    includeEmptyDirs = false
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.assemble { dependsOn(universalJar) }
