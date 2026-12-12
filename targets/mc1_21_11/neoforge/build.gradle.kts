// MV1 anchor: Minecraft 1.21.11 (Legacy reference) on NeoForge. NeoForge runs with Mojang's names on both eras, so
// ModDevGradle builds a plain JAR (no reobfuscation).
plugins {
    id("net.neoforged.moddev")
}
apply(from = rootProject.file("probe.gradle.kts"))

repositories { mavenCentral() }

neoForge {
    version = providers.gradleProperty("mc1_21_11.neoforge").get()
}
