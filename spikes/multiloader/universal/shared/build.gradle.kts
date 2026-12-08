// Plain-Java library shared by the universal client and server JARs (stands in for libs/protocol). Nested once in
// each universal JAR under META-INF/jars/ and referenced by both fabric.mod.json ("jars") and
// META-INF/jarjar/metadata.json, so Fabric and NeoForge read the same physical nested file.
plugins {
    `java-library`
}

version = providers.gradleProperty("universal_version").get()

tasks.processResources {
    val props = mapOf("version" to project.version.toString())
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}

tasks.jar {
    archiveBaseName = "uspike-shared"
    manifest { attributes("Automatic-Module-Name" to "unified.uspike.shared") }
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
