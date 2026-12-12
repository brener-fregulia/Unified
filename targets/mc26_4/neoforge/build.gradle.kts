// MV1 anchor: Minecraft 26.4 on NeoForge (beta line). NeoForge runs with Mojang's names on both eras, so
// ModDevGradle builds a plain JAR (no reobfuscation).
plugins {
    id("net.neoforged.moddev")
}
apply(from = rootProject.file("probe.gradle.kts"))

repositories { mavenCentral() }

neoForge {
    version = providers.gradleProperty("mc26_4.neoforge").get()
}
