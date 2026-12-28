// MV-Legacy (docs/architecture/multi-version-client.md, "Name table"): what an obfuscated Java 21 target needs beyond
// its adapter directories. Applied for those targets only, after every project is evaluated.
import org.gradle.jvm.toolchain.JavaToolchainService

@Suppress("UNCHECKED_CAST")
val adapters = project(":client:fabric").extra["targetAdapters"] as List<String>
/** The adapters in the target's own names: from the folder with its name table on (1.21.9 adds to 1.21.10's). */
val own = adapters.map { rootProject.file("targets/$it") }.let { all -> all.drop(all.indexOfLast { it.resolve("names.txt").isFile }) }
fun isOwn(file: File) = own.any { file.startsWith(it) }
val repository = rootProject.projectDir
val target = project(":client:fabric").extra["clientMinecraft"] as String

// The modules that name Minecraft classes; :client:common and :client:fabric share sources, which are written once.
val modules = listOf(":client:common", ":client:fabric", ":client:neoforge", ":server:common", ":mods:server", ":server:neoforge",
    ":tests:settings-runtime", ":tests:server-runtime", ":tests:recipe-viewers").map { project(it) }

for (module in modules) {
    module.tasks.withType<ProcessResources>().configureEach {
        filesMatching("*.mixins.json") { filter { it.replace("\"JAVA_25\"", "\"JAVA_21\"") } }
        // Mixins only some targets need (1.21.10: no gizmos; 1.21.9: no world render events in Fabric API).
        for (extra in listOf("LevelExtractionMixin", "WorldQuadsMixin")) {
            if (own.any { it.resolve("client/java/unified/qol/mixin/$extra.java").isFile }) {
                filesMatching("qol_unified.mixins.json") {
                    filter { it.replace("\"ZoomMouseMixin\"", "\"$extra\",\n    \"ZoomMouseMixin\"") }
                }
            }
        }
        filesMatching("fabric.mod.json") { filter { it.replace("\"java\": \">=25\"", "\"java\": \">=21\"") } }
    }
}

// The shared sources use JSpecify's @Nullable, which Minecraft brings only since 1.21.11. 1.21.10 compiles against the
// same version and never packages it; an annotation whose class is missing at run time is ignored.
if ("mc1_21_10" in adapters) {
    for (module in modules) {
        module.extensions.getByType<SourceSetContainer>().forEach { set ->
            module.dependencies.add(set.compileOnlyConfigurationName, "org.jspecify:jspecify:1.0.0")
        }
    }
}

// The target's own adapters are written in its names already; everything else goes through its name table.
// client/fabric/build.gradle.kts does not register the JEI plugin on 1.21.10; its API lacks what the plugin implements.
if ("mc1_21_10" in adapters) {
    project(":client:fabric").extensions.getByType<SourceSetContainer>()["main"].java
        .exclude("unified/client/fabric/UnifiedJeiPlugin.java", "unified/client/fabric/EraJei.java")
}
val sourceSets = modules.flatMap { module -> module.extensions.getByType<SourceSetContainer>().map { module to it } }
// client/forge and server/forge are builds of their own, which compile these copies of their sources. Forge's client
// game tests are 26.3 only; their facade declares Fabric API's own names.
val forge = listOf("client/forge/src/main", "client/forge/src/era26_1/java/unified/client/forge/mixin", "client/forge/src/runtimeTest", "server/forge/src/main",
    "server/forge/src/era26_1", "server/forge/src/gametest").flatMap { fileTree(rootProject.file(it)) { include("**/*.java") }.files }
val shared = (sourceSets.flatMap { (_, set) -> set.java.files } + forge).toSortedSet().filterNot(::isOwn)
val renamed = layout.projectDirectory.dir("build/$target/names")
val applyNames by tasks.registering(Exec::class) {
    group = "build"
    description = "Writes the shared sources with the names Minecraft $target uses."
    dependsOn("verifyNameTable")
    val tool = file("gradle/names/NameTable.java")
    val table = own.first().resolve("names.txt")
    val list = file("build/$target/names.list")
    val out = renamed.asFile
    val paths = shared.map { it.relativeTo(repository).invariantSeparatorsPath }
    val classes = rootProject.extra["legacyClasses"] as FileCollection
    inputs.files(tool, table, shared).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.files(classes)
    outputs.dir(out)
    executable = project(":libs:protocol").extensions.getByType<JavaToolchainService>()
        .launcherFor { languageVersion = JavaLanguageVersion.of(25) }.get().executablePath.asFile.path
    args(tool.path, "--table", table.path, "--root", repository.path, "--files", list.path, "--out", out.path)
    argumentProviders.add { classes.files.flatMap { listOf("--classes", it.path) } }
    doFirst {
        out.deleteRecursively() // a source that is gone must not compile
        list.parentFile.mkdirs()
        list.writeText(paths.joinToString("\n", postfix = "\n"))
    }
}
/** Package and class, from the source root: {@code unified/qol/mixin/HudEraMixin.java}. */
fun classPath(file: File): String = file.invariantSeparatorsPath.let { path ->
    path.substring(path.indexOf("/unified/", path.lastIndexOf("java/") - 1) + 1)
}
for ((module, set) in sourceSets) {
    // The target's own version of a shared class replaces it.
    val replaced = set.java.files.filter(::isOwn).map(::classPath).toSet()
    val files = set.java.files.filter { isOwn(it) || classPath(it) !in replaced }.map { file ->
        if (isOwn(file)) file else renamed.file(file.relativeTo(repository).invariantSeparatorsPath).asFile
    }
    module.tasks.named<JavaCompile>(set.compileJavaTaskName) {
        dependsOn(applyNames)
        setSource(files)
    }
}
