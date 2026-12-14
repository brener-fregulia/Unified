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

## Product version scheme [Approved 2026-12-12]

PO decision "Modern-First Development and Versioning".

Supersedes the MV0 proposal of a Minecraft-independent product version and
generalizes the earlier `MC_MAJOR.MC_MINOR.MOD_REVISION` structure (every
version valid under it keeps its meaning, including the current
`26.3.0-alpha.1-SNAPSHOT`).

```text
<minecraft_version>.<unified_revision>[-prerelease]
```

| Component | Meaning |
| --- | --- |
| `minecraft_version` | The exact Minecraft Java release the artifact targets, written exactly as Mojang publishes it: `1.21`, `1.21.11`, `26.1`, `26.1.1`, `26.4` |
| `unified_revision` | Unified's revision for that target, starting at `0` |
| `prerelease` | Optional `alpha.N`, `beta.N` or `rc.N` (N ≥ 1) |

Examples: `26.4.0`, `26.4.1`, `26.4.0-alpha.1`, `1.21.11.0`.

- **Revisions are independent per Minecraft target.** `26.3.4` and
  `26.4.1` say nothing about each other; the same fix may carry different
  revisions on different targets, and a revision number is never
  coordinated across targets.
- **Distribution file names [Approved].** Preferred:
  `unified-client-<version>.jar` and `unified-server-<version>.jar`, for
  example `unified-client-26.4.0.jar`. Where universal packaging is not
  technically safe, a loader or platform suffix is added:
  `unified-<product>-<version>-<loader>.jar`, with `<loader>` one of
  `fabric`, `neoforge`, `forge`, `paper` (for example
  `unified-server-26.4.0-paper.jar`, the Q-U2 fallback, or a Forge client
  per [R4-S0](../discovery/universal-jar-feasibility.md#24-r4-s0-dedicated-server-revisit-2026-12-12)).
  Which artifacts need a suffix is decided per target by packaging
  evidence (R4), never assumed. **R4-S1 (2026-12-14):** the universal
  server JAR uses the preferred name (`unified-server-26.3.0-alpha.1-SNAPSHOT.jar`
  on 26.3, Fabric and Paper; the 26.4 one on Fabric). The loader-specific
  fallbacks are development artifacts named
  `unified-server-<version>-<platform>.jar` (for example
  `unified-server-26.3.0-alpha.1-SNAPSHOT-paper.jar`) and are published only
  where necessary (**[Approved 2026-12-14]**, Q-R4S1-2).
- **Independent version lines [Approved].** Configuration schema versions
  (MV1 addendum), the Unified Protocol V1 wire version (negotiated at run
  time) and the internal protocol library version are independent of the
  product version and never derived from it.
- **Not SemVer [Approved].** Do not assume ordinary SemVer compatibility.
  A version with a three-part Minecraft release has four numeric
  components and is not valid SemVer; a revision change carries no
  compatibility promise; SemVer range operators are never used for
  Unified versions. Tools parse and compare them only by the rules below.

### Parsing and comparison [Approved 2026-12-12, MV1 brief]

Proposed 2026-12-12 and approved by the PO in the MV1 brief, together with
Q-VER1 and Q-VER2. Implemented in `libs/core` (`unified.core.version.UnifiedVersion`
and `MinecraftReleases`, with the reviewed release catalog
`minecraft-releases.txt`) and checked by `UnifiedVersionTest`, which also
parses every product version in the repository.

**Grammar.**

```text
version    = minecraft "." revision [ "-" stage "." number ] [ "-SNAPSHOT" ]
minecraft  = numeric ( "." numeric )+        ; an exact Minecraft release identifier
revision   = numeric
stage      = "alpha" | "beta" | "rc"
number     = positive integer
numeric    = "0" | [1-9][0-9]*               ; no leading zeros
```

**Parsing.** Remove a trailing `-SNAPSHOT` (local builds only, never
published). Split the rest at the first `-` into core and prerelease. Split
the core on `.`: there must be at least three numeric components; the
**last one is always the Unified revision** and everything before it is the
Minecraft release. The Minecraft part must match an entry of the reviewed
target catalog exactly (string equality, never padded: `26.1` is never
written `26.1.0`). Anything else (build metadata `+…`, other stage names,
leading zeros, Minecraft snapshots or pre-releases such as `26.5-pre1`) is
invalid.

| Version | Minecraft target | Revision | Prerelease |
| --- | --- | --- | --- |
| `26.4.0` | 26.4 | 0 | — |
| `26.4.0-alpha.1` | 26.4 | 0 | alpha 1 |
| `26.1.1.0` | 26.1.1 (patch release) | 0 | — |
| `26.1.1` | 26.1 | 1 | — |
| `1.21.11.0` | 1.21.11 | 0 | — |
| `1.21.1` | 1.21 | 1 | — |

**Patch releases.** Each exact Minecraft release (26.1, 26.1.1, 26.1.2) is
its own target with its own revision sequence. The support lifecycle still
groups them into one modern line ("26.1 including its patch releases").

**Comparison.** Two versions are ordered only when their Minecraft target
is identical. Within one target: compare the revision numerically; for
equal revisions, `alpha` < `beta` < `rc` < release (no suffix), and stage
numbers compare numerically (`alpha.2` < `alpha.10`); `X-SNAPSHOT` sorts
just before `X`. Versions for different targets have **no** upgrade or
compatibility relation; lists may order them by Minecraft release
chronology taken from the target catalog, never by numeric comparison of
the whole string.

| Ordered within 26.4 |
| --- |
| `26.4.0-alpha.1` < `26.4.0-alpha.2` < `26.4.0-beta.1` < `26.4.0-rc.1` < `26.4.0` < `26.4.1-alpha.1` < `26.4.1` |

**Q-VER1 (display) [Approved 2026-12-12, MV1 brief]:** Minecraft and
Unified versions are always displayed separately: every website entry,
release title and metadata description names the Minecraft release on its
own ("Unified 26.1.1 for Minecraft 26.1"; `UnifiedVersion.display()`),
because `26.1.1` (Minecraft 26.1, revision 1) and `26.1.1.0` (Minecraft
26.1.1, revision 0) are easy to misread.

**Q-VER2 (shared artifacts) [Approved 2026-12-12, MV1 brief]:** an
artifact whose same bytes pass acceptance on several Minecraft releases
keeps its original build target in its version and enumerates every
validated release in its metadata (`MinecraftReleases.validatedReleases`:
build target first, then chronology). No range is inferred.

**Further rules [Approved 2026-12-12, MV1 brief].**

- Revisions are independent per Minecraft target **and per product**.
- Compatibility is never inferred from version numbers alone.
- Future update selection (UPD1) must use explicit compatibility metadata
  (the exact validated releases, loader and platform) and the release
  channel, never version ordering across targets.
- `-SNAPSHOT` builds stay development-only and are never published
  (`UnifiedVersion.publishable()`).

### Loader metadata compatibility (Verified 2026-12-12, MV1)

The same string goes into `fabric.mod.json`, `neoforge.mods.toml`, Forge
`mods.toml` and `paper-plugin.yml`. Automated tests record how each
loader's own parser treats it:

| Behaviour | Unified rule | Fabric Loader 0.20.1 (`FabricVersionOrderTest`) | Maven artifact 3.10.0, FML on NeoForge and Forge (`MavenVersionOrderTest`) |
| --- | --- | --- | --- |
| Parses every form (`26.4.0`, `26.4.0-alpha.1`, `1.21.11.0`, `26.1.1.0`, `-SNAPSHOT`) | Valid | Yes, as a semantic version (four components allowed) | Yes |
| Order within one target, publishable versions | alpha < beta < rc < release, numbers numeric | Same | Same |
| `X-SNAPSHOT` vs `X` | Snapshot first | **Opposite** (`alpha.1-SNAPSHOT` after `alpha.1`, SemVer alphanumeric rule) | Same as Unified |
| `1.21.11.0` vs `1.21.11` (different targets) | Not ordered | **Equal** (zero padding) | **Equal** (trailing zeros insignificant) |
| Exact Minecraft releases in dependencies | Exact list | One predicate per release (`"1.21.11"` matches only 1.21.11) | `[1.21.11]`; several releases as a union `[26.1],[26.1.2]`; `[26.1]` also accepts the never-published `26.1.0` |

Consequences: snapshots are never published, so Fabric's snapshot order
does not matter outside development. No Unified artifact may declare a
dependency on another Unified artifact by version range across targets,
because both loaders equate `1.21.11.0` and `1.21.11`. Minecraft
dependencies are written as exact release lists. Paper does not compare
plugin versions. Forge's FML uses the same Maven artifact library as
NeoForge's (Static, R4-S0 §24.4); a Forge runtime check comes with the Forge
proof.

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

- Release tags use the product prefix and `v`: `client/v26.4.0`,
  `server/v1.21.11.0` (see Independent module versions; the earlier
  `qol/…` and `optimizations/…` forms were never created). No tag was ever
  created with the earlier unprefixed form.
- Commits never create releases or tags automatically.
- Tags and GitHub Releases are created only as part of a prepared release.

## Minecraft compatibility [Approved]

- The version string names the exact Minecraft target it was built for;
  it does not by itself claim compatibility with any other release.
- Exact supported Minecraft versions are declared in each loader's
  metadata and in the release information.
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

## MV0 multi-version proposal (2026-12-11) [Superseded 2026-12-12]

The proposal of an independent Minecraft-neutral product version is
**superseded** by the [product version scheme](#product-version-scheme-approved-2026-12-12).
Its other parts (exact targets in metadata and a manifest, maturity kept
separate) continue in the [multi-version architecture](../architecture/multi-version-client.md#product-versions-and-packaging).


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
(Development, Preview, Production and public release channel). Product
versions follow the [Minecraft-aligned scheme](#product-version-scheme-approved-2026-12-12);
artifact grouping follows the R4 packaging evidence.

**Modern-first sequencing [Approved 2026-12-12].** Development and
continuous acceptance concentrate on Minecraft 26.x; 1.21.11 is the Legacy
architectural reference; the remaining 1.21.x ports and their autonomous
acceptance move to the late pre-release milestone MV-Legacy. This changes
the order of work only: every advertised REL1 target still passes its
applicable acceptance before publication. **Legacy targets receive full
applicable acceptance before their initial publication and discretionary
maintenance afterwards.**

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
