// Project Unified: an aggregator for independent Fabric mods (docs/architecture/monorepo.md).
// Loom is declared once here so all modules share one plugin classloader; each module applies it itself.
plugins {
    base
    id("net.fabricmc.fabric-loom") apply false
    id("org.jetbrains.kotlin.jvm") apply false
    id("net.neoforged.moddev") apply false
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
    distJars(project(":libs:settings:fabric"))
    // Unified Server Fabric and Unified Server Paper; the protocol library travels inside each (no separate download).
    distServerJars(project(":mods:server"))
    distServerJars(project(":plugins:paper"))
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
 * its protocol library nested, the Paper plugin with the library bundled and no API classes, and no development or test
 * classes in any JAR.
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
        val serverPrefixes = listOf("unified-server-fabric-", "unified-server-paper-")
        serverPrefixes.forEach { prefix ->
            if (server.count { it.startsWith(prefix) && it.endsWith(".jar") } != 1) {
                problems += "dist/server/ must hold exactly one $prefix*.jar: $server"
            }
        }
        if (server.any { n -> serverPrefixes.none { n.startsWith(it) } }) {
            problems += "unexpected files in dist/server/: $server"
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
                    if (entries.any { it.startsWith("unified/server/paper/") }) {
                        problems += "${jar.name} contains Paper classes"
                    }
                } else if (jar.name.startsWith("unified-server-paper-")) {
                    // An ordinary Paper plugin: its descriptor, its classes and the protocol library unpacked (the
                    // isolated paper-plugin class loader keeps that copy private); nothing from Fabric, Minecraft,
                    // the Paper API, tests or the client.
                    val plugin = zip.getEntry("paper-plugin.yml")?.let {
                        zip.getInputStream(it).readBytes().decodeToString()
                    }
                    if (plugin == null || !plugin.contains("main: unified.server.paper.UnifiedServerPaper")) {
                        problems += "${jar.name} has no paper-plugin.yml for unified.server.paper.UnifiedServerPaper"
                    }
                    if (entries.none { it == "unified/protocol/server/CompanionEndpoint.class" }) {
                        problems += "${jar.name} does not bundle the protocol library"
                    }
                    val allowed = listOf("META-INF/", "paper-plugin.yml", "unified/", "unified/server/")
                    val allowedPrefixes = listOf("META-INF/MANIFEST.MF", "unified/server/paper/", "unified/protocol/")
                    entries.filter { e -> e !in allowed && allowedPrefixes.none { e.startsWith(it) } }
                        .forEach { problems += "${jar.name} contains unexpected $it" }
                    if (entries.any { it.startsWith("META-INF/jars/") || it == "fabric.mod.json" ||
                            it.startsWith("org/bukkit/") || it.startsWith("io/papermc/") ||
                            it.startsWith("net/minecraft/") || it.startsWith("net/fabricmc/") }) {
                        problems += "${jar.name} bundles Fabric, Minecraft or Paper API classes"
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
