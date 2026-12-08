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
