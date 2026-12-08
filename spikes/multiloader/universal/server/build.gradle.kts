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
