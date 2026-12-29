// Unified Server Paper (docs/architecture/unified-server-companion.md): an ordinary Paper plugin. Plain Java: no Loom,
// no paperweight, no Fabric, no Minecraft internals. paper-api is compile-only (Q-SC12): the server provides it.
// The protocol library is bundled into the JAR unchanged; paper-plugin.yml gives the plugin an isolated class loader,
// so its copy of unified.protocol is invisible to other plugins and theirs to it.
plugins {
    java
}

// A port whose Minecraft release has a stable Paper build has its own version and Paper API (gradle.properties). The
// others still compile this module for the universal JAR, whose loader refuses every Paper release not listed there.
val paperMinecraft = rootProject.extra["paperMinecraft"] as String
val targetSuffix = if (paperMinecraft == "26.3") "" else "_" + paperMinecraft.replace('.', '_')
version = property("mod_version$targetSuffix") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") { name = "PaperMC" }
}

/** The protocol and update libraries, unpacked into the plugin JAR (no transitive dependencies: they have none). */
val bundled: Configuration by configurations.creating {
    isTransitive = false
}

/**
 * SA4 (A2, PO 2026-12-19): the Shulker Access adapter (Paper internals, plugins/paper-shulker) and the one engine it
 * attaches (server/common, vanilla classes only), packed into the Paper JAR next to the protocol. Only the adapter's
 * package may use Paper's internals; verifyDist enforces it.
 */
val shulkerBundled: Configuration by configurations.creating {
    isTransitive = false
}

@Suppress("UNCHECKED_CAST")
val minecraftProject = rootProject.extra["minecraftProject"] as (String) -> ProjectDependency

dependencies {
    compileOnly("io.papermc.paper:paper-api:${property("paper_api_version$targetSuffix")}")
    implementation(project(":libs:protocol"))
    bundled(project(":libs:protocol"))
    implementation(project(":libs:updates")) // UPD2: signed manifest verification and the opt-in check
    bundled(project(":libs:updates"))
    // Referenced only after the running build is qualified (PaperRuntime); its own classes use Paper's internals.
    compileOnly(project(":plugins:paper-shulker", "apiElements"))
    // Explicit: paperweight also publishes a "reobf" variant, which 26.x never uses.
    shulkerBundled(project(":plugins:paper-shulker", "runtimeElements"))
    shulkerBundled(minecraftProject(":server:common")) // Paper runs Mojang's names on every target

    testImplementation("io.papermc.paper:paper-api:${property("paper_api_version$targetSuffix")}")
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Paper's public API tells the trial spawner timer since 1.21.4; without it that provider is not offered.
val spawnerTimer = paperMinecraft !in setOf("1.21.3", "1.21.1", "1.21")
sourceSets.main {
    java.srcDir(if (spawnerTimer) "src/timer/java" else "src/noTimer/java")
    java.srcDir(if (paperMinecraft in setOf("1.21.1", "1.21")) "src/playerRange/java" else "src/range/java")
    java.srcDir(if (paperMinecraft == "1.21") "src/noBrewTotal/java" else "src/brewTotal/java")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-classfile", "-Werror"))
}

tasks.processResources {
    val version = project.version.toString()
    val api = paperMinecraft
    inputs.property("version", version)
    inputs.property("api", api)
    filesMatching("paper-plugin.yml") {
        expand("version" to version, "api" to api)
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
        exclude("META-INF/**") // this JAR carries its own license texts
    }
    // SA4: classes only; the engine's fabric.mod.json and any other descriptor never enter a Paper JAR.
    from(shulkerBundled.elements.map { jars -> jars.map { archives.zipTree(it.asFile) } }) {
        include("unified/server/paper/shulker/**", "unified/server/common/shulker/**")
    }
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

// SC4.1: development-only benchmark plugin, run inside a real Paper server by :tests:server-runtime:runPaperBenchmark.
// Compiled against main (same package, same class loader once packed), never part of the production JAR or dist/.
val benchmark: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}

dependencies {
    "benchmarkCompileOnly"("io.papermc.paper:paper-api:${property("paper_api_version$targetSuffix")}")
}

tasks.named<ProcessResources>("processBenchmarkResources") {
    val version = project.version.toString()
    val api = paperMinecraft
    inputs.property("version", version)
    inputs.property("api", api)
    filesMatching("paper-plugin.yml") {
        expand("version" to version, "api" to api)
    }
}

/** The benchmark plugin: production classes, benchmark classes and the protocol library, one class loader. */
val benchmarkJar by tasks.registering(Jar::class) {
    description = "Builds the development-only Unified Server Paper benchmark plugin (SC4.1)."
    archiveBaseName = "unified-server-paper-benchmark"
    destinationDirectory = layout.buildDirectory.dir("benchmark-libs")
    val archives = objects.newInstance<Archives>().operations
    from(sourceSets.main.get().output.classesDirs)
    from(benchmark.output)
    from(bundled.elements.map { jars -> jars.map { archives.zipTree(it.asFile) } }) {
        exclude("META-INF/MANIFEST.MF", "META-INF/LICENSE*", "META-INF/NOTICE*")
    }
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

// SC4.1: offline benchmark of the adapter (no server, no EULA): Paper API's real StandardMessenger, the production
// adapter classes and a fake world. Development only; not in any JAR. Report: build/adapter-benchmark/.
val adapterBenchmark: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + benchmark.output
    runtimeClasspath += sourceSets.main.get().output + benchmark.output
}

dependencies {
    "adapterBenchmarkImplementation"("io.papermc.paper:paper-api:${property("paper_api_version$targetSuffix")}")
    "adapterBenchmarkImplementation"(project(":libs:protocol"))
}

val paperApiVersion = property("paper_api_version$targetSuffix").toString()
tasks.register<JavaExec>("runAdapterBenchmark") {
    group = "verification"
    description = "Runs the SC4.1 offline benchmark of the Paper adapter (fake world, no server)."
    classpath = adapterBenchmark.runtimeClasspath
    mainClass = "unified.server.paper.AdapterBenchmark"
    jvmArgs("-Xms2G", "-Xmx2G")
    systemProperty("unified.bench.paperApi", paperApiVersion)
    args(layout.buildDirectory.dir("adapter-benchmark").get().asFile.absolutePath)
}

// The protocol's interoperability vectors, shared with the library and the Fabric companion (test only).
sourceSets.test {
    resources.srcDir(rootProject.layout.projectDirectory.dir("libs/protocol/src/test/resources"))
}

tasks.test {
    useJUnitPlatform()
    systemProperty("unified.test.minecraft", paperMinecraft) // what each Paper API can tell differs
}

// A legacy target without a stable Paper build has no Paper JAR; the current release's API needs a newer Java there.
if (rootProject.extra["legacy"] as Boolean && !(rootProject.extra["paperTarget"] as Boolean)) {
    tasks.configureEach { enabled = false }
}
