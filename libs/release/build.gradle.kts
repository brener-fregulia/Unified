plugins {
    java
    application // installDist gives the maintainer an offline copy of the tool: build/install/unified-release/
}

// UPD1 (docs/development/release-metadata.md): release metadata format, Ed25519 signing and verification, and the
// maintainer's command-line tool. The Java floor is Unified Core's (Java 21), so a client could compile the reading
// half later (UPD2, separate decision). Gson is the version libs/core already uses; no other library.
group = providers.gradleProperty("maven_group").get()
version = "0.0.0" // never published

base {
    archivesName = property("archives_base_name") as String
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(project(":libs:core"))
    implementation("com.google.code.gson:gson:2.13.2")

    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

application {
    applicationName = "unified-release"
    mainClass = "unified.release.ReleaseTool"
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all,-classfile", "-Werror"))
}

tasks.test {
    useJUnitPlatform()
    systemProperty("unified.rootDir", rootProject.projectDir.path)
    inputs.file("keys/trusted-keys.txt")
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}
