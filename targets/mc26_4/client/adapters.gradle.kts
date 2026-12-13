// MV2.2 residual deltas: compile only the Java files named in a target patch from a private build directory.
// Recurring API differences are adapter classes in targets/<target>/client/java instead (multi-version-client.md).
// git apply checks context and fails on drift. No checkout files or index are modified.
val adapterDir = rootProject.file("targets/mc26_4/client")
val repository = rootProject.projectDir
for (module in listOf(":client:common", ":client:fabric", ":tests:settings-runtime", ":tests:server-runtime")) {
    val owner = project(module)
    owner.extensions.getByType<SourceSetContainer>().forEach { source ->
        val patches = source.java.srcDirs.mapNotNull { dir ->
            val name = dir.relativeTo(repository).invariantSeparatorsPath.replace('/', '-')
            val patch = adapterDir.resolve("$name.patch")
            if (patch.isFile) dir to patch else null
        }
        if (patches.isEmpty()) return@forEach
        val changed = patches.flatMap { (dir, patch) ->
            patch.readLines().filter { it.startsWith("--- a/") }.map { dir.resolve(it.substring(6)) }
        }.toSet()
        val dest = owner.layout.buildDirectory.dir("adapted/${source.name}").get().asFile
        val sync = owner.tasks.register<Sync>("stage${source.name.replaceFirstChar { it.uppercase() }}Adapters") {
            for ((dir, _) in patches) from(dir) { include { it.isDirectory || it.file in changed } }
            into(dest)
            outputs.upToDateWhen { false }
        }
        val adapt = owner.tasks.register<Exec>("adapt${source.name.replaceFirstChar { it.uppercase() }}") {
            dependsOn(sync)
            inputs.files(patches.map { it.second })
            outputs.dir(dest)
            outputs.upToDateWhen { false }
            workingDir(repository)
            commandLine("git", "apply", "--directory=${dest.relativeTo(repository).invariantSeparatorsPath}",
                *patches.map { it.second.absolutePath }.toTypedArray())
        }
        owner.tasks.named<JavaCompile>(source.compileJavaTaskName) {
            dependsOn(adapt)
            setSource(source.java.filter { it !in changed } + fileTree(dest))
        }
    }
}
