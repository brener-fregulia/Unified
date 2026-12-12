// MV1 anchor: Minecraft 1.21.11 (Legacy reference) on Fabric. Obfuscated: Loom's remapping variant compiles against
// Mojang's official mappings and remaps the JAR (and the Mixin references, through a generated refmap) to the
// intermediary names Fabric runs with.
plugins {
    id("net.fabricmc.fabric-loom-remap")
}
apply(from = rootProject.file("probe.gradle.kts"))

repositories { mavenCentral() }

dependencies {
    minecraft("com.mojang:minecraft:${providers.gradleProperty("mc1_21_11.minecraft").get()}")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:${providers.gradleProperty("mc1_21_11.fabric_loader").get()}")
}

loom {
    mixin {
        defaultRefmapName = "unified_mv1probe.refmap.json"
    }
}
