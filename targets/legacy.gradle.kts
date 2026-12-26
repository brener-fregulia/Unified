// MV-Legacy (docs/architecture/multi-version-client.md, "Name table"): what an obfuscated Java 21 target needs beyond
// its adapter directories. Applied for those targets only, after every project is evaluated.
import org.gradle.jvm.toolchain.JavaToolchainService

@Suppress("UNCHECKED_CAST")
val adapters = project(":client:fabric").extra["targetAdapters"] as List<String>
val own = rootProject.file("targets/${adapters.last()}")
val repository = rootProject.projectDir
val target = project(":client:fabric").extra["clientMinecraft"] as String

// The modules that name Minecraft classes; :client:common and :client:fabric share sources, which are written once.
val modules = listOf(":client:common", ":client:fabric", ":client:neoforge", ":server:common", ":mods:server", ":server:neoforge",
    ":tests:settings-runtime", ":tests:server-runtime", ":tests:recipe-viewers").map { project(it) }

for (module in modules) {
    module.tasks.withType<ProcessResources>().configureEach {
        filesMatching("*.mixins.json") { filter { it.replace("\"JAVA_25\"", "\"JAVA_21\"") } }
        filesMatching("fabric.mod.json") { filter { it.replace("\"java\": \">=25\"", "\"java\": \">=21\"") } }
    }
}

// The target's own adapters are written in its names already; everything else goes through its name table.
val sourceSets = modules.flatMap { module -> module.extensions.getByType<SourceSetContainer>().map { module to it } }
// client/forge and server/forge are builds of their own, which compile these copies of their sources. Forge's client
// game tests are 26.3 only; their facade declares Fabric API's own names.
val forge = listOf("client/forge/src/main", "client/forge/src/era26_1/java/unified/client/forge/mixin", "client/forge/src/runtimeTest", "server/forge/src/main",
    "server/forge/src/era26_1", "server/forge/src/gametest").flatMap { fileTree(rootProject.file(it)) { include("**/*.java") }.files }
val shared = (sourceSets.flatMap { (_, set) -> set.java.files } + forge).toSortedSet().filterNot { it.startsWith(own) }
val renamed = layout.projectDirectory.dir("build/$target/names")
val applyNames by tasks.registering(Exec::class) {
    group = "build"
    description = "Writes the shared sources with the names Minecraft $target uses."
    dependsOn("verifyNameTable")
    val tool = file("gradle/names/NameTable.java")
    val table = own.resolve("names.txt")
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
for ((module, set) in sourceSets) {
    val files = set.java.files.map { file ->
        if (file.startsWith(own)) file else renamed.file(file.relativeTo(repository).invariantSeparatorsPath).asFile
    }
    module.tasks.named<JavaCompile>(set.compileJavaTaskName) {
        dependsOn(applyNames)
        setSource(files)
    }
}
