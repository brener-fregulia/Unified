// Shared Minecraft-facing code compiled against vanilla 26.3 by ModDevGradle's NeoForm-only ("vanilla") mode.
// No loader API is on the class path, so a loader import here is a compile error.
plugins {
    id("net.neoforged.moddev")
    id("org.jetbrains.kotlin.jvm")
}

neoForge {
    neoFormVersion = property("neoform_version") as String
}

sourceSets.main {
    java.srcDir("../common/src/main/java")
    resources.srcDir("../common/src/main/resources")
}
kotlin {
    jvmToolchain(25)
    sourceSets.main { kotlin.srcDir("../common/src/main/kotlin") }
}

dependencies {
    implementation(project(":plain"))
    compileOnly("net.fabricmc:sponge-mixin:${property("mixin_version")}")
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:${property("kotlin_version")}")
}
