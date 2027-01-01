import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties
import java.util.concurrent.TimeUnit

plugins {
    alias(tools.plugins.loom)
}

// Development-only runtime tests for the optional server companion (never published, no version of its own). The mods
// under test are the real production JARs, nested protocol library included, added with fabric.addMods; the projects
// are compile-only here so the copies that run are the ones Fabric resolves from those JARs. Each scenario runs a
// singleplayer world (integrated server, in-memory connection) and an in-process dedicated server joined over a real
// local network connection (fabric-client-gametest-api-v1 TestWorldBuilder.createServer()).
version = "0.0.0"

@Suppress("UNCHECKED_CAST")
val addAdapters = rootProject.extra["addAdapters"] as (SourceDirectorySet, String) -> Unit

// AT3 (docs/architecture/autonomous-acceptance.md): the acceptance runner sets UNIFIED_ACCEPTANCE_PROFILE (the client's
// game directory; for Fabric dedicated cases, the PO-authorized EULA fixture itself), UNIFIED_ACCEPTANCE_SERVER_DIR
// (a Paper case's authorized fixture), UNIFIED_ACCEPTANCE_NETWORK (integrated or dedicated) and the case id.
sourceSets.main {
    java.srcDir(rootProject.file("tests/acceptance/java"))
    // MV2.2: the client's test-only version adapters (unified.test.era).
    addAdapters(java, "client/test-java")
}
val acceptanceProfile = providers.environmentVariable("UNIFIED_ACCEPTANCE_PROFILE").orNull
val acceptanceServerDir = providers.environmentVariable("UNIFIED_ACCEPTANCE_SERVER_DIR").orNull
val acceptanceNetwork = providers.environmentVariable("UNIFIED_ACCEPTANCE_NETWORK").orNull

@Suppress("UNCHECKED_CAST")
val mod = rootProject.extra["modConfiguration"] as (String) -> String
@Suppress("UNCHECKED_CAST")
val minecraftProject = rootProject.extra["minecraftProject"] as (String) -> Dependency
dependencies {
    minecraft("com.mojang:minecraft:${project.extra["clientMinecraft"] as String}")
    add(mod("implementation"), "net.fabricmc:fabric-loader:${providers.gradleProperty("loader_version").get()}")
    add(mod("implementation"), "net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}")
    compileOnly(project(":libs:protocol"))
    compileOnly(minecraftProject(":client:fabric"))
    compileOnly(minecraftProject(":mods:server"))
    compileOnly(minecraftProject(":server:common"))
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = rootProject.extra["javaRelease"] as Int
    options.encoding = "UTF-8"
}

// MV2.1: the runner's read-only copy of the verified JAR, when given (root build.gradle.kts). MV2.2: the same for
// Unified Server Fabric.
val frozenClientJar = project.extra["frozenClientJar"] as File?
val frozenServerJar = project.extra["frozenServerJar"] as File?
val frozenPaperJar = project.extra["frozenPaperJar"] as File?
val minecraft = project.extra["clientMinecraft"] as String
@Suppress("UNCHECKED_CAST")
val productionJar = rootProject.extra["productionJar"] as (String) -> TaskProvider<AbstractArchiveTask>
val qolJar = productionJar(":client:fabric")  // the Unified Client JAR (QoL inside)
val serverJar = productionJar(":mods:server")
val paperPluginJar = project(":plugins:paper").tasks.named<Jar>("jar")
val scenarios = mapOf(
    "Companion" to listOf(qolJar, serverJar),
    "QolOnly" to listOf(qolJar),
    "ServerOnly" to listOf(serverJar),
    // SC4: a real Paper server process (PaperScenario); the client has QoL or nothing, never a Fabric companion.
    "Paper" to listOf(qolJar),
    "PaperNoQol" to listOf(),
    // SA3.2: Inventory Tabs' read-only input path on real Paper (PaperTabsScenario), the PO's leak report.
    "PaperTabs" to listOf(qolJar),
    // SA4: Paper Shulker Access with two clients over TCP (host Sa3Host here, guest runGameTestSa3Guest), the
    // production Unified Server Paper plugin and the test-only SA4 fixture plugin (src/sa4paper).
    "PaperSa4" to listOf(qolJar),
    // SA4: the same plugin on Paper 26.3 build 276, a build Shulker Access is not qualified for (refusal).
    "PaperSa4Unqualified" to listOf(qolJar),
    // AT3: an isolated LuckPerms fixture next to Unified Server Paper (permissions only; never distributed).
    "PaperLuckperms" to listOf(qolJar),
    // AT3.1: a Fabric dedicated server in its own JVM (serverMods below); the client carries Unified Client or nothing.
    "FabricDedicated" to listOf(qolJar),
    "FabricDedicatedNoCompanion" to listOf(qolJar),
    "FabricDedicatedVanilla" to listOf(),
    // The same scenario against the NeoForge and Forge companions, installed by the official installers (26.3).
    "NeoForgeDedicated" to listOf(qolJar),
    "ForgeDedicated" to listOf(qolJar),
    // BUG-TI-01: Target Info and the vanilla Player List on a real multiplayer connection (Unified Client, a Fabric
    // dedicated server without the companion).
    "FabricDedicatedPlayerList" to listOf(qolJar),
    // CA1–3: Container Access against vanilla spawn protection and a locked chest over a real connection.
    "FabricDedicatedContainerAccess" to listOf(qolJar),
    // BL-MP1: FastQuit and Fast IP Ping against a server in its own JVM, on every version (QuitPingScenario).
    "FabricDedicatedQuitPing" to listOf(qolJar),
    // AT3 SC8-03: two Unified Client processes, a LAN host and a LAN guest, each with its own offline username.
    "LanHost" to listOf(qolJar),
    "LanGuest" to listOf(qolJar),
    // SA1 (docs/qol/specifications/shulker-access-v1.md §14): development-only Shulker Access prototypes. Sa1Fabric runs
    // the prototype engine on the integrated server with Unified Client loaded (layout coordinator, UI screenshots);
    // Sa1Paper runs the Bukkit-only prototype plugin (src/sa1paper) in the isolated Paper fixture, no Unified plugin.
    "Sa1Fabric" to listOf(qolJar),
    "Sa1Paper" to listOf(),
    // SA2 (shulker-access-v1.md §17): Shulker Access on the integrated host with the production Unified Client JAR.
    "Sa2Fabric" to listOf(qolJar),
    "Sa3Storage" to listOf(qolJar),
    "FabricDedicatedSa3" to listOf(qolJar),
    "Sa3Guest" to listOf(qolJar),
    // SA3.4: Unified Client on Mojang's own dedicated server (the Fabric install's server.jar, no loader, no mod).
    "VanillaDedicatedTabs" to listOf(qolJar),
).filterKeys {
    // A port has the plain Paper scenarios where Paper has a stable build; Shulker Access is qualified on 26.3 only.
    // Forge has no release for 1.21.2.
    minecraft == "26.3" || it == "NeoForgeDedicated" || it == "ForgeDedicated" && minecraft != "1.21.2" || it in setOf("Paper", "PaperNoQol") && rootProject.extra["paperTarget"] as Boolean ||
        !(it.startsWith("Paper") || it == "Sa1Paper" || it.endsWith("ForgeDedicated"))
}
/** The counting DNS resolver of the Fast IP Ping tests (client/fabric); the JDK finds it on the boot class path only. */
val dnsProbe = project(":client:fabric").tasks.named<Jar>("dnsprobeJar")
/** The JAR a game loads: the runner's frozen copy when given, else the build output. */
fun jarFile(jar: TaskProvider<out AbstractArchiveTask>): File = when {
    jar == qolJar && frozenClientJar != null -> frozenClientJar
    jar == serverJar && frozenServerJar != null -> frozenServerJar
    else -> jar.get().archiveFile.get().asFile
}
// AT3.1: the mods of the Fabric dedicated server process: the production Unified Server Fabric JAR (or not) and the
// Fabric API release the companion is built against, both unchanged through fabric.addMods.
val fabricApiRuntime = configurations.detachedConfiguration(
    dependencies.create("net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}"),
).apply { isTransitive = false }
val serverMods = mapOf(
    "FabricDedicated" to true,
    "FabricDedicatedSa3" to true,
    "FabricDedicatedQuitPing" to true,
    "FabricDedicatedNoCompanion" to false,
    "FabricDedicatedVanilla" to true,
    "FabricDedicatedPlayerList" to false,
    "FabricDedicatedContainerAccess" to false,
    "VanillaDedicatedTabs" to false, // only the install and fixture properties: the vanilla server loads no mod
)

/** The distributed server JAR of [loader] in dist/, built by collectJars: named here, looked up only by the game. */
fun loaderServerJar(loader: String): File {
    val version = project(":mods:server").version
    val dist = rootProject.file(if (minecraft == "26.3") "dist" else "build/$minecraft/dist")
    return when {
        loader == "forge" -> dist.resolve("forge/unified-server-$version-forge.jar")
        minecraft.startsWith("1.") -> dist.resolve("server/unified-server-$version-neoforge.jar") // no universal JAR there
        else -> frozenServerJar ?: dist.resolve("server/unified-server-$version.jar")
    }
}

// AT3.1: a production Fabric server install for 26.3 and Loader 0.20.1, made by the official Fabric installer 1.1.2
// (the latest stable on meta.fabricmc.net/v2/versions/installer, checked 2026-12-12; maven.fabricmc.net SHA-1
// 74685b5a0178c4dabd4be741a276d35c59b5ec96, same file as the SHA-256 below). The installer downloads Mojang's
// server.jar (SHA-1 33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c in Mojang's 26.3 version manifest, checked below) and the
// launcher libraries into this runner-owned directory; the bundled vanilla libraries go to bundler/ at first start.
// Never inside an EULA fixture, never the PO's own server.
// MV2.2: 26.4 uses the same installer and Loader (0.20.1 is the stable Loader on meta.fabricmc.net/v2/versions/loader/26.4,
// checked 2026-12-12); Mojang's 26.4 version manifest gives the server.jar SHA-1 61082a6d523bb729ae1e775a0c3c74bdee576c27.
val serverSha1 = mapOf("26.3" to "33680f5f2ac32864d6d7cf5e56a705fdb3e05f4c",
    "26.4" to "61082a6d523bb729ae1e775a0c3c74bdee576c27",
    // MV2.3: Mojang's version manifests, checked 2026-12-23.
    "1.21.11" to "64bb6d763bed0a9f1d632ec347938594144943ed", // checked 2026-12-26
    "1.21" to "450698d1863ab5180c25d7c804ef0fe6369dd1ba", // checked 2026-12-29
    "1.21.1" to "59353fb40c36d304f2035d51e7d6e6baa98dc05c", // checked 2026-12-29
    "1.21.2" to "7bf95409b0d9b5388bfea3704ec92012d273c14c", // checked 2026-12-29
    "1.21.3" to "45810d238246d90e811d896f87b14695b7fb6839", // checked 2026-12-28
    "1.21.4" to "4707d00eb834b446575d89a61a11b5d548d8c001", // checked 2026-12-28
    "1.21.5" to "e6ec2f64e6080b9b5d9b471b291c33cc7f509733", // checked 2026-12-28
    "1.21.6" to "6e64dcabba3c01a7271b4fa6bd898483b794c59b", // checked 2026-12-28
    "1.21.7" to "05e4b48fbc01f0385adb74bcff9751d34552486c", // checked 2026-12-28
    "1.21.8" to "6bce4ef400e4efaa63a13d5e6f6b500be969ef81", // checked 2026-12-28
    "1.21.9" to "11e54c2081420a4d49db3007e66c80a22579ff2a", // checked 2026-12-28
    "1.21.10" to "95495a7f485eedd84ce928cef5e223b757d2f764", // checked 2026-12-27
    "26.1" to "3872a7f07a1a595e651aef8b058dfc2bb3772f46",
    "26.1.1" to "49c8195703ad0ba4f0a4efbccfd85a4a8ca57431",
    "26.1.2" to "97ccd4c0ed3f81bbb7bfacddd1090b0c56f9bc51",
    "26.2" to "823e2250d24b3ddac457a60c92a6a941943fcd6a",
    "26.4.1" to "20079a472e74225dc17f924ae69eb7710b372f58").getValue(minecraft)
val fabricInstaller = layout.buildDirectory.file("fabric/fabric-installer-1.1.2.jar")
val fabricServerInstall = layout.buildDirectory.dir("fabric-server/$minecraft-0.20.1")
val installFabricServer by tasks.registering {
    description = "Installs the pinned Fabric $minecraft server launcher for the AT3.1 dedicated cases (checksums verified)."
    val installer = fabricInstaller
    val install = fabricServerInstall
    val mc = minecraft
    val expectedSha1 = serverSha1
    val javaExe = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(rootProject.extra["javaRelease"] as Int) }
        .map { it.executablePath.asFile.absolutePath }
    outputs.dir(install)
    doLast {
        fun sha(file: File, algorithm: String) = MessageDigest.getInstance(algorithm).digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }
        val jar = installer.get().asFile
        if (!jar.exists() || sha(jar, "SHA-256") != "61e035bf7bf70153e127440ce34de47c9036f0a2d0c65d1529454bd35ceefe4f") {
            jar.parentFile.mkdirs()
            val temporary = File(jar.path + ".part")
            URI("https://maven.fabricmc.net/net/fabricmc/fabric-installer/1.1.2/fabric-installer-1.1.2.jar").toURL()
                .openStream().use { Files.copy(it, temporary.toPath(), StandardCopyOption.REPLACE_EXISTING) }
            val actual = sha(temporary, "SHA-256")
            if (actual != "61e035bf7bf70153e127440ce34de47c9036f0a2d0c65d1529454bd35ceefe4f") {
                temporary.delete()
                throw GradleException("Fabric installer checksum mismatch: $actual")
            }
            Files.move(temporary.toPath(), jar.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        val dir = install.get().asFile
        dir.mkdirs()
        val process = ProcessBuilder(javaExe.get(), "-jar", jar.absolutePath, "server", "-mcversion", mc,
            "-loader", "0.20.1", "-dir", dir.absolutePath, "-downloadMinecraft")
            .redirectErrorStream(true).start()
        process.outputStream.close()
        val output = process.inputStream.bufferedReader().readText()
        if (process.waitFor() != 0) {
            throw GradleException("Fabric installer failed:\n$output")
        }
        val server = File(dir, "server.jar")
        if (sha(server, "SHA-1") != expectedSha1) {
            throw GradleException("Minecraft $mc server.jar does not match Mojang's SHA-1")
        }
    }
}

// SA1: the development-only Paper prototype plugin, compiled against the public Paper API only (no NMS) and packed
// into a JAR that only the Sa1Paper scenario copies into the isolated Paper fixture. Never part of any distribution.
repositories {
    maven("https://repo.papermc.io/repository/maven-public/") { name = "PaperMC" }
}
val sa1paper: SourceSet = sourceSets.create("sa1paper")
// The same pinned API as Unified Server Paper (plugins/paper/gradle.properties).
val sa1PaperApi = Properties().apply {
    rootProject.file("plugins/paper/gradle.properties").reader().use { load(it) }
}.getProperty("paper_api_version")
dependencies {
    "sa1paperCompileOnly"("io.papermc.paper:paper-api:$sa1PaperApi")
}
// SA4: the test-only fixture plugin (permission attachments, comparator and event probes), public Bukkit API only.
val sa4paper: SourceSet = sourceSets.create("sa4paper")
dependencies {
    "sa4paperCompileOnly"("io.papermc.paper:paper-api:$sa1PaperApi")
}
val sa4PaperJar by tasks.registering(Jar::class) {
    description = "Packs the SA4 test-only Paper fixture plugin (never distributed)."
    from(sa4paper.output)
    archiveFileName = "unified-sa4-paper-fixture-dev.jar"
    destinationDirectory = layout.buildDirectory.dir("sa4")
}
val sa1PaperJar by tasks.registering(Jar::class) {
    description = "Packs the SA1 development-only Paper prototype plugin (never distributed)."
    from(sa1paper.output)
    archiveFileName = "unified-sa1-paper-prototype-dev.jar"
    destinationDirectory = layout.buildDirectory.dir("sa1")
}

// SC4, SA4: the Paper 26.3 servers the Paper scenarios start in their own process, each pinned by its SHA-256 from
// fill.papermc.io/v3/projects/paper/versions/26.3/builds (all STABLE; 273 checked 2026-12-03, 276 and 277 2026-12-22, 278 2026-12-27).
// Shulker Access is qualified for 273 and 277 (PaperShulkerAccess.QUALIFIED_BUILDS). 276 lies between them and is not:
// SA4-PAPER-UNQUALIFIED checks its refusal. Ports: the latest STABLE build of their release (checked 2026-12-25).
val paperMinecraft = rootProject.extra["paperMinecraft"] as String
val paperBuilds = when (paperMinecraft) {
    "26.2" -> mapOf("135" to "ef3dbc68b013deafdbbee3bebf1ba351671ebcda94a8f136809b7532d5ba2fe1")
    "26.1.2" -> mapOf("74" to "1d70b1dab9cf4a6de615209a536f3a45a2186240253c428213ce2188ab95e5f7")
    "1.21" -> mapOf("130" to "ab9bb1afc3cea6978a0c03ce8448aa654fe8a9c4dddf341e7cbda1b0edaa73f5") // checked 2026-12-29
    "1.21.1" -> mapOf("133" to "39bd8c00b9e18de91dcabd3cc3dcfa5328685a53b7187a2f63280c22e2d287b9") // checked 2026-12-29
    "1.21.3" -> mapOf("83" to "87e973e1d338e869e7fdbc4b8fadc1579d7bb0246a0e0cf6e5700ace6c8bc17e") // checked 2026-12-29
    "1.21.4" -> mapOf("232" to "5ee4f542f628a14c644410b08c94ea42e772ef4d29fe92973636b6813d4eaffc") // checked 2026-12-29
    "1.21.6" -> mapOf("48" to "35e2dfa66b3491b9d2f0bb033679fa5aca1e1fdf097e7a06a80ce8afeda5c214") // checked 2026-12-28
    "1.21.7" -> mapOf("32" to "83838188699cb2837e55b890fb1a1d39ad0710285ed633fbf9fc14e9f47ce078") // checked 2026-12-28
    "1.21.8" -> mapOf("60" to "8de7c52c3b02403503d16fac58003f1efef7dd7a0256786843927fa92ee57f1e") // checked 2026-12-28
    "1.21.10" -> mapOf("130" to "158703f75a26f842ea656b3dc6d75bf3d1ec176b97a2c36384d0b80b3871af53") // checked 2026-12-27
    "1.21.11" -> mapOf("133" to "2b1e11c038d4ea44d7932c3bbd00c41b120f7e5b7824dd008fdc4dd18e5e8db1") // checked 2026-12-27
    else -> mapOf(
        "273" to "2279e4e07120679c8847eee24565b37494b8189b7fd9f33767a3757f2f041364",
        "276" to "f2602d5cf0786b3a09a7b45a9ea00f91fe4589a8e807fb1e5fdf07341d237e70",
        "277" to "7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425",
        "278" to "4f241ca112ac83c862ef6ccb06fa9b6f89a2e65a3ca20d0d3e0ab90815683a80",
    )
}
val unqualifiedPaperBuild = if ("276" in paperBuilds) "276" else paperBuilds.keys.first() // 26.3 cases only
/** The build the Paper scenarios run on: -Punified.test.paperBuild=277 (acceptance cases set it); default 273, or a port's build. */
val paperBuild = providers.gradleProperty("unified.test.paperBuild").getOrElse(paperBuilds.keys.first())
require(paperBuild in paperBuilds) { "unified.test.paperBuild must be one of ${paperBuilds.keys}, not '$paperBuild'" }

fun paperServerJar(build: String) = layout.buildDirectory.file("paper/paper-$paperMinecraft-$build.jar")
// AT3: Paperclip's Mojang server, patched JAR and libraries, one directory per build, outside every EULA fixture.
fun paperCacheDir(build: String) = layout.buildDirectory.dir("paper-cache/$paperMinecraft-$build")
val paperCache = paperCacheDir(paperBuild)
val paperServer = paperServerJar(paperBuild)
val unqualifiedPaperServer = paperServerJar(unqualifiedPaperBuild)

val paperDownloads = paperBuilds.mapValues { (build, sha256) ->
    tasks.register("downloadPaper$build") {
        description = "Downloads the pinned Paper $paperMinecraft build $build server JAR (checksum verified)."
        val target = paperServerJar(build)
        val name = "paper-$paperMinecraft-$build.jar"
        outputs.file(target)
        doLast {
            val file = target.get().asFile
            file.parentFile.mkdirs()
            val temporary = File(file.path + ".part")
            URI("https://fill-data.papermc.io/v1/objects/$sha256/$name").toURL().openStream().use { input ->
                Files.copy(input, temporary.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
            val actual = MessageDigest.getInstance("SHA-256").digest(temporary.readBytes())
                .joinToString("") { "%02x".format(it) }
            if (actual != sha256) {
                temporary.delete()
                throw GradleException("$name checksum mismatch: $actual")
            }
            Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
val downloadPaperServer = paperDownloads.getValue(paperBuild)
val downloadUnqualifiedPaperServer = paperDownloads.getValue(unqualifiedPaperBuild)

// AT3: LuckPerms for Bukkit/Paper 5.5.95, the newest Modrinth release declaring Paper 26.3 (published 2026-12-10;
// api.modrinth.com/v2/project/luckperms/version, checked 2026-12-12). Modrinth lists its SHA-512
// 4d9fab157dafa710...db111648f; the SHA-256 below was computed from that same download. Test fixture only.
val luckPermsJar = layout.buildDirectory.file("luckperms/LuckPerms-Bukkit-5.5.95.jar")
val downloadLuckPerms by tasks.registering {
    description = "Downloads the pinned LuckPerms fixture for the AT3 Paper permission case (checksum verified)."
    val target = luckPermsJar
    outputs.file(target)
    doLast {
        val url = "https://cdn.modrinth.com/data/Vebnzrzj/versions/kDV5uNjT/LuckPerms-Bukkit-5.5.95.jar"
        val expected = "f559bad1effa0eaa00f44191d13512dcce962f271186043ed7ee1c10f39f36cf"
        val file = target.get().asFile
        file.parentFile.mkdirs()
        val temporary = File(file.path + ".part")
        URI(url).toURL().openStream().use { input ->
            Files.copy(input, temporary.toPath(), StandardCopyOption.REPLACE_EXISTING)
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(temporary.readBytes())
        val actual = digest.joinToString("") { "%02x".format(it) }
        if (actual != expected) {
            temporary.delete()
            throw GradleException("LuckPerms checksum mismatch: $actual")
        }
        Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }
}

loom {
    runs {
        scenarios.forEach { (name, jars) ->
            register("gameTest$name") {
                client()
                name("Unified Server runtime ($name)")
                runDir(acceptanceProfile ?: "build/run-gametest-$name")
                if (acceptanceProfile != null) {
                    property("unified.acceptance.case", providers.environmentVariable("UNIFIED_ACCEPTANCE_CASE").get())
                    property("org.lwjgl.openal.libname", providers.environmentVariable("UNIFIED_ACCEPTANCE_OPENAL").get())
                }
                if (acceptanceNetwork != null) {
                    property("unified_server.test.network", acceptanceNetwork)
                }
                if (name == "FabricDedicatedSa3" || name == "PaperSa4" || name == "Sa3Guest") {
                    programArgs("--username", if (name == "Sa3Guest") "Sa3Guest" else "Sa3Host")
                }
                if (name == "FabricDedicatedQuitPing") {
                    vmArg("-Xbootclasspath/a:" + dnsProbe.get().archiveFile.get().asFile.absolutePath)
                }
                if (name == "PaperSa4") {
                    property("unified_server.test.sa4.fixture", sa4PaperJar.get().archiveFile.get().asFile.absolutePath)
                }
                if (name == "PaperSa4Unqualified") {
                    property("unified_server.test.sa4.unqualified", unqualifiedPaperServer.get().asFile.absolutePath)
                    property("unified_server.test.sa4.unqualifiedCache",
                        paperCacheDir(unqualifiedPaperBuild).get().asFile.absolutePath)
                }
                if (name.startsWith("Lan")) {
                    programArgs("--username", if (name == "LanHost") "AT3Host" else "AT3Guest")
                }
                property("fabric.client.gametest")
                property("fabric.client.gametest.modid", "unified_server_runtime_test")
                property("unified_server.test.scenario", name)
                if (jars.isNotEmpty()) {
                    property("fabric.addMods", (rootProject.extra["addedMods"] as (List<File>) -> String)(jars.map { jarFile(it) }))
                }
                if (name.endsWith("ForgeDedicated")) {
                    val loader = name.removeSuffix("Dedicated").lowercase()
                    property("unified_server.test.loader", loader)
                    property("unified_server.test.fabric.install",
                        rootProject.file("tests/packaged/run/server-$loader" + if (minecraft == "26.3") "" else "-$minecraft").absolutePath)
                    property("unified_server.test.fabric.dir",
                        acceptanceServerDir ?: layout.buildDirectory.dir("run-$loader-server").get().asFile.absolutePath)
                    property("unified_server.test.fabric.mods", loaderServerJar(loader).absolutePath)
                }
                serverMods[name]?.let { withCompanion ->
                    property("unified_server.test.fabric.install", fabricServerInstall.get().asFile.absolutePath)
                    property("unified_server.test.fabric.dir",
                        acceptanceServerDir ?: layout.buildDirectory.dir("run-fabric-server").get().asFile.absolutePath)
                    val mods = (if (withCompanion) listOf(jarFile(serverJar)) else listOf()) +
                        fabricApiRuntime.singleFile
                    property("unified_server.test.fabric.mods", mods.joinToString(File.pathSeparator) { it.absolutePath })
                }
                if (name == "Sa1Paper") {
                    property("unified_server.test.sa1.paperPlugin", sa1PaperJar.get().archiveFile.get().asFile.absolutePath)
                }
                if (name.startsWith("Paper") || name == "Sa1Paper") {
                    property("unified_server.test.paper.server", paperServer.get().asFile.absolutePath)
                    property("unified_server.test.paper.plugin",
                        (frozenPaperJar ?: paperPluginJar.get().archiveFile.get().asFile).absolutePath)
                    // Isolated: only this test uses it, and its eula.txt is accepted (or not) by a person, never here.
                    // AT3 passes the PO's authorized fixture instead.
                    property("unified_server.test.paper.dir",
                        acceptanceServerDir ?: layout.buildDirectory.dir("run-paper").get().asFile.absolutePath)
                    property("unified_server.test.paper.cache", paperCache.get().asFile.absolutePath)
                    property("unified_server.test.paper.luckperms", luckPermsJar.get().asFile.absolutePath)
                }
                ideConfigGenerated(false)
            }
        }
    }
}

scenarios.forEach { (name, jars) ->
    tasks.matching { it.name == "runGameTest$name" }.configureEach {
        dependsOn(jars.filter { (it != qolJar || frozenClientJar == null) && (it != serverJar || frozenServerJar == null) })
        if (name == "Sa1Paper") {
            dependsOn(downloadPaperServer, sa1PaperJar)
        }
        if (name.startsWith("Paper")) {
            dependsOn(downloadPaperServer)
            if (frozenPaperJar == null) dependsOn(paperPluginJar)
        }
        if (name == "PaperLuckperms") {
            dependsOn(downloadLuckPerms)
        }
        if (name == "FabricDedicatedQuitPing") {
            dependsOn(dnsProbe)
        }
        if (name == "PaperSa4") {
            dependsOn(sa4PaperJar)
        }
        if (name == "PaperSa4Unqualified") {
            dependsOn(downloadUnqualifiedPaperServer)
        }
        if (name in serverMods) {
            dependsOn(installFabricServer)
            if (frozenServerJar == null) dependsOn(serverJar)
        }
    }
}

// SC4.1: the Paper benchmark (development only). A real Paper process runs the benchmark plugin, which drives the
// production PaperCompanion with simulated players through Paper's own Messenger, then writes a Markdown and JSON
// summary to build/paper-benchmark/ and stops the server. It shares the isolated run-paper directory (and its
// eula.txt, accepted by a person, never here) but uses its own world, bench-world; no Fabric client is involved.
val paperBenchmarkJar = project(":plugins:paper").tasks.named<Jar>("benchmarkJar")
val runPaperBenchmark by tasks.registering {
    group = "verification"
    description = "Runs the SC4.1 Unified Server Paper benchmark in an isolated real Paper server (needs eula=true)."
    dependsOn(downloadPaperServer, paperBenchmarkJar)
    val dir = layout.buildDirectory.dir("run-paper")
    val report = layout.buildDirectory.file("paper-benchmark/paper-benchmark.md")
    val serverLog = layout.buildDirectory.file("paper-benchmark/server.log")
    val server = paperServer
    val plugin = paperBenchmarkJar.flatMap { it.archiveFile }
    val javaExe = javaToolchains.launcherFor { languageVersion = JavaLanguageVersion.of(25) }
        .map { it.executablePath.asFile.absolutePath }
    outputs.upToDateWhen { false }
    doLast {
        val root = dir.get().asFile.toPath()
        Files.createDirectories(root)
        val eula = root.resolve("eula.txt")
        if (!Files.exists(eula) || Files.readAllLines(eula).none { it.trim() == "eula=true" }) {
            logger.warn("BLOCKED, not run: $eula does not say eula=true. The benchmark never accepts the Minecraft " +
                "EULA; the person running it does, in that isolated directory.")
            return@doLast
        }
        Files.writeString(root.resolve("server.properties"), listOf("online-mode=false", "server-ip=127.0.0.1",
            "server-port=0", "level-name=bench-world", "level-type=minecraft:flat", "generate-structures=false",
            "spawn-protection=0", "spawn-monsters=false", "view-distance=4", "simulation-distance=4",
            "max-players=4", "motd=Unified SC4.1 benchmark", "enable-rcon=false", "enable-query=false", "")
            .joinToString("\n"))
        val plugins = Files.createDirectories(root.resolve("plugins"))
        Files.list(plugins).use { old ->
            old.filter { it.fileName.toString().startsWith("unified-server-paper-") }.toList().forEach(Files::delete)
        }
        val pluginJar = plugin.get().asFile.toPath()
        Files.copy(pluginJar, plugins.resolve(pluginJar.fileName))
        val target = report.get().asFile
        target.parentFile.mkdirs()
        val process = ProcessBuilder(javaExe.get(), "-Xms2G", "-Xmx2G",
            "-Dunified.test.instance=:tests:server-runtime:runPaperBenchmark", "-Dunified.bench.report=${target.absolutePath}",
            "-jar", server.get().asFile.absolutePath, "--nogui")
            .directory(root.toFile()).redirectErrorStream(true)
            .redirectOutput(serverLog.get().asFile).start()
        process.outputStream.close()
        if (!process.waitFor(30, TimeUnit.MINUTES)) {
            process.destroyForcibly()
            throw GradleException("The Paper benchmark did not finish in 30 minutes")
        }
        Files.list(plugins).use { old ->
            old.filter { it.fileName.toString().startsWith("unified-server-paper-") }.toList().forEach(Files::delete)
        }
        if (!target.exists()) {
            throw GradleException("The Paper benchmark wrote no report; see build/paper-benchmark/server.log")
        }
        logger.lifecycle("Paper benchmark report: ${target.absolutePath}")
    }
}

// BL-SA1: what tests/packaged/settings.sh adds to an installed Fabric game beside the packaged client: this module as it
// runs there (remapped before 26.1), Fabric API and its client game test module, which production Fabric API leaves out.
val gameTestApi = configurations.detachedConfiguration(
    dependencies.create("net.fabricmc.fabric-api:fabric-api:${project.extra["clientApi"] as String}"))
tasks.register<Sync>("installedMods") {
    description = "Collects the test mods for an installed Fabric game (tests/packaged/settings.sh)."
    from(productionJar(":tests:server-runtime"), fabricApiRuntime)
    from(rootProject.extra["olderGameTests"] as File? // 1.21 to 1.21.3 have no module of their own
        ?: gameTestApi.filter { it.name.startsWith("fabric-client-gametest-api-v1-") })
    into(layout.buildDirectory.dir("installed-mods"))
}
