plugins {
    `java-library`
}

// Unified Core (Library), MV1: plain Java shared across Minecraft targets and loaders (versions, configuration
// persistence, plain feature logic). The Java floor is the lowest REL1 runtime (Java 21, Minecraft 1.21.x), so the same
// sources serve the 1.21.11 Legacy reference and the 26.x line. Library versions are those Minecraft 1.21.11 ships
// (verified 2026-12-12 against its piston-meta version JSON: Gson 2.13.2, SLF4J 2.0.17, JSpecify 1.0.0); every newer
// Minecraft ships the same or newer, so compiling against the oldest keeps the code within every runtime's API.
// compileOnly: Minecraft provides them at run time, they are never bundled.
group = providers.gradleProperty("maven_group").get()
version = "0.0.0" // never published: products compile these sources into their own JARs

base {
    archivesName = property("archives_base_name") as String
}

repositories {
    mavenCentral()
}

dependencies {
    compileOnly("com.google.code.gson:gson:2.13.2")
    compileOnly("org.slf4j:slf4j-api:2.0.17")
    compileOnly("org.jspecify:jspecify:1.0.0")

    testImplementation("com.google.code.gson:gson:2.13.2")
    testImplementation("org.slf4j:slf4j-api:2.0.17")
    testImplementation("org.jspecify:jspecify:1.0.0")
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    // The floor: bytecode and JDK API of Java 21 (the 1.21.x runtimes), whatever JDK compiles it.
    options.release = 21
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-classfile", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    // VersionCatalogTest checks every product version in the repository against the rules.
    systemProperty("unified.rootDir", rootProject.projectDir.path)
    val testRunDir = layout.buildDirectory.dir("test-run")
    workingDir(testRunDir)
    doFirst { testRunDir.get().asFile.mkdirs() }
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
