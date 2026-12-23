import java.security.MessageDigest
import java.util.HexFormat
import java.util.zip.ZipFile

// R4-S1: the universal Unified Server JAR, unified-server-<version>.jar (docs/architecture/unified-server-companion.md
// §22). Assembly only, no sources of its own: the production Unified Server Fabric JAR (its classes, fabric.mod.json,
// Loom manifest and the nested protocol and companion-core libraries, unchanged), the Unified Server Paper classes,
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

// One server product version: on 26.3 both companions must carry it (the Paper fallback is 26.3 only).
if (minecraft == "26.3") {
    require(paperProject.version == fabricProject.version) {
        "Unified Server Fabric (${fabricProject.version}) and Paper (${paperProject.version}) versions differ"
    }
}

/** Minecraft releases each platform of this artifact is validated on (Q-VER2). Paper 26.4 has no stable build. */
val validatedPaper = if (minecraft == "26.3") "26.3" else ""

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
val libraryPlatforms = mapOf("unified-protocol-" to "fabric,paper", "unified-updates-" to "fabric,paper",
    "unified-server-common-" to "fabric,paper")

val universalMetadata by tasks.registering {
    description = "Writes the nested-library integrity manifest, the validated platforms and paper-plugin.yml."
    val input = fabricJar.flatMap { it.archiveFile }
    val out = layout.buildDirectory.dir("universal-metadata")
    val template = layout.projectDirectory.file("src/main/resources/paper-plugin.yml")
    val ver = version.toString()
    val target = minecraft
    val paper = validatedPaper
    val rules = libraryPlatforms.toMap()
    inputs.file(input)
    inputs.file(template)
    inputs.property("version", ver)
    inputs.property("minecraft", target)
    inputs.property("paper", paper)
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile
        dir.deleteRecursively()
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
                }
        }
        val meta = dir.resolve("META-INF/unified").apply { mkdirs() }
        meta.resolve("server-libraries.txt").writeText(lines.joinToString("\n", postfix = "\n"))
        meta.resolve("server-platforms.properties").writeText(
            "# Minecraft releases each platform of this artifact is validated on (R4-S1, Q-VER2)\n" +
                "fabric.minecraft=$target\npaper.minecraft=$paper\n")
        // Q-REL2: this JAR as a whole is GPL-3.0-only, so its Fabric descriptor says so.
        ZipFile(input.get().asFile).use { zip ->
            val descriptor = zip.getInputStream(zip.getEntry("fabric.mod.json")).use { it.readAllBytes().decodeToString() }
            val apache = Regex("\"license\"\\s*:\\s*\"Apache-2\\.0\"")
            require(apache.findAll(descriptor).count() == 1) { "fabric.mod.json must declare its license exactly once" }
            dir.resolve("fabric.mod.json").writeText(descriptor.replace(apache, "\"license\": \"GPL-3.0-only\""))
        }
        dir.resolve("paper-plugin.yml").writeText(template.asFile.readText().replace("\${version}", ver))
    }
}

/** The Fabric JAR's Loom manifest, kept as the universal JAR's manifest. */
val fabricManifest by tasks.registering(Copy::class) {
    from(fabricJar.map { zipTree(it.archiveFile) }) { include("META-INF/MANIFEST.MF") }
    into(layout.buildDirectory.dir("fabric-manifest"))
}

val universalJar by tasks.registering(Jar::class) {
    group = "build"
    description = "The universal Unified Server JAR (Fabric and Paper; NeoForge and Forge adapters join later)."
    archiveBaseName = "unified-server"
    destinationDirectory = layout.buildDirectory.dir("libs")
    dependsOn(fabricManifest)
    from(fabricJar.map { zipTree(it.archiveFile) }) {
        exclude("META-INF/MANIFEST.MF", "META-INF/LICENSE", "META-INF/NOTICE", "fabric.mod.json")
    }
    from(rootProject.layout.projectDirectory.dir("gradle/licensing/gpl"))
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
