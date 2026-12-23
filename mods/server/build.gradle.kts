plugins {
    id("net.fabricmc.fabric-loom")
}

// Unified Server Fabric (docs/architecture/unified-server-companion.md). Java only: no Kotlin, so a server needs no
// Fabric Language Kotlin.
version = property(if (extra["clientMinecraft"] == "26.4") "mod_version_26_4" else "mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

// MV2.2: version-specific adapter classes (same names, one directory per Minecraft target), as in the client.
sourceSets.main {
    java.srcDir(rootProject.file("targets/mc" + (project.extra["clientMinecraft"] as String).replace('.', '_') + "/server/java"))
}

// Development-only server game tests (headless dedicated server); never part of the distributable JAR.
val gametest: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}

// Development-only benchmark (SC3): simulated load on a headless game-test server, run by hand with
// runBenchmarkServer. Not in CI (timings on shared runners are not comparable) and never part of the JAR.
val benchmark: SourceSet by sourceSets.creating {
    compileClasspath += sourceSets.main.get().compileClasspath + sourceSets.main.get().output
    runtimeClasspath += sourceSets.main.get().runtimeClasspath + sourceSets.main.get().output
}

loom {
    // Compile against the server JAR only: any reference to a client class fails the build, so the companion can
    // never load client code on a dedicated server.
    serverOnlyMinecraftJar()
    mods {
        register("unified_server") {
            sourceSet(sourceSets.main.get())
        }
        register("unified_server_gametest") {
            sourceSet(gametest)
        }
        register("unified_server_benchmark") {
            sourceSet(benchmark)
        }
    }
    runs {
        register("gameTestServer") {
            server()
            name("Unified Server game tests")
            source(gametest)
            runDir("build/run-gametest-server")
            property("fabric-api.gametest")
            property("fabric-api.gametest.report-file", layout.buildDirectory.file("gametest-report.xml").get().asFile.absolutePath)
            ideConfigGenerated(false)
        }
        register("benchmarkServer") {
            server()
            name("Unified Server benchmark")
            source(benchmark)
            runDir("build/run-benchmark-server")
            property("fabric-api.gametest")
            property("unified_server.benchmark.report",
                layout.buildDirectory.file("benchmark/sc3-benchmark.md").get().asFile.absolutePath)
            vmArgs("-Xms2G", "-Xmx2G",
                "-XX:StartFlightRecording=settings=default,filename=" +
                    layout.buildDirectory.file("benchmark/sc3-benchmark.jfr").get().asFile.absolutePath)
            ideConfigGenerated(false)
        }
    }
}


dependencies {
    minecraft("com.mojang:minecraft:${project.extra["clientMinecraft"] as String}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}")
    // Unified Protocol (Library): plain Java, nested (jar-in-jar). Fabric loads one copy for every Unified mod.
    implementation(project(":libs:protocol"))
    include(project(":libs:protocol"))
    // Unified Updates (Library), UPD2: signed manifest verification and the opt-in check.
    implementation(project(":libs:updates"))
    include(project(":libs:updates"))
    // The vanilla-only companion core (SC8), shared with Unified Client's integrated-server host.
    implementation(project(":server:common"))
    include(project(":server:common"))

    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}

tasks.processResources {
    val props = mapOf(
        "version" to project.version,
        "minecraft_version" to project.extra["clientMinecraft"] as String,
        "loader_version" to providers.gradleProperty("loader_version").get(),
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") {
        expand(props)
    }
}

// JFR refuses to start when its output directory is missing (for example after a clean), failing the benchmark.
tasks.matching { it.name == "runBenchmarkServer" }.configureEach {
    val reportDir = layout.buildDirectory.dir("benchmark")
    doFirst {
        reportDir.get().asFile.mkdirs()
    }
}
