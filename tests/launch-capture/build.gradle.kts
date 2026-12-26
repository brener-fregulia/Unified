plugins {
    java
}

// AT4.1 direct launch: a test-only Java agent. With -Punified.acceptance.captureDir the root build adds it to every
// Loom game-test launch; it records the exact command line, working directory and environment Gradle would start the
// game with, then halts the JVM before the game's main class runs. The acceptance runner later starts that command
// itself, without a Gradle process per launch. Never part of a distributed artifact; JDK only, no dependencies.
version = "0.0.0"

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21 // Minecraft 1.21.11 runs on Java 21
    options.encoding = "UTF-8"
}

tasks.jar {
    manifest {
        attributes("Premain-Class" to "unified.test.capture.LaunchCapture")
    }
}
