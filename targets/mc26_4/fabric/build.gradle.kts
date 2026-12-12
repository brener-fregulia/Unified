// MV1 anchor: Minecraft 26.4 on Fabric. Unobfuscated: Loom without remapping, as the production client on 26.3.
plugins {
    id("net.fabricmc.fabric-loom")
}
apply(from = rootProject.file("probe.gradle.kts"))

repositories { mavenCentral() }

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("mc26_4.minecraft").get()}")
    implementation("net.fabricmc:fabric-loader:${providers.gradleProperty("mc26_4.fabric_loader").get()}")
}
