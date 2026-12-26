import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile

// R4-S1: the universal Unified Server JAR, unified-server-<version>.jar (docs/architecture/unified-server-companion.md
// §22). Assembly only, no sources of its own: the production Unified Server Fabric JAR (its classes, fabric.mod.json,
// Loom manifest and the nested protocol and companion-core libraries, unchanged), the NeoForge adapter with its
// descriptor and jar-in-jar list over the same libraries, the Unified Server Paper classes,
// the GPL-3.0 texts and descriptor license of a JAR with a Paper part (Q-REL2), a paper-plugin.yml with the Q-U6 library loader, the nested-library integrity manifest and the validated-platform
// list. The separate Fabric and Paper JARs stay as fallback artifacts. Duplicates fail; the archive is reproducible.
plugins {
    base
}

val fabricProject = project(":mods:server")
val paperProject = project(":plugins:paper")
evaluationDependsOn(fabricProject.path)
evaluationDependsOn(paperProject.path)

val minecraft = project.extra["clientMinecraft"] as String
version = fabricProject.version
group = providers.gradleProperty("maven_group").get()

// One server product version: both companions must carry it wherever a Paper JAR is built.
val paperPort = rootProject.extra["paperTarget"] as Boolean
if (paperPort) {
    require(paperProject.version == fabricProject.version) {
        "Unified Server Fabric (${fabricProject.version}) and Paper (${paperProject.version}) versions differ"
    }
}

/** Minecraft releases each platform of this artifact is validated on (Q-VER2). 26.1.2 is built but has not run on a
 * real Paper server yet, so the loader refuses it. */
val validatedPaper = if (minecraft in setOf("26.3", "26.2")) minecraft else ""

val neoforgeProject = project(":server:neoforge")
evaluationDependsOn(neoforgeProject.path)
val neoforgeMain = neoforgeProject.the<SourceSetContainer>()["main"]
val owner = group.toString()

val fabricJar = fabricProject.tasks.named<Jar>("jar")
val paperMain = paperProject.the<SourceSetContainer>()["main"]
/** SA4: the Paper Shulker Access adapter (Paper internals); the engine it attaches is the nested companion core. */
val paperShulkerProject = project(":plugins:paper-shulker")
evaluationDependsOn(paperShulkerProject.path)
val paperShulkerMain = paperShulkerProject.the<SourceSetContainer>()["main"]

/**
 * Platforms that load each nested library: the protocol and the update check (UPD2) everywhere; the Minecraft-based core on Fabric and (SA4) on
 * Paper, whose Shulker Access adapter attaches its engine. Paper loads it only into the plugin's own class loader.
 */
val libraryPlatforms = mapOf("unified-protocol-" to "fabric,neoforge,paper", "unified-updates-" to "fabric,neoforge,paper",
    "unified-server-common-" to "fabric,neoforge,paper")

val universalMetadata by tasks.registering {
    description = "Writes the nested-library integrity manifest, the validated platforms and paper-plugin.yml."
    val input = fabricJar.flatMap { it.archiveFile }
    val out = layout.buildDirectory.dir("universal-metadata")
    val template = layout.projectDirectory.file("src/main/resources/paper-plugin.yml")
    val ver = version.toString()
    val target = minecraft
    val paper = validatedPaper
    val api = rootProject.extra["paperMinecraft"] as String
    val rules = libraryPlatforms.toMap()
    val group = owner
    val neoDescriptor = neoforgeProject.layout.buildDirectory.file("resources/main/META-INF/neoforge.mods.toml").get()
    dependsOn(neoforgeProject.tasks.named("processResources"))
    inputs.file(input)
    inputs.file(template)
    inputs.file(neoDescriptor)
    inputs.property("version", ver)
    inputs.property("minecraft", target)
    inputs.property("paper", paper)
    inputs.property("api", api)
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile
        dir.deleteRecursively()
        val jarJar = mutableListOf<Map<String, Any>>()
        val lines = mutableListOf("# Unified Server nested libraries (R4-S1, Q-U6): sha256 length name platforms")
        ZipFile(input.get().asFile).use { zip ->
            zip.entries().asSequence().filter { it.name.startsWith("META-INF/jars/") && !it.isDirectory }
                .sortedBy { it.name }.forEach { entry ->
                    val name = entry.name.removePrefix("META-INF/jars/")
                    val platforms = rules.entries.firstOrNull { name.startsWith(it.key) }?.value
                        ?: throw GradleException("no platform rule for nested library $name")
                    val bytes = zip.getInputStream(entry).use { it.readAllBytes() }
                    val sha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
                    lines += "$sha ${bytes.size} $name $platforms"
                    val (artifact, number) = Regex("""([a-z-]+)-(\d.*)\.jar""").matchEntire(name)?.destructured
                        ?: throw GradleException("unexpected nested library name $name")
                    jarJar += mapOf("identifier" to mapOf("group" to group, "artifact" to artifact),
                        "version" to mapOf("range" to "[$number,)", "artifactVersion" to number),
                        "path" to entry.name, "isObfuscated" to false)
                }
        }
        val meta = dir.resolve("META-INF/unified").apply { mkdirs() }
        // NeoForge's jar-in-jar list over the same nested libraries.
        dir.resolve("META-INF/jarjar").apply { mkdirs() }.resolve("metadata.json")
            .writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(mapOf("jars" to jarJar))) + "\n")
        // Q-REL2: as for the Fabric descriptor below.
        val neo = neoDescriptor.asFile.readText()
        val neoLicense = "license = \"Apache-2.0\""
        require(neo.split(neoLicense).size == 2) { "neoforge.mods.toml must declare its license exactly once" }
        dir.resolve("META-INF/neoforge.mods.toml").writeText(neo.replace(neoLicense, "license = \"GPL-3.0-only\""))
        meta.resolve("server-libraries.txt").writeText(lines.joinToString("\n", postfix = "\n"))
        meta.resolve("server-platforms.properties").writeText(
            "# Minecraft releases each platform of this artifact is validated on (R4-S1, Q-VER2)\n" +
                "fabric.minecraft=$target\nneoforge.minecraft=\npaper.minecraft=$paper\n")
        // Q-REL2: this JAR as a whole is GPL-3.0-only, so its Fabric descriptor says so.
        ZipFile(input.get().asFile).use { zip ->
            val descriptor = zip.getInputStream(zip.getEntry("fabric.mod.json")).use { it.readAllBytes().decodeToString() }
            val apache = Regex("\"license\"\\s*:\\s*\"Apache-2\\.0\"")
            require(apache.findAll(descriptor).count() == 1) { "fabric.mod.json must declare its license exactly once" }
            dir.resolve("fabric.mod.json").writeText(descriptor.replace(apache, "\"license\": \"GPL-3.0-only\""))
        }
        dir.resolve("paper-plugin.yml").writeText(template.asFile.readText().replace("\${version}", ver).replace("\${api}", api))
    }
}

/** The Fabric JAR's Loom manifest, kept as the universal JAR's manifest. */
val fabricManifest by tasks.registering(Copy::class) {
    from(fabricJar.map { zipTree(it.archiveFile) }) { include("META-INF/MANIFEST.MF") }
    into(layout.buildDirectory.dir("fabric-manifest"))
}

val universalJar by tasks.registering(Jar::class) {
    group = "build"
    description = "The universal Unified Server JAR (Fabric, NeoForge and Paper)."
    archiveBaseName = "unified-server"
    destinationDirectory = layout.buildDirectory.dir("libs")
    dependsOn(fabricManifest)
    from(fabricJar.map { zipTree(it.archiveFile) }) {
        exclude("META-INF/MANIFEST.MF", "META-INF/LICENSE", "META-INF/NOTICE", "fabric.mod.json")
    }
    from(rootProject.layout.projectDirectory.dir("gradle/licensing/gpl"))
    from(neoforgeMain.output.classesDirs)
    from(paperMain.output.classesDirs)
    from(paperShulkerMain.output.classesDirs)
    from(universalMetadata)
    duplicatesStrategy = DuplicatesStrategy.FAIL
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    manifest {
        from(layout.buildDirectory.file("fabric-manifest/META-INF/MANIFEST.MF"))
        attributes("Implementation-Title" to "unified-server", "Implementation-Version" to version)
    }
}

tasks.assemble { dependsOn(universalJar) }
