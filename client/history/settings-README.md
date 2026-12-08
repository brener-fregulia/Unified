# Unified Settings (Library)

> **Frozen history (R1, 2026-12-08).** This module is now part of Unified Client; new changes go to
> [client/CHANGELOG.md](../CHANGELOG.md). Paths in this file refer to the former module layout.

The shared settings workspace of the Unified mods: one "Unified Settings…"
button in Options, one key (default U), one screen in which each installed
Unified mod shows its features. Players never install it: every Unified mod
nests it, and the loader keeps one copy. Architecture and contract:
[unified-settings-integration.md](../../docs/architecture/unified-settings-integration.md)
(multi-loader layout in §24). Changes: [CHANGELOG.md](settings-CHANGELOG.md).

## Layout (since MDA1c, 2026-12-08)

| Directory | Gradle project | What it is |
| --- | --- | --- |
| `gradle.properties` | `:libs:settings` | The library version (`mod_version`, SemVer) and base name, shared by the three projects below; `:libs:settings` itself builds nothing except an aggregate `build` |
| `common/` | `:libs:settings:common` | Loader-independent code: the provider contract (`api/`), `config/WorkspacePreferences` (the `config.json` file), `registry/ProviderRegistry`, the workspace screen (`ui/`), the shared entry points `ui/SettingsEntry` (key, Options button, title-screen key, client tick) and `platform/SettingsPlatform`; translations; all unit tests. Compiled by Loom against the client-only vanilla Minecraft JAR, with no loader on the class path; javac `-Werror` |
| `fabric/` | `:libs:settings:fabric` | `unified-settings-<v>.jar`, Fabric mod `unified_settings`: `UnifiedSettingsClient` (Fabric events) and `platform/LoaderSettingsPlatform` (Fabric config directory and `unified-settings` entrypoints). It compiles `common/` sources and its own in one Loom compilation, so the JAR is the same one the Fabric mods have always nested |
| `neoforge/` | `:libs:settings:neoforge` | `unified-settings-neoforge-<v>.jar`, NeoForge mod `unified_settings`: `neoforge/UnifiedSettingsNeoForge` (NeoForge events) and `platform/LoaderSettingsPlatform` (`FMLPaths.CONFIGDIR`, `modproperties`), plus the classes of `common/` as Loom compiled them. ModDevGradle. **Not distributed** until a NeoForge Unified mod nests it |

## Loader seams

Shared code needs two things from a loader, both behind
`SettingsPlatform`: the configuration directory (the file stays
`<config>/unified_settings/config.json` on both loaders) and the provider
candidates. Each adapter JAR contains exactly one class named
`unified.settings.platform.LoaderSettingsPlatform`; `SettingsPlatform.current()`
loads it on first use, from whichever thread asks first, so it never depends
on mod construction order (NeoForge constructs mods on parallel worker
threads).

How a Unified mod declares its provider:

| Loader | Declaration |
| --- | --- |
| Fabric | `fabric.mod.json`: `"entrypoints": { "unified-settings": ["<provider class>"] }` (unchanged) |
| NeoForge | `neoforge.mods.toml`: `[modproperties.<modid>]` then `unified_settings_provider = "<provider class>"` (a string or a list); a Kotlin `object` is read from `INSTANCE`, any other class needs a public no-argument constructor |

Entry points: Fabric registers the key with `KeyMappingHelper`, the tick with
`ClientTickEvents.END_CLIENT_TICK`, the Options button with
`ScreenEvents.AFTER_INIT` and the title-screen key with
`ScreenKeyboardEvents.afterKeyPress`. NeoForge uses `RegisterKeyMappingsEvent`
(mod bus), `ClientTickEvent.Post`, `ScreenEvent.Init.Post` and
`ScreenEvent.KeyPressed.Post`; its mod class is `dist = CLIENT`, so a
dedicated server never loads it.

## Kotlin runtime

The library is Kotlin 2.4.21 and never bundles the Kotlin runtime: Fabric
Language Kotlin `>=1.14.2+kotlin.2.4.21` on Fabric, Kotlin for Forge
`[6.5.0,)` on NeoForge (both required in the mod metadata; without them the
loader refuses to start and names the missing mod).

## Build and test

```sh
./gradlew :libs:settings:build                    # common (unit tests), fabric, neoforge
./gradlew :tests:settings-runtime:runGameTestBoth  # Fabric runtime game test (also QolOnly, OptimizationsOnly)
./gradlew :tests:settings-neoforge-runtime:runClient   # NeoForge runtime smoke test (development client)
tests/packaged/settings.sh install neoforge|fabric     # once: official installers, disposable directories
tests/packaged/settings.sh start neoforge [nested|duplicate|no-kotlin]
tests/packaged/settings.sh start fabric [both|no-kotlin]
```

The game runs open a real window and are local only; CI
(`.github/workflows/settings.yml`) compiles and unit-tests the three projects
and compiles both runtime-test projects. `tests/packaged/settings.sh` lists
what it installs (pinned SHA-1, no licence prompt, no account, never
`~/.minecraft`) and which JARs it builds on.
