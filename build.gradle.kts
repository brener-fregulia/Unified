// Project Unified: an aggregator for independent Fabric mods (docs/architecture/monorepo.md).
// Loom is declared once here so all modules share one plugin classloader; each module applies it itself.
plugins {
    base
    id("net.fabricmc.fabric-loom") apply false
    id("org.jetbrains.kotlin.jvm") apply false
}

// ---- dist/: the production JARs of every module, collected by the root build ----

/**
 * Resolves exactly one artifact per listed module: its runtime JAR variant (the `jar` task output), without
 * transitive dependencies, so sources, fixtures, tests and third-party libraries never appear. Gradle derives the
 * producing tasks from this configuration, so only the listed modules' JARs are built for it.
 */
fun Configuration.productionJars() {
    isCanBeConsumed = false
    isCanBeResolved = true
    isTransitive = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
        attribute(LibraryElements.LIBRARY_ELEMENTS_ATTRIBUTE, objects.named(LibraryElements.JAR))
        attribute(Bundling.BUNDLING_ATTRIBUTE, objects.named(Bundling.EXTERNAL))
    }
}

val distJars: Configuration by configurations.creating { productionJars() }

/** Server-side companions: collected apart, in dist/server/, so they are never mistaken for client mods. */
val distServerJars: Configuration by configurations.creating { productionJars() }

dependencies {
    distJars(project(":mods:qol"))
    distJars(project(":mods:optimizations"))
    // The library also travels nested inside each mod; this copy is for inspection, not for installing.
    distJars(project(":libs:settings"))
    // Unified Server Fabric; the protocol library travels inside it (no separate download).
    distServerJars(project(":mods:server"))
}

/**
 * Copies the JARs unchanged into dist/ (client mods and the library) and dist/server/ (server companions); Sync
 * removes anything else in both, e.g. JARs of older versions.
 */
val collectJars by tasks.registering(Sync::class) {
    group = "build"
    description = "Collects the production JARs of all Unified modules into dist/ and dist/server/."
    from(distJars)
    from(distServerJars) {
        into("server")
    }
    into(layout.projectDirectory.dir("dist"))
    // Always sync: Gradle's up-to-date check does not notice files added to dist/ by hand, and the copy is small.
    outputs.upToDateWhen { false }
    finalizedBy(verifyDist)
}

/**
 * Checks what collectJars produced: the expected JARs and nothing else, the server companion only under server/ with
 * its protocol library nested, and no development or test classes in any JAR.
 */
val verifyDist by tasks.registering {
    group = "verification"
    description = "Verifies the contents of dist/."
    val dist = layout.projectDirectory.dir("dist").asFile
    doLast {
        fun names(dir: java.io.File) = dir.listFiles().orEmpty().map { it.name }.sorted()
        val root = names(dist)
        val clientJars = listOf("unified-qol-", "unified-optimizations-", "unified-settings-")
        val problems = mutableListOf<String>()
        clientJars.forEach { prefix ->
            if (root.count { it.startsWith(prefix) && it.endsWith(".jar") } != 1) {
                problems += "dist/ must hold exactly one $prefix*.jar: $root"
            }
        }
        val unexpected = root - "server" - root.filter { n -> clientJars.any { n.startsWith(it) } }.toSet()
        if (unexpected.isNotEmpty()) {
            problems += "unexpected files in dist/: $unexpected"
        }
        val server = names(dist.resolve("server"))
        val serverJar = server.singleOrNull()
        if (serverJar == null || !serverJar.startsWith("unified-server-fabric-") || !serverJar.endsWith(".jar")) {
            problems += "dist/server/ must hold exactly one unified-server-fabric-*.jar: $server"
        }
        val forbidden = listOf("unified/server/gametest/", "unified/server/benchmark/", "unified/server/runtimetest/")
        (root.filter { it.endsWith(".jar") }.map { dist.resolve(it) } +
            server.map { dist.resolve("server").resolve(it) }).forEach { jar ->
            java.util.zip.ZipFile(jar).use { zip ->
                val entries = zip.entries().asSequence().map { it.name }.toList()
                entries.filter { e -> forbidden.any { e.startsWith(it) } }.forEach {
                    problems += "${jar.name} contains development class $it"
                }
                if (jar.name.startsWith("unified-server-fabric-")) {
                    val mod = zip.getInputStream(zip.getEntry("fabric.mod.json")).readBytes().decodeToString()
                    if (!Regex(""""id"\s*:\s*"unified_server"""").containsMatchIn(mod)) {
                        problems += "${jar.name} is not the unified_server mod"
                    }
                    if (entries.none { it.startsWith("META-INF/jars/") && it.contains("protocol") }) {
                        problems += "${jar.name} does not nest the protocol library"
                    }
                } else if (entries.any { it.startsWith("unified/server/") }) {
                    problems += "client JAR ${jar.name} contains server companion classes"
                }
            }
        }
        if (problems.isNotEmpty()) {
            throw GradleException("dist/ is not as expected: " + problems.joinToString("; "))
        }
        logger.lifecycle("dist/ verified: $root, server/$server")
    }
}

tasks.build {
    dependsOn(collectJars)
}

tasks.clean {
    delete(layout.projectDirectory.dir("dist"))
}
