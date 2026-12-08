// Loader-independent JVM code (option "plain"): no Minecraft, no loader, like libs/protocol. Compiled once,
// packaged into both loader JARs.
plugins {
    id("org.jetbrains.kotlin.jvm")
}

dependencies {
    // The Kotlin runtime is provided by Fabric Language Kotlin / Kotlin for Forge at run time, never bundled.
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:${property("kotlin_version")}")
    testImplementation("org.jetbrains.kotlin:kotlin-stdlib:${property("kotlin_version")}")
    testImplementation(platform("org.junit:junit-bom:${property("junit_version")}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin { jvmToolchain(25) }

tasks.test { useJUnitPlatform() }
