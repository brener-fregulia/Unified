# Versioning and Release Policy

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
All rules in this document are **[Approved]** (M0.1.1) unless marked otherwise.

## Independent module versions [Approved 2026-11-26]

> **Target decided (Q-R4 [Approved 2026-12-08]):** with one client product
> and one server product, each has its own version, changelog and tags
> `client/v…`, `server/v…` ([consolidation discovery §5.4](../discovery/unified-consolidation-java-rust.md#54-versions-proposed-q-r4)).
> It takes effect with the consolidated products (R1 onward); until then
> the rules below apply unchanged. No tag exists yet.

Project Unified holds several independent mods ([monorepo](../architecture/monorepo.md)).
The rules below apply to **each mod separately**:

- Each module declares its own `mod_version` and `archives_base_name` in its
  own `gradle.properties` (`mods/qol/gradle.properties`,
  `mods/optimizations/gradle.properties`). The root project is an aggregator
  with no publishable version, and no module inherits a version from it.
- Changing one module's version never changes another module's metadata,
  JAR name or release artifacts.
- Each module keeps its own changelog: [Unified: QoL](../../mods/qol/CHANGELOG.md),
  [Unified: Optimizations](../../mods/optimizations/CHANGELOG.md).
- Release tags are namespaced by module: `qol/v26.3.0`,
  `optimizations/v26.3.0`, later `graphics/v26.3.0`.
- **Unified Settings (Library)** (`libs/settings/gradle.properties`) uses
  plain SemVer, starting at `1.0.0`, because its major version is the
  provider contract's compatibility line: within a major version only
  additions with defaults. Its tags are `settings/v1.0.0`. It is never
  published on its own; each mod nests the version it was built with.
- **Unified Protocol (Library)** (`libs/protocol/gradle.properties`) uses
  plain SemVer and starts at `0.1.0-SNAPSHOT` (SC1, 2026-12-03): it is not
  released or tagged; since SC2 QoL and Unified Server Fabric nest it, and
  since SC4 Unified Server Paper bundles it. Its version is independent of the wire
  protocol number it speaks (protocol V1 §10), which is negotiated at run
  time. Tags, when released, would be `protocol/v…`.
- **Unified Server Fabric** (`mods/server/gradle.properties`, SC2,
  2026-12-03) uses the mod scheme and starts at `26.3.0-alpha.1-SNAPSHOT`;
  tags, when the PO asks, `server-fabric/v…` (Q-SC8). Its changelog is
  `mods/server/CHANGELOG.md`.
- **Unified Server Paper** (`plugins/paper/gradle.properties`, SC4,
  2026-12-03) uses the same scheme and starts at
  `26.3.0-alpha.1-SNAPSHOT`; tags, when the PO asks, `server-paper/v…`
  (Q-SC8). Its changelog is `plugins/paper/CHANGELOG.md`. The plugin
  descriptor's `version` comes from this property.
- Starting versions: Unified: QoL keeps `26.3.0-alpha.1-SNAPSHOT`; Unified:
  Optimizations starts at `26.3.0-alpha.1-SNAPSHOT`; Unified: Graphics
  defines its own when created.

## Version structure [Approved]

```text
MC_MAJOR.MC_MINOR.MOD_REVISION[-PRERELEASE]
```

The scheme is SemVer-compatible and aligned with Minecraft release lines.

| Component | Meaning |
| --- | --- |
| `MC_MAJOR.MC_MINOR` | Target Minecraft release line (e.g. `26.3`). |
| `MOD_REVISION` | Mod revision within that line; starts at `0` for each new line. |
| `PRERELEASE` | Optional `alpha.N`, `beta.N` or `rc.N`. |

Examples, in release order:

| Version | Meaning |
| --- | --- |
| `26.3.0-alpha.1` | First alpha for the 26.3 line (first intended distributable version) |
| `26.3.0-alpha.2` | Second alpha |
| `26.3.0-beta.1` | First beta |
| `26.3.0-rc.1` | First release candidate |
| `26.3.0` | First stable release for the 26.3 line |
| `26.3.1` | Next mod revision for the 26.3 line |
| `26.4.0` | First stable release for the 26.4 line; revision reset to `0` |

## Release stages [Approved]

Stages progress `alpha` → `beta` → `rc` → stable. The number increments
within each stage (`alpha.1`, `alpha.2`, …) and restarts at `1` in the next
stage.

| Stage | Intent |
| --- | --- |
| `alpha` | Early testing; features and configuration may change. |
| `beta` | Feature-complete for the version; stabilization. |
| `rc` | Candidate for stable; only release-blocking fixes. |
| stable | No prerelease suffix. |

The intent column is **[Proposed]** guidance; the ordering is approved.

## Development identifier [Approved]

Before `26.3.0-alpha.1` is released, `26.3.0-alpha.1-SNAPSHOT` may be used as
a local build version when one becomes necessary. It is never published.

## Immutability [Approved]

- A published version is never changed, re-uploaded or reused.
- A fix to a published version is a new version.

## Git tags [Approved]

- Release tags use the module prefix and `v`: `qol/v26.3.0-alpha.1`,
  `optimizations/v26.3.0` (see Independent module versions). No tag was ever
  created with the earlier unprefixed form.
- Commits never create releases or tags automatically.
- Tags and GitHub Releases are created only as part of a prepared release.

## Minecraft compatibility [Approved]

- The version string identifies a release line, not exact compatibility.
- Exact supported Minecraft versions are declared in Fabric metadata
  (`fabric.mod.json`) and in the release information.
- No automatic compatibility claims are made for future Minecraft releases.

## Changelog maintenance [Approved]

Each module's changelog ([QoL](../../mods/qol/CHANGELOG.md),
[Optimizations](../../mods/optimizations/CHANGELOG.md)) follows
[Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).

- Record meaningful changes under `[Unreleased]`, not every commit.
- Use only the categories needed: Added, Changed, Deprecated, Removed, Fixed,
  Security. No empty categories.
- Always document breaking user-facing changes, configuration migrations and
  removed functionality.
- Do not invent versions, dates or functionality.
- A version section is created only when that release is prepared; its
  entries move from `[Unreleased]`.
- Comparison links are added only for tags that actually exist.

## Preparing a release manually [Approved process]

1. Confirm the acceptance criteria for the included work are validated.
2. Choose the next version according to this policy; confirm it was never
   published.
3. Set the build version and declared Minecraft compatibility.
4. Move relevant `[Unreleased]` entries to `## [X.Y.Z[-pre]] - YYYY-MM-DD`
   and update comparison links.
5. Commit (`chore: release <module> X.Y.Z[-pre]`), build and test that
   module's artifact (`./gradlew :mods:<module>:build`).
6. Create the annotated tag `<module>/vX.Y.Z[-pre]` and push it.
7. Publish the release with notes from the changelog section.

The commit message format in step 5 is **[Proposed]**.

## Future automation [Proposed]

Automation (CI builds, tag-triggered publishing, changelog checks) may be
added later with approval. It must keep releases explicit: no release or
tag from an ordinary commit. Nothing is automated yet.
