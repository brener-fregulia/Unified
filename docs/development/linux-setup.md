# Linux Development Setup

How to build, run and test Project Unified (Unified: QoL and Unified: Optimizations) on Linux. The same Gradle build is used
on Windows and Linux; there is no separate Linux build. Commands below use
`./gradlew` (on Windows, `.\gradlew.bat` with the same task names).

## Requirements

| Item | Version | Where it is pinned |
| --- | --- | --- |
| JDK | 25 (Temurin recommended) | `build.gradle.kts` (toolchain 25) |
| Gradle | from the wrapper (do not install Gradle) | `gradle/wrapper/gradle-wrapper.properties` |
| Minecraft, Fabric Loader, Fabric API | `minecraft_version`, `loader_version`, `fabric_api_version` | [`gradle.properties`](../../gradle.properties) |
| Graphics, for clients and game tests | OpenGL 4.5 driver (Mesa or vendor) and a desktop session (X11 or Wayland) | — |

Minecraft brings its own LWJGL and SDL natives; no extra libraries are
needed to build. The optional narrator needs the system `flite` library;
without it the client logs `Failed to load library flite` and continues.

## 1. Java 25

Any of these works; Gradle needs a JDK 25 as its runtime.

**Arch / CachyOS packages.** List the available OpenJDK packages, install the
JDK 25 one, and select it:

```sh
pacman -Ss openjdk | grep -i jdk
sudo pacman -S <the JDK 25 package listed above>
archlinux-java status
sudo archlinux-java set <the java-25 environment listed by status>
```

**User-local JDK (no root).** Download the Temurin 25 JDK for Linux x64 from
[adoptium.net](https://adoptium.net/temurin/releases/?version=25), extract it
under `~/.jdks/`, and point the shell at it:

```sh
export JAVA_HOME="$HOME/.jdks/<extracted jdk-25 folder>"
export PATH="$JAVA_HOME/bin:$PATH"
```

Check what Gradle will use (look for `Launcher JVM: 25…`):

```sh
java -version
./gradlew --version
```

## 2. Clone and build

Keep the checkout on a Linux filesystem (under `$HOME`). On WSL2, do not build
inside `/mnt/c` or `/mnt/d`: it is much slower and file permissions differ.

```sh
git clone https://github.com/brener-fregulia/Unified.git
cd Unified
./gradlew clean build
```

`gradlew` is committed as executable with LF line endings
([`.gitattributes`](../../.gitattributes)). If a copy lost the bit, run
`chmod +x gradlew`.

The build runs every project's unit tests and writes the client to
`client/fabric/build/libs/unified-client-<version>.jar` (also collected and
verified in `dist/`). It is client-only and contains no development fixtures.
Build only the client with
`./gradlew :client:common:build :client:fabric:build :client:neoforge:build`.

The build also compiles the interim NeoForge adapter of the client
(`client/neoforge`, ModDevGradle; Settings only, since MDA1c/R1). The first build downloads NeoForge
26.3.0.119 and prepares its Minecraft artifacts (a few minutes and several
hundred MB under `~/.gradle`, once); it runs that tooling on Java 25, so no
other JDK is needed. Since R2.4 no Kotlin for Forge is needed. Nothing NeoForge goes into
`dist/` ([client README](../../client/README.md)).

## 3. Development client and game tests

```sh
./gradlew :client:fabric:runClient                # Minecraft with Unified, files in client/fabric/run/
./gradlew :client:fabric:runGameTestTargetinfo    # one automated client game test
```

Game tests open a real window, so they need a desktop session. They use only
disposable folders under `client/fabric/build/run-gametest*` and save screenshots there.
The task list and optional comparison runs are described in the
[client README](../../client/README.md#building-and-testing).

**Opening test windows on another monitor (optional, KDE Plasma).** On Wayland
a game cannot place its own window. With `-Punified.test.windowOutput=OUTPUT`
(or `UNIFIED_TEST_OUTPUT=OUTPUT`; list outputs with `kscreen-doctor -o`), the
test gate starts `tests/packaged/kwin_place.py` next to each client run: a
temporary KWin script moves only that game's windows to `OUTPUT` and hands
focus back, and is unloaded when the game ends (log: `kwin-place.log` in the
run directory). Nothing else on the desktop changes. Without KWin, or with an
output name the session does not have, the window opens as usual. To make it
permanent for your machine, put `unified.test.windowOutput=OUTPUT` in
`~/.gradle/gradle.properties`. `tests/packaged/settings.sh` reads
`UNIFIED_TEST_OUTPUT` too (default `HDMI-A-1`, `none` disables it).
Check the helper with `python3 -I tests/packaged/test_kwin_place.py`.

```sh
./gradlew :client:fabric:runGameTestTargetinfo -Punified.test.windowOutput=HDMI-A-1
```

## 4. Testing a build in Prism Launcher

1. Create an instance for the Minecraft version in `gradle.properties`, with
   the Fabric Loader version from `loader_version`.
2. **Edit instance → Settings → Java:** pick a Java 25 installation
   (Prism lists detected ones; **Auto-detect** or **Browse** if needed).
3. **Edit instance → Mods → Download mods:** add Fabric API, matching
   `fabric_api_version` or newer for the same Minecraft version. Fabric
   Language Kotlin is not needed since R2.4 (an instance may keep it for
   other mods; Unified runs either way).
4. **Mods → Add file:** choose `dist/unified-client-<version>.jar` (remove any
   older `unified-qol-*`, `unified-optimizations-*` or `unified-settings-*` JAR).
   Alternatively use **Folder** on the instance to open its `mods`
   folder; Prism opens the right path, so it never needs to be typed or
   hardcoded.

Use a dedicated test instance, not one holding worlds you care about.

## 5. Troubleshooting: certificate errors from Loom

If configuration fails with `Failed to download
https://piston-meta.mojang.com/... unable to find valid certification path`,
check the network before the JDK:

```sh
curl -sS -o /dev/null https://piston-meta.mojang.com/mc/game/version_manifest_v2.json
```

An error naming a different certificate (for example a "Blocked Page")
means a DNS or web filter on the network blocks Mojang's or Fabric's hosts;
build on another network. `--offline` did not help on the audited machine:
Loom still needed the version manifest although the Minecraft JARs were
cached. Details: [CachyOS audit](cachyos-environment-audit.md) §5.

## 6. Optional native tools (research only)

No Unified module needs Rust or Vulkan SDK tools. For the Rust and Graphics
discoveries ([Rust feasibility](../discovery/rust-native-aot-feasibility.md),
[Graphics](../discovery/unified-graphics-rust-vulkan.md)) on Arch / CachyOS:

```sh
rustup default stable                       # via the rustup package or rustup.rs
sudo pacman -S vulkan-tools vulkan-validation-layers shaderc spirv-tools
vulkaninfo --summary                        # lists the Vulkan ICDs and devices
```

Never build distributable native libraries with `-C target-cpu=native` or on
a recent-glibc host; see the feasibility document §9.

## 7. WSL2 notes

- WSLg provides the display (`DISPLAY` and `WAYLAND_DISPLAY` are set).
  Minecraft's SDL falls back to XWayland on it.
- Rendering may use Mesa's software renderer (`llvmpipe`): the client and game
  tests work but slowly, and frame rates say nothing about real hardware.
- A passing WSL2 run is not a native Linux validation: drivers, compositors
  and input differ on a real desktop.
