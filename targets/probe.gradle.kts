// Shared setup of every MV1 anchor project, applied after its loader plugin: the target's pins from the catalog
// (gradle.properties, keyed by the parent project name: mc26_4, mc1_21_11), the Java floor of that Minecraft release,
// and the source directories. Sources are shared, never copied:
//   ../libs/core            plain Java (configuration, Sound Control rules), Java 21 floor, every target and loader
//   probe/core              plain probe logic (configuration round trip, report)
//   probe/minecraft         Minecraft-facing probe code and Mixins, one source set for both eras while their APIs agree
//   probe/era-<era>         the few calls whose API differs between the families (catalog key <target>.era)
//   probe/<loader>          the loader entry point and descriptor, shared by both eras
val target = project.parent!!.name
val loader = project.name
fun pin(key: String): String = providers.gradleProperty("$target.$key").get()

group = "io.github.brener_fregulia.mv1"
version = "0.0.0-mv1probe+$target"

extensions.configure<BasePluginExtension> { archivesName = "unified-mv1probe-$target-$loader" }

extensions.configure<JavaPluginExtension> {
    // One JDK (25) compiles every target; --release enforces each target's Java floor.
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = pin("java").toInt()
    options.encoding = "UTF-8"
}

val probe = rootProject.layout.projectDirectory.dir("probe")
extensions.configure<SourceSetContainer> {
    named("main") {
        java.srcDir(rootProject.file("../libs/core/src/main/java"))
        java.srcDir(probe.dir("core/java"))
        java.srcDir(probe.dir("minecraft/java"))
        java.srcDir(probe.dir("era-${pin("era")}/java"))
        java.srcDir(probe.dir("$loader/java"))
        resources.srcDir(probe.dir("minecraft/resources"))
        resources.srcDir(probe.dir("$loader/resources"))
    }
}

tasks.named<ProcessResources>("processResources") {
    val props = mapOf(
        "version" to project.version.toString(),
        "minecraft" to pin("minecraft"),
        "java" to pin("java"),
        "target" to target,
        "fabric_loader" to pin("fabric_loader"),
        "neoforge" to pin("neoforge"),
    )
    inputs.properties(props)
    filesMatching(listOf("fabric.mod.json", "META-INF/neoforge.mods.toml", "unified_mv1probe.mixins.json")) {
        expand(props)
    }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
tasks.withType<Jar>().configureEach {
    duplicatesStrategy = DuplicatesStrategy.FAIL
}
