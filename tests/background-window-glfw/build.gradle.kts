plugins {
    java
}

// AT4 background execution: a test-only Fabric mod that every automated Fabric client run loads from its classpath
// (root build.gradle.kts). Never part of a distributed artifact. It compiles against the Mixin annotations only, with
// string targets. MV2.3: the counterpart of tests/background-window for Minecraft versions before 26.3, which create
// their window through GLFW.
version = "0.0.0"

sourceSets.main { java.srcDir("../background-window/src/shared/java") }

repositories {
    maven("https://maven.fabricmc.net/") { name = "Fabric" }
    mavenCentral()
}

dependencies {
    // The Mixin build Fabric Loader 0.20.1 itself ships (no new runtime dependency).
    compileOnly("net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7")
    // The LWJGL build Minecraft 26.1 and 26.2 ship; compile-only, the game provides it at run time.
    compileOnly("org.lwjgl:lwjgl:3.4.1")
    compileOnly("org.lwjgl:lwjgl-glfw:3.4.1")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}
