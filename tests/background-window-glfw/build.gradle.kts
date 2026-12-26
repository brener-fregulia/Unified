plugins {
    java
}

// AT4 background execution: a test-only Fabric mod that every automated Fabric client run loads from its classpath
// (root build.gradle.kts). Never part of a distributed artifact. It compiles against the Mixin annotations only, with
// string targets. MV2.3: the counterpart of tests/background-window for Minecraft versions before 26.3, which create
// their window through GLFW.
version = "0.0.0"

repositories {
    maven("https://maven.fabricmc.net/") { name = "Fabric" }
    mavenCentral()
}

dependencies {
    // The Mixin build NeoForge 21.11.48 ships (no new runtime dependency). Since 0.17 @Redirect has a list of points,
    // which that NeoForge's MixinExtras cannot read; every later Mixin reads the single one written here.
    compileOnly("net.fabricmc:sponge-mixin:0.16.5+mixin.0.8.7")
    // The LWJGL build Minecraft 26.1 and 26.2 ship (1.21.11: 3.3.3, with the same calls); compile-only, the game provides it at run time.
    compileOnly("org.lwjgl:lwjgl:3.4.1")
    compileOnly("org.lwjgl:lwjgl-glfw:3.4.1")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21 // Minecraft 1.21.11 runs on Java 21
    options.encoding = "UTF-8"
}
