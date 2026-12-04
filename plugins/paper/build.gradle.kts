// Unified Server Paper (docs/architecture/unified-server-companion.md): an ordinary Paper plugin. Plain Java: no Loom,
// no paperweight, no Fabric, no Minecraft internals. paper-api is compile-only (Q-SC12): the server provides it.
// The protocol library is bundled into the JAR unchanged; paper-plugin.yml gives the plugin an isolated class loader,
// so its copy of unified.protocol is invisible to other plugins and theirs to it.
plugins {
    java
}

version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") { name = "PaperMC" }
}

/** The protocol library's JAR, unpacked into the plugin JAR (no transitive dependencies: it has none). */
val bundled: Configuration by configurations.creating {
    isTransitive = false
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:${property("paper_api_version")}")
    implementation(project(":libs:protocol"))
    bundled(project(":libs:protocol"))

    testImplementation("io.papermc.paper:paper-api:${property("paper_api_version")}")
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-classfile", "-Werror"))
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("paper-plugin.yml") {
        expand("version" to version)
    }
}

/** Injected so the JAR task captures no script object (configuration cache). */
interface Archives {
    @get:Inject
    val operations: ArchiveOperations
}

tasks.jar {
    val archives = objects.newInstance<Archives>().operations
    from(bundled.elements.map { jars -> jars.map { archives.zipTree(it.asFile) } }) {
        exclude("META-INF/MANIFEST.MF")
    }
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

// The protocol's interoperability vectors, shared with the library and the Fabric companion (test only).
sourceSets.test {
    resources.srcDir(rootProject.layout.projectDirectory.dir("libs/protocol/src/test/resources"))
}

tasks.test {
    useJUnitPlatform()
}
