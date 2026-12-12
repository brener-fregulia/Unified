# Versioning and Release Policy

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
All rules in this document are **[Approved]** (M0.1.1) unless marked otherwise.

## Independent module versions [Approved 2026-11-26]

> **Target decided (Q-R4 [Approved 2026-12-08]):** with one client product
> and one server product, each has its own version, changelog and tags
> `client/v…`, `server/v…` ([consolidation discovery §5.4](../discovery/unified-consolidation-java-rust.md#54-versions-proposed-q-r4)).
> **In effect for the client since R1 (2026-12-08).** The server companions
> keep their own versions until server consolidation. No tag exists yet.

Project Unified holds a few independently versioned products
([monorepo](../architecture/monorepo.md)). The rules below apply to **each
product separately**:

- **Unified Client** declares `mod_version` and `archives_base_name` in
  [`client/gradle.properties`](../../client/gradle.properties), shared by
  `:client:common`, `:client:fabric` and `:client:neoforge`. R1 kept the
  value QoL and Optimizations both had, `26.3.0-alpha.1-SNAPSHOT` (nothing was
  released, so no version was skipped or reused). Changelog:
  [client/CHANGELOG.md](../../client/CHANGELOG.md); tags `client/v…`. The
  former tags `qol/v…`, `optimizations/v…` and `settings/v…` were never
  created and are retired; the former histories are in `client/history/`.
- The root project is an aggregator with no publishable version, and no
  project inherits a version from it. Changing one product's version never
  changes another's metadata, JAR name or release artifacts.
- **Unified Settings** no longer has a version or contract line of its own
  (it was `1.3.0`, contract `1.2`): since R1 it is an internal part of the
  client.
- **Unified Protocol (Library)** (`libs/protocol/gradle.properties`) uses
  plain SemVer and starts at `0.1.0-SNAPSHOT` (SC1, 2026-12-03): it is not
  released or tagged; since SC2 the client (formerly QoL) and Unified Server Fabric nest it, and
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

## Public changelog and feature history [Approved 2026-12-10]

The root [`CHANGELOG.md`](../../CHANGELOG.md) is the **public** changelog:
Keep a Changelog 1.1.0, **English only**, starting with the first official
release (pre-release development is not reconstructed as releases). It
supersedes any proposal for a separate Portuguese root changelog; localized
(en-US, pt-BR) version history and per-feature public history are published
on the official website. The product changelogs below stay the technical
development records. Policy, feature history and the release-commit
workflow: [release plan §9](release-plan.md#9-public-changelog-and-feature-history).

## Changelog maintenance [Approved]

Each product's changelog ([Unified Client](../../client/CHANGELOG.md),
[Unified Server Fabric](../../mods/server/CHANGELOG.md),
[Unified Server Paper](../../plugins/paper/CHANGELOG.md)) follows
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

The first official release's version, maturity classification and date
are undecided (Q-REL1); it is not assumed to be stable.

## Future automation [Proposed]

Automation (CI builds, tag-triggered publishing, changelog checks) may be
added later with approval. It must keep releases explicit: no release or
tag from an ordinary commit. Nothing is automated yet.

## MV0 multi-version proposal (2026-12-11)

**[Proposed]** Give each product an independent Minecraft-neutral version
and identify exact game and loader/platform targets in artifact names,
metadata and a manifest. See the [proposal and R4 review](../architecture/multi-version-client.md#product-versions-and-packaging-proposed).
Current coordinates and tags are governed by the approved policy above
until the PO decides. Published versions stay immutable.


## Minecraft support lifecycle [Approved 2026-12-11, PO clarification]

REL1 targets every Minecraft Java release from 1.21 through 26.4, including
patch releases. Fabric, Forge and NeoForge are required wherever officially
available and technically applicable. Record absent upstream combinations
as inapplicable with evidence. Record unverified compatibility separately
and validate every advertised combination, including explicitly classified
beta combinations. JEI, REI and EMI are required where applicable. Maintain
a separate matrix for optional server companions. Minecraft 1.20.x is
optional future work. Java 21 and 25 cover the mandatory client matrix.

| Classification | Meaning | Maintenance |
| --- | --- | --- |
| Current | Latest supported Minecraft release | Active feature development and fixes |
| Supported | Older modern release lines inside their rolling support windows | Maintained fixes and compatible improvements |
| Legacy | Retroactive REL1 targets without a guaranteed maintenance window | Discretionary updates, including exceptional security fixes |
| EOL | Previously supported lines past their rolling support windows | Discretionary updates, including exceptional security fixes |

Modern lines have independent rolling one-year windows tied to **Unified's
availability on the corresponding next-year Minecraft line**. The upstream
Minecraft launch or the passage of a calendar year alone does not close a
window. At the transition, provide a final planned maintenance update for
the outgoing line and mark it EOL.

| Modern line | Ends when Unified is available for |
| --- | --- |
| 26.1 (including its patch releases) | 27.1 |
| 26.2 | 27.2 |
| 26.3 | 27.3 |
| 26.4 | 27.4 |

Continue this rule for subsequent modern lines. If Mojang changes release
cadence or version numbering, the PO reviews the policy. At REL1, plan
26.4 as Current, 26.1–26.3 as Supported and the retroactive 1.21.x set as
Legacy, subject to exact runtime validation and actual release availability.
Features and improvements added after REL1 are mandatory for Current.
The REL1 feature and autonomous-acceptance gates still apply to every
advertised initial-release combination.

Support status is tracked per Minecraft line, independently of Unified
product versions, loader compatibility and build maturity
(Development, Preview, Production and public release channel). Independent
product numbering is preferred. Exact coordinates and artifact grouping
remain the [MV0 proposal](../architecture/multi-version-client.md#product-versions-and-packaging-proposed).

Keep continuous automated acceptance coverage for Current and Supported
lines after REL1. Use targeted historical jobs when changing shared code
or preparing an older-line update. Preserve historical build inputs,
dependency pins, compatible toolchains, runnable test adapters and
archived downloads for Legacy and EOL artifacts. A per-commit full
historical runtime sweep is outside the maintenance cadence.

**[Proposed]** Future website and artifact metadata should expose exact
Minecraft versions, loader, Java requirement, Unified product version,
build maturity, support classification, archived artifact/checksum links
and applicable maintenance transition. Derive lifecycle presentation from
a reviewed record of Unified availability and transitions, with dates
when known. Website and publishing implementation require separate approval.
