plugins {
    id("net.fabricmc.fabric-loom")
}

// Unified Server Fabric (docs/architecture/unified-server-companion.md). Java only: no Kotlin, so a server needs no
// Fabric Language Kotlin.
version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

// Development-only server game tests (headless dedicated server); never part of the distributable JAR.
val gametest: SourceSet by sourceSets.creating {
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
    }
}

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("minecraft_version").get()}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    implementation("net.fabricmc.fabric-api:fabric-api:${providers.gradleProperty("fabric_api_version").get()}")
    // Unified Protocol (Library): plain Java, nested (jar-in-jar). Fabric loads one copy for every Unified mod.
    implementation(project(":libs:protocol"))
    include(project(":libs:protocol"))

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
        "minecraft_version" to providers.gradleProperty("minecraft_version").get(),
        "loader_version" to providers.gradleProperty("loader_version").get(),
    )
    inputs.properties(props)
    filesMatching("fabric.mod.json") {
        expand(props)
    }
}
