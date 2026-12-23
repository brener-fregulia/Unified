// UPD2 (docs/specifications/unified-server-administration-v1.md §8.2): reads signed release manifests and runs the
// opt-in update check. Verification only: signing, key generation and the maintainer's tool stay in :libs:release, which
// depends on this module and never the other way round, so no runtime JAR can contain them.
plugins {
    `java-library`
}

version = property("mod_version") as String
group = providers.gradleProperty("maven_group").get()

base {
    archivesName = property("archives_base_name") as String
}

repositories {
    mavenCentral()
}

sourceSets.main {
    // The version rules of Unified Core, compiled here because the server companions do not carry the core. The client
    // leaves this package out of its own copy of the core and uses this one.
    java.srcDir("../core/src/main/java")
    java.include("unified/release/**", "unified/update/**", "unified/core/version/**")
    resources.srcDir("../core/src/main/resources")
    resources.include("unified/core/version/**")
}

tasks.processResources {
    // The one list of trusted public keys (:libs:release signs against the same file).
    from(rootProject.layout.projectDirectory.file("libs/release/keys/trusted-keys.txt")) { into("unified/release") }
}

dependencies {
    // Minecraft and Paper provide Gson at run time; the version is the oldest target's (see libs/core).
    compileOnly("com.google.code.gson:gson:2.13.2")

    testImplementation("com.google.code.gson:gson:2.13.2")
    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-classfile", "-Werror"))
}

tasks.jar {
    manifest {
        attributes("Automatic-Module-Name" to "unified.updates")
    }
}

tasks.test {
    useJUnitPlatform()
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
