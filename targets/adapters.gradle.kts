// MV2.2 residual deltas: compile only the Java files named in a target patch from a private build directory.
// Recurring API differences are adapter classes in targets/<target>/client/java instead (multi-version-client.md).
// git apply checks context and fails on drift. No checkout files or index are modified.
@Suppress("UNCHECKED_CAST")
val adapterDirs = (project(":client:fabric").extra["targetAdapters"] as List<String>).asReversed()
    .map { rootProject.file("targets/$it/client") }
val repository = rootProject.projectDir
for (module in listOf(":client:common", ":client:fabric", ":client:neoforge", ":mods:server", ":server:neoforge", ":tests:settings-runtime",
        ":tests:server-runtime", ":tests:neoforge-gametest", ":tests:settings-neoforge-runtime")) {
    val owner = project(module)
    owner.extensions.getByType<SourceSetContainer>().forEach { source ->
        val patches = source.java.srcDirs.mapNotNull { dir ->
            val name = dir.relativeTo(repository).invariantSeparatorsPath.replace('/', '-')
            // The most specific target directory that has the patch provides all of it.
            adapterDirs.map { it.resolve("$name.patch") }.firstOrNull { it.isFile }?.let { dir to it }
        }
        if (patches.isEmpty()) return@forEach
        val changed = patches.flatMap { (dir, patch) ->
            patch.readLines().filter { it.startsWith("--- a/") }.map { dir.resolve(it.substring(6)) }
        }.toSet()
        // SC9.3.1: both tasks are incremental (declared inputs and outputs, no upToDateWhen { false }). Every Gradle
        // invocation used to delete and rewrite the adapted tree, so a concurrent acceptance launch could compile
        // while another rewrote it. Now only a changed source or patch rebuilds it, into its own directories.
        val cap = source.name.replaceFirstChar { it.uppercase() }
        val staged = owner.layout.buildDirectory.dir("adapter-staging/${source.name}").get().asFile
        val dest = owner.layout.buildDirectory.dir("adapted/${source.name}").get().asFile
        val sync = owner.tasks.register<Sync>("stage${cap}Adapters") {
            for ((dir, _) in patches) from(dir) { include { it.isDirectory || it.file in changed } }
            into(staged)
        }
        val adapt = owner.tasks.register("adapt$cap") {
            dependsOn(sync)
            inputs.dir(staged)
            inputs.files(patches.map { it.second })
            outputs.dir(dest)
            val patchFiles = patches.map { it.second.absolutePath }
            doLast {
                dest.deleteRecursively()
                staged.copyRecursively(dest)
                val process = ProcessBuilder(listOf("git", "apply",
                        "--directory=${dest.relativeTo(repository).invariantSeparatorsPath}") + patchFiles)
                    .directory(repository).redirectErrorStream(true).start()
                val output = process.inputStream.bufferedReader().readText()
                if (process.waitFor() != 0) throw GradleException("git apply failed for ${owner.path} $cap: $output")
            }
        }
        owner.tasks.named<JavaCompile>(source.compileJavaTaskName) {
            dependsOn(adapt)
            setSource(source.java.filter { it !in changed } + fileTree(dest))
        }
    }
}
