// MDA1b: the production Unified Settings sources (read-only, ../../../libs/settings) compiled as loader-free common
// code with Loom (Minecraft only), with the two loader seams the MDA1a probe found:
//   - WorkspacePreferences.shared(): FabricLoader config directory  -> SettingsPlatform.current().configDir()
//   - ProviderRegistry.modules():    Fabric entrypoint discovery     -> SettingsPlatform.current().providerCandidates()
// adaptSettingsSources copies every production Settings source except UnifiedSettingsClient (the Fabric adapter) and
// replaces exactly those expressions; it fails if the production text changes, so the measured diff stays honest.
plugins {
    id("net.fabricmc.fabric-loom")
    id("org.jetbrains.kotlin.jvm")
}

val settingsSrc = rootDir.resolve("../../libs/settings/src/main/kotlin")
val adapted = listOf(
    "unified/settings/config/WorkspacePreferences.kt",
    "unified/settings/registry/ProviderRegistry.kt",
)

val replacements = linkedMapOf(
    "import net.fabricmc.loader.api.FabricLoader\n" to "import unified.settings.platform.SettingsPlatform\n",
    "FabricLoader.getInstance().configDir.resolve(\"unified_settings\")" to
        "SettingsPlatform.current().configDir().resolve(\"unified_settings\")",
    "resolve(FabricLoader.getInstance()\n" +
        "            .getEntrypointContainers(UnifiedSettingsProvider.ENTRYPOINT, UnifiedSettingsProvider::class.java)\n" +
        "            .map { container -> Candidate(container.provider.metadata.id) { container.entrypoint } })" to
        "resolve(SettingsPlatform.current().providerCandidates())",
)

val adaptSettingsSources by tasks.registering {
    val out = layout.buildDirectory.dir("generated/adapted-settings")
    val src = settingsSrc
    val files = adapted
    val pairs = replacements
    inputs.dir(src)
    inputs.property("replacements", pairs)
    outputs.dir(out)
    doLast {
        val dir = out.get().asFile
        dir.deleteRecursively()
        var applied = 0
        val all = src.walk().filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(src).invariantSeparatorsPath }
            .filter { it != "unified/settings/UnifiedSettingsClient.kt" }.toList()
        for (rel in all) {
            var text = src.resolve(rel).readText()
            for ((from, to) in pairs) {
                if (text.contains(from)) {
                    text = text.replace(from, to)
                    applied++
                }
            }
            if (rel in files) check("net.fabricmc" !in text) { "$rel still references Fabric: production text changed" }
            check("net.fabricmc" !in text) { "$rel references Fabric: not loader-free" }
            dir.resolve(rel).apply { parentFile.mkdirs() }.writeText(text)
        }
        check(applied == 4) { "expected 4 replacements (2 imports, 2 expressions), applied $applied" }
    }
}

kotlin {
    jvmToolchain(25)
    sourceSets.main {
        kotlin.srcDir(adaptSettingsSources)
    }
}

dependencies {
    "minecraft"("com.mojang:minecraft:${property("minecraft_version")}")
    compileOnly("org.jetbrains.kotlin:kotlin-stdlib:${property("kotlin_version")}")
}
