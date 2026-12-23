plugins {
    java
}

// AT4 background execution: a test-only Fabric mod that every automated Fabric client run loads from its classpath
// (root build.gradle.kts). Never part of a distributed artifact. It compiles against the Mixin annotations only, with
// string targets, so one JAR serves every Minecraft target that creates its window through SDL (26.3 and later);
// tests/background-window-glfw does the same for the GLFW window of earlier versions.
version = "0.0.0"

sourceSets.main { java.srcDir("src/shared/java") }

repositories {
    maven("https://maven.fabricmc.net/") { name = "Fabric" }
    mavenCentral()
}

dependencies {
    // The Mixin build Fabric Loader 0.20.1 itself ships (no new runtime dependency).
    compileOnly("net.fabricmc:sponge-mixin:0.17.5+mixin.0.8.7")
    // The LWJGL build Minecraft 26.3 and 26.4 ship; compile-only, the game provides it at run time.
    compileOnly("org.lwjgl:lwjgl:3.4.3")
    compileOnly("org.lwjgl:lwjgl-sdl:3.4.3")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.encoding = "UTF-8"
}
