plugins {
    alias(tools.plugins.loom)
}

// Unified Client, loader-independent part (multi-loader architecture §5; R1, R4): the client bootstrap (unified.client),
// the Settings system (unified.settings) and the components (QoL, Optimizations, Unified Server settings) with their
// Mixins; what they need of a loader is unified.client.LoaderHooks. Compiled by Loom against the client-only vanilla Minecraft JAR: no Fabric
// Loader, Fabric API or NeoForge on the class path, so a loader import fails to compile. Never published on its own:
// ../fabric compiles these sources into the client JAR; ../neoforge (interim, not distributed) packages these classes.
// Version and name: ../gradle.properties.
version = property("mod_version${extra["targetSuffix"]}") as String
// Not the plain group: with it this project and :server:common would have the same coordinates, and Gradle would take
// the dependency on one for the other. Never published.
group = providers.gradleProperty("maven_group").get() + ".client"

base {
    archivesName = (property("archives_base_name") as String) + "-common"
}

@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit
sourceSets.main {
    addAdapters(java, "client/common-java") // MV2.3: unified.client.era
    addAdapters(java, "client/java")
    // Unified Core's plain Java, as in ../fabric.
    java.srcDir("../../libs/core/src/main/java")
    resources.srcDir("../../libs/core/src/main/resources")
    java.exclude("unified/core/version/**")
    resources.exclude("unified/core/version/**")
}

// The client-only Minecraft JAR is not merged with the server JAR, so Loom adds no Fabric @Environment annotations
// to it and javac has no reference to a missing Fabric class (MDA1b §20.9).
loom {
    clientOnlyMinecraftJar()
}

// RV3 and RV4: the recipe viewers' public APIs, compile-only, each from its publisher's own repository and nothing else
// from there. The adapters (unified.qol.viewer) are compiled here, so NeoForge and Forge package the same classes.
repositories {
    exclusiveContent {
        forRepository { maven("https://maven.blamejared.com/") { name = "BlameJared" } }
        filter { includeGroup("mezz.jei") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.shedaniel.me/") { name = "shedaniel" } }
        filter { includeGroup("me.shedaniel"); includeGroup("me.shedaniel.cloth") }
    }
    exclusiveContent {
        forRepository { maven("https://maven.terraformersmc.com/") { name = "EMI" } }
        filter { includeGroup("dev.emi") }
    }
}

@Suppress("UNCHECKED_CAST")
val mod = rootProject.extra["modConfiguration"] as (String) -> String
@Suppress("UNCHECKED_CAST")
val minecraftProject = rootProject.extra["minecraftProject"] as (String) -> Dependency
dependencies {
    minecraft("com.mojang:minecraft:${project.extra["clientMinecraft"] as String}")
    implementation(project(":libs:updates")) // UPD2: provided by each loader's client JAR
    implementation(project(":libs:protocol"))
    implementation(minecraftProject(":server:common"))
    // Mixin and MixinExtras come with every supported loader; compile-only, the versions Fabric Loader carries.
    compileOnly("net.fabricmc:sponge-mixin:${providers.gradleProperty("mixin_version").get()}")
    compileOnly("io.github.llamalad7:mixinextras-fabric:${providers.gradleProperty("mixinextras_version").get()}") {
        isTransitive = false
    }
    // JEI publishes its API under Mojang's names; REI's and EMI's need remapping where Minecraft is obfuscated.
    for ((configuration, api) in listOf("compileOnly" to "jeiApi", mod("compileOnly") to "reiApi")) {
        (add(configuration, project.extra[api] as String) as ModuleDependency).isTransitive = false
    }
    (project.extra["emiVersion"] as String?)?.let { add(mod("compileOnly"), "dev.emi:emi-fabric:$it:api") }

    testImplementation(platform("org.junit:junit-bom:${providers.gradleProperty("junit_version").get()}"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
    val testRunDir = layout.buildDirectory.dir("test-run")
    workingDir(testRunDir)
    doFirst { testRunDir.get().asFile.mkdirs() }
    // RM2: the in-game documentation routes must match the website's feature catalog.
    val websiteFeatures = rootProject.file("website/src/features.ts")
    inputs.file(websiteFeatures)
    systemProperty("unified.website.features", websiteFeatures.absolutePath)
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
    // Keeps the shared code free of javac warnings, including the EnvType one above. "classfile" is off: it reports
    // annotations missing from third-party class files (Gson's errorprone annotations, R2.3), not this code.
    options.compilerArgs.addAll(listOf("-Xlint:all,-classfile", "-Xmaxwarns", "2000"))
}
