// Shared Minecraft-facing code compiled against vanilla 26.3 by Fabric Loom with only the Minecraft dependency
// (no Fabric Loader or Fabric API).
// No loader API is on the class path, so a loader import here is a compile error.
plugins {
    id("net.fabricmc.fabric-loom")
    id("org.jetbrains.kotlin.jvm")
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
    "minecraft"("com.mojang:minecraft:${property("minecraft_version")}")
    implementation(project(":plain"))
    compileOnly("net.fabricmc:sponge-mixin:${property("mixin_version")}")
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:${property("kotlin_version")}")
}
