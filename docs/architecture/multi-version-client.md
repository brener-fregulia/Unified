# MV0 — Multi-version client architecture [Proposed]

The [compatibility census](../discovery/mv0-compatibility.md) defines every
target and the evidence available for it. The [monorepo](monorepo.md) and
[R0.1 spike](../discovery/universal-jar-feasibility.md) describe the current
build and the demonstrated 26.3 Fabric/NeoForge packaging experiment.

## Release scope overlay [Approved 2026-12-11, PO clarification]

REL1 targets the 18 releases from 1.21 through 26.4 on officially available,
technically applicable client loaders. Java 21 and Java 25 are required.
The 1.20.x/Java 17 investigations below are historical options for separately
authorized future work. This does not authorize ports.

## Modern-first sequencing [Approved 2026-12-12, PO decision]

- **Active scope:** Minecraft 26.x is the active development and
  continuous acceptance scope, starting from the working 26.3 baseline.
- **Legacy reference:** 1.21.11 is the Legacy architectural reference
  (it replaces 1.21.1 as the proposed Legacy anchor). Its proof shows that
  shared code, configuration, loader adapters and packaging support both
  the unobfuscated Java 25 line and the last obfuscated, remapped Java 21
  line. It is a proof of architecture, not a port of every feature or of
  the historical acceptance matrix.
- **MV-Legacy:** the remaining 1.21.x ports (1.21 through 1.21.10) and
  their autonomous acceptance move to MV-Legacy, a late pre-release
  milestone. Every advertised REL1 target still passes applicable
  acceptance before publication; only the order changes.
- **Tests:** scenarios and platform adapters are written once and
  parameterized by target (the AT manifest, fixtures and server adapters
  already are). The complete Legacy runtime matrix is not implemented
  before MV-Legacy.
- **Unchanged:** Fabric, Forge and NeoForge where officially available and
  technically applicable, applicable JEI, REI and EMI integrations, and
  the rolling one-year support lifecycle.

Keep compatibility and maintenance policy as independent manifest data.
Record exact Minecraft/loader/viewer/Java tuples and evidence at release.
Add a per-line support classification and next-year Unified availability
trigger for the post-release lifecycle. Track build maturity and product
version separately. Feed continuous CI from Current and Supported entries.
Retain pinned builds, test adapters and archived download evidence for
Legacy and EOL, with targeted jobs as needed. Optional companion targets
use their own coverage record.
[Lifecycle policy](../development/versioning.md#minecraft-support-lifecycle-approved-2026-12-11-po-clarification).

## Source and build layout

- Keep plain Java rules, configuration, locale-independent search, planner
  and Protocol V1 codec in reusable code with bytecode compatible with the
  lowest approved runtime they serve. Keep production feature ownership in its existing component.
  Move only audited code out of Fabric. Reuse existing core and settings
  interfaces where they already cover a seam.
- Share Minecraft-facing source within verified API families. Isolate render
  callbacks, input routing, stack access, resource reload, networking,
  mapping-sensitive Mixins and access metadata in small era adapters.
  Start with explicit source directories and narrowly typed boundary
  interfaces. Keep direct Minecraft types inside the family code.
- Isolate loader events, key registration, networking registration,
  metadata and optional mod discovery per loader. Keep viewer SPI bindings
  compile-only and initialized through that viewer's supported entry point.
  A missing viewer must never resolve its classes on the main startup path.
- Store game, loader, API, mapping, plugin, wrapper, Java and viewer pins
  in a reviewed target catalog. Drive packaging and CI selection from the
  same entries. Start with independent Gradle invocations per toolchain
  family and explicit modules inside compatible invocations. Reuse local
  sources or an immutable local build artifact. Introduce composites only
  when involved builds can run under the same Gradle/JVM.
- Preserve feature IDs, config paths, translations and user overrides.
  Decode old configs, preserve unknown keys, test upgrade and downgrade
  with disposable copies, and avoid writing unsupported newer schemas.
  Keep Protocol V1 payload meaning, resource IDs, vectors and capability
  negotiation. Adapt legacy custom payload and newer typed codecs at the
  boundary. Same Unified protocol does not imply cross-version vanilla login.

## Anchors and rollout

| Anchor | Question it answers | Initial proof |
| --- | --- | --- |
| 1.20.1 (optional research) | Can Java 17 and pre-components NBT share core with modern builds? What can the legacy NeoForged fork actually load? | Fabric and Forge client bootstrap, config, vanilla click, one HUD and recipe viewer. Isolated legacy NeoForged fork smoke if approved |
| 1.21.11 (Legacy reference, modern-first) | Can a Java 21, obfuscated and remapped core span Fabric, Forge and NeoForge next to the unobfuscated 26.x line, with shared configuration, adapters and packaging? | Bootstrap, configuration round trip, one HUD, vanilla click, typed networking and one viewer adapter per available loader; the full feature set and matrix wait for MV-Legacy |
| 1.21.1 and the other 1.21.x rows (MV-Legacy) | Which 1.21.x API deltas (1.21.2–1.21.5 items and registries, 1.21.6–1.21.10 GUI and render state) need their own adapters? | Ported and accepted late, in MV-Legacy, from the adapters proven on 1.21.11 |
| 26.4 | Can the unobfuscated Java 25 line support the latest rendering/input changes and current upstream beta dependencies? | Current 26.3 behavior baseline, then verified 26.4 deltas on all available loader builds. Paper separate |
| All remaining matrix rows | Which changes require their own source adapters and which patches can share tested bytes? | Compile, package and run per-row acceptance. Cross-check candidates before widening metadata |

API-family review starts at 1.20.5 (components, Java and networking),
1.21.2–1.21.5 (item/registry and GUI deltas), 1.21.6–1.21.11 (GUI and
render-state changes) and 26.1 (unobfuscated distribution). Branch on
observed API changes. In 26.4 validate the presentation/backend options
and debug-overlay changes against existing HUD placement.
[Minecraft 1.20.5 release](https://www.minecraft.net/en-us/article/minecraft-java-edition-1-20-5),
[Minecraft 26.4 release](https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4).

## Existing feature portability

| Feature or component | Boundary and required regression probe |
| --- | --- |
| Core, Settings workspace and Mod Menu | Loader lifecycle and UI entry point, GUI extraction/rendering, fonts, config and provider discovery. Verify navigation, drafts, persistence, bilingual reload, sidebar and optional Mod Menu presence |
| `food_hud` | Legacy food properties vs components, tooltip and HUD ordering. Compare main/off-hand preview, hunger and saturation |
| `chat_heads` | Signed chat, profiles, skin cache and text layout; no extra network fetching. Check sender attribution, missing skins and message wrapping |
| `keyboard_map` | GLFW input mappings, action registration, conflicts, scancodes, mouse buttons and unbound state. Reopen and verify saved controls |
| `target_info` | Raycast, entity variant and registry IDs, state properties, ownership visibility, 1.21 trial spawners, server policy and Jade overlap. Check client-only fallback, new/absent vanilla objects and server response invalidation |
| `sound_control` | Sound engine hooks, sound category and identifier changes, OpenAL gain and subtitles. Assert engine state, live gain and mute with silent output |
| `shulker_preview` | NBT vs item components, nested stack limits, rendering and authoritative summary. Verify no hidden contents inferred, revisions and capacity bars |
| `zoom` | FOV, smoothing, scroll routing and renderer hooks. Check input priority and state reset across screens/world changes |
| `mouse_tweaks` | Menu state IDs, slots, drag/scroll and cursor sync. Assert vanilla server count conservation and compatibility with sorting |
| `inventory_search` | Slot geometry, NBT vs components, bundle availability and optional overlay collision. Check nested matches, bounded traversal and field focus |
| `inventory_tabs` | REL1 candidate, experimental (2026-12-23). Menu switch, position, raycast and vanilla packet behavior. |
| `enhanced_statistics` | Stat and registry identities, packet/lifecycle, settings and screen layout. Verify totals, filters, sorting and persistence |
| `effect_hud` | Effects registry, amplifier and duration, screen/HUD phases. Assert bars, scale and Roman limits |
| `armor_hud` | Equipment slot rendering, durability, GUI scale and hotbar anchors. Check slot positions, backgrounds, durability and overlap |
| `enhanced_item_tooltip` | NBT vs components, attributes, enchantment registries and tooltip hooks: item tooltips (T-2) and the enchanting table offer clue (T-3, ET1.1 regression). Check max levels in both, damage and absent attributes; run the ET1.1 offer step (costs, uncertainty, hidden offers, en_us and pt_br) on every port |
| `unified_search` | Vanilla index lifecycle, creative/recipe book, language, item name/registry extraction and optional viewer APIs. Verify corpus, syntax and off-path behavior |
| `fast_ip_ping` | Resolver and server-list ping internals, literal IP parsing fallback. Assert vanilla behavior for unsupported cases |
| `fast_quit` | Integrated world shutdown and save barriers, client re-entry, filesystem. Assert completion before world reopen and save integrity after failure |
| Optimizations foundation and startup diagnostics | Configuration and diagnostic hooks, JDK differences. Functional smoke only. Fast Startup remains future work |
| Integrated host and optional Fabric/Paper companions | Integrated/dedicated lifecycle, configuration/permissions, packet registration, Bukkit inventory/world APIs. Verify vanilla coexistence, policy, negotiation, caches and disconnects |
| GL/backend-dependent visuals, Graphics and Horizon | Existing overlays use version render adapters. Graphics, native bridge and other catalog proposals have no production parity claim |

Sources for the audit are the [feature catalog](../qol/product/feature-catalog.md),
[Optimizations catalog](../optimizations/README.md), [Settings architecture](unified-settings-integration.md)
and [companion architecture](unified-server-companion.md). Legacy vanilla
features absent from a version need an explicit applicability rule approved
by the PO, with a safe fallback and a test of that fallback.

## Tooling trade-offs

| Option | Maintenance, isolation and licensing |
| --- | --- |
| Native loader plugins plus explicit modules | Recommended first. Familiar mappings and lifecycle, small reviewable adapters, per-target CI and authoritative MDKs. Some Gradle duplication. Separate invocations avoid incompatible wrappers and Gradle plugins |
| Custom Gradle source sets | Useful for source reuse within a compatible build. A source set alone cannot isolate conflicting plugin setup, run configs or remappers. Avoid custom bytecode transforms |
| Separate and composite builds | Separate wrappers isolate JDKs/plugins and reduce CI configuration cost. Consistent pin catalog and cache keys prevent drift. Composites improve local workspace reuse where the embedding build's Gradle version supports all participants |
| Stonecutter | LGPL-3.0 build plugin and version graph with source preprocessing. Reduces repetitive maintenance if differences are small. Adds a plugin and source switching, and still needs loader pipelines and isolated toolchains. Validate IDE workflow and license/version before considering adoption |
| Architectury Loom / Architectury plugin | Architectury Loom is MIT, supports several loader workflows. Evaluate build-only tooling before any optional Architectury API runtime dependency. Verify 26.4 and legacy remapping against official plugins. Centralizes build logic but adds reliance on fork and release cadence |
| ReplayMod-style preprocessing | Established example under GPL-3.0-or-later. Preprocessing can reduce duplicated source but hurts branch readability, makes IDE state target-dependent and can conceal untested paths. No adoption or code reuse proposed |

[Stonecutter](https://github.com/stonecutter-versioning/stonecutter),
[Architectury Loom](https://github.com/architectury/architectury-loom),
[ReplayMod](https://github.com/ReplayMod/ReplayMod),
[Gradle composite builds](https://docs.gradle.org/current/userguide/composite_builds.html).

## Product versions and packaging

**[Approved 2026-12-12]** Product versions are
`<minecraft_version>.<unified_revision>[-prerelease]` (for example
`26.4.0`, `26.4.0-alpha.1`, `1.21.11.0`), with revisions independent per
Minecraft target. Preferred files are `unified-client-<version>.jar` and
`unified-server-<version>.jar`; a loader suffix (`-fabric`, `-neoforge`,
`-forge`, `-paper`) is added only where universal packaging is not
technically safe. Configuration schemas and Protocol V1 keep their own
versions. This supersedes the MV0 proposal of a Minecraft-independent
product version. Parsing and comparison rules, including patch releases
and prerelease ordering, are in the
[versioning policy](../development/versioning.md#product-version-scheme-approved-2026-12-12).

**[Proposed]** A manifest identifies exact supported Minecraft versions,
loader/API ranges, Java floor, package profile, digest and source commit.
Share artifact bytes across targets only after the matrix gate, with exact
versions in metadata. Keep Development outside distribution and Preview
distinct. Pin checksums and run `verifyDist` per final artifact,
including a missing/foreign dependency and unsupported version negative case.

R4's same-JAR objective has evidence on a 26.3 Fabric/NeoForge spike, and
R4-S0 (2026-12-12) ran the 26.3 spike server JAR unchanged on dedicated
Fabric and Paper servers: each initialized only its own adapter, and on
Paper the `PluginLoader` extraction and class-loader isolation held.
NeoForge dedicated is BLOCKED on a PO fixture, Paper still lacks the Q-U6
loader behaviour, and Forge reads `META-INF/mods.toml`, takes Mixin
configurations from the manifest and bundles a Mixin without `JAVA_25`.
Forge is therefore a suffixed separate artifact until a Forge runtime run
proves otherwise ([R4-S0](../discovery/universal-jar-feasibility.md#24-r4-s0-dedicated-server-revisit-2026-12-12)).
Legacy runtime namespaces and loader scanning differ, so the 1.21.11
reference must show its own packaging evidence. Production server artifacts
are unchanged until R4.

**[Approved 2026-12-12, MV1 brief]** Q-VER1 (Minecraft and Unified
versions displayed separately) and Q-VER2 (a shared artifact keeps its
build target and lists every validated release), with the parsing rules, in
the [versioning policy](../development/versioning.md#parsing-and-comparison-approved-2026-12-12-mv1-brief);
**[Open]** server product consolidation (one server version instead of
the Fabric and Paper companions' separate lines) with R4.

## MV1 results (2026-12-12)

**[Approved 2026-12-12, MV1 continuation]** The PO accepted the versioning
work, [C1–C12](unified-config-portability.md#31-rules-approved-2026-12-12-mv1-addendum),
Java 21 shared core and checksum-verified Temurin 21 in the isolated cache.
Loom 1.20.2 is authorized for the anchor builds and ForgeGradle for the
isolated build proof. Configuration import/export UI remains **[Deferred]**.

### Build evidence

- The cached Loom implementation matches [Fabric's checksum](https://maven.fabricmc.net/net/fabricmc/fabric-loom/1.20.2/fabric-loom-1.20.2.jar.sha1)
  (SHA-1 `1de0cff763b8cd20bdd4328e2892e86dcd519ce4`).
  Root Loom 1.19.4 failed parsing 26.4's LWJGL version. With Gradle 9.9.2
  and Java 25, the isolated 1.20.2 build produced both direct 26.4 and
  remapped 1.21.11 Fabric JARs. ModDevGradle 2.0.149 built both NeoForge
  JARs. See the [catalog](../../targets/gradle.properties) and
  [run instructions](../../tests/acceptance/README.md#mv1-anchor-proofs).
- The [Forge 26.4-67.0.4 MDK](https://maven.minecraftforge.net/net/minecraftforge/forge/26.4-67.0.4/forge-26.4-67.0.4-mdk.zip)
  matched the [official SHA-1](https://maven.minecraftforge.net/net/minecraftforge/forge/26.4-67.0.4/forge-26.4-67.0.4-mdk.zip.sha1)
  `86fb4446c2fa16e74841838a34b6a6b04026a31e`. It requests Java 25 and
  ForgeGradle [7.0.17,8). The [7.0.42 marker](https://maven.minecraftforge.net/net/minecraftforge/gradle/net.minecraftforge.gradle.gradle.plugin/7.0.42/net.minecraftforge.gradle.gradle.plugin-7.0.42.pom)
  selects `net.minecraftforge:forgegradle:7.0.42`. Its [POM](https://maven.minecraftforge.net/net/minecraftforge/forgegradle/7.0.42/forgegradle-7.0.42.pom)
  identifies [MinecraftForge/ForgeGradle](https://github.com/MinecraftForge/ForgeGradle)
  and LGPL-2.1-only. The resolved plugin matched the [publisher checksum](https://maven.minecraftforge.net/net/minecraftforge/forgegradle/7.0.42/forgegradle-7.0.42.jar.sha1)
  `5e62ab99682917da59749d561d494baf11b730df`.
- **Forge compile PASS** with the same wrapper and Java 25. The separate
  [build](../../targets/forge/build.gradle) compiled the shared core, probe,
  modern adapters and Mixin sources against Forge. The entry adapter uses
  static `ModList.getModContainerById` where NeoForge uses `ModList.get()`.
  The JAR task is disabled. No runtime library, loader launch, Mixin
  application, metadata compatibility or universal packaging claim follows.
  Keep the separate Forge packaging constraint from R4-S0.

### NeoForge payload ownership (Q-MDA20 / Q-R7)

**[Open]** The anchor has no networking. A successful loader entry cannot
decide ownership. NeoForge rejects duplicate registrations, and an integrated
server shares the client's process. See [options a and b](../discovery/unified-consolidation-java-rust.md#132-q-mda20-one-payload-owner-on-neoforge-open).

**[Proposed]** In the later R4 proof, test option b with one shared protocol
class identity. During registration the first participant installs a single
optional bidirectional `unified:companion` codec and forwards raw V1 frames
to side-specific handlers. The second fills only its slot. Avoid client
class references on dedicated servers. Check channel availability before
sending, require the existing V1 handshake before enabling companion data,
ignore absent handlers and clear per-connection state on disconnect.
Client-only integrated play can announce a channel without a server handler.
It must time out to client-only behaviour. Test both load orders, each
product alone, integrated restart, dedicated, vanilla and Paper peers.
Require one registration, one delivery per frame and no stale state. If
class identity or ordering fails, bring option a (shared transport mod)
back for approval. No owner or new dependency selected in MV1.

### Paper nested libraries (Q-U6)

**[Approved, conditional]** [Q-U6 gates](../discovery/universal-jar-feasibility.md#243-paper-nested-libraries-against-q-u6)
remain prerequisites for universal packaging. **[Approved 2026-12-14, R4-S1
brief; implemented]** the loader behaviour below, in
`plugins/paper/.../boot/NestedLibraries` and `UnifiedServerPaperLoader`
([server companion §22](unified-server-companion.md#22-r4-s1-universal-unified-server-jar-2026-12-14)).

1. At packaging, record each allowed embedded library's fixed basename,
   byte length and SHA-256 in the outer artifact. Have `verifyDist` recompute
   them and reject duplicates, omissions and extra libraries. The trusted
   outer JAR is the trust boundary. A digest stored inside cannot authenticate
   a modified outer JAR.
2. Under an exclusive cache lock in the plugin data directory, resolve only
   the fixed cache path and digest-qualified filenames. Reject traversal,
   absolute names, separators in basenames, symlinks and non-regular files.
   Verify the exact nested entry against the manifest with bounded reads.
   On mismatch stop before changing the cache or registering libraries.
3. Rehash an existing file on each start. On length and digest match, reuse
   it without rewriting or extracting. Otherwise stream to a unique new
   sibling, verify size and SHA-256, flush, force and close. Publish by
   atomic replacement on the same filesystem, then recheck the final file
   before exposing any library to Paper's isolated class loader.
4. On failure, including unsupported atomic move, fail plugin loading,
   report the affected library and clean up only owned temporary files.
   Never truncate the destination or use a partially verified classpath.
   Ignore abandoned temporary files on restart. Release locks and streams
   on every exit.
5. Require autonomous cold start, unchanged warm start (zero extraction),
   truncated and same-size corrupt cache repair, tampered nested entry,
   unsafe path, interrupted write, competing starts and denied replacement.
   Assert hashes, unchanged valid files, isolated classes and clean shutdown.
   Retain separate Paper packaging with flattened protocol as the fallback.

### Runtime and regression evidence

The four packaged probes ran on Linux at clean commit
`84f65ad292b16ca65dc878843f3cb63969fa5c49`. Each reached the title
screen, confirmed null OpenAL output, captured an 854 × 480 framebuffer,
loaded and saved the seeded configuration and measured the same volume
change from 0.25 to 0.10. All four saved files were byte-identical
(SHA-256 `cdcb6208b2e5aca2b10800b4453ceb4e4883dacc096e49fa2345f4a8925996b1`).
The unknown top-level value, inactive feature and both original sound rules
survived the added toast rule. Each instance started from its own seed.
Moving an actual profile between targets remains outside MV1.

| Minecraft | Java | Loader | Verdict | Probe SHA-256 |
| --- | --- | --- | --- | --- |
| 26.4 | 25 | Fabric 0.20.1 | PASS | `cf4e1c52bf037458c07a79346264e02bf120c994d843035e0bcd037b8d3be0ed` |
| 26.4 | 25 | NeoForge 26.4.0.25-beta | PASS | `dfdfad982a28c6d0cc7453b2c8a2b95c125feeea8504692ab7b0a25a82722e62` |
| 1.21.11 | 21 | Fabric 0.20.1 | PASS | `36b2c4d9ffa131bac28ecb52f0f923e8d0d0b51f1804264f19d387edd8d77dc9` |
| 1.21.11 | 21 | NeoForge 21.11.48 | PASS | `307ebc69c26d9da9dd39d5a61f05c2cb6d4759d0b2299f92f48a2ff1babee32d` |

Archive inspection found no duplicate entries or CRC failures. Class
versions were 69 and 65 respectively. Legacy Fabric's title hook targets
`class_442.method_25393` directly in bytecode. No separate refmap shipped.
These are loader-specific development JARs. No production port or new
distribution target is implied.

Local reports under `build/acceptance/` contain `results.json` and
`junit.xml` alongside screenshots, logs and per-case evidence.

- `run-_agv0n4z` (initial development run) recorded three passes and one
  failure when a vanilla asset download disconnected before NeoForge 26.4
  launched. Reusing the matching Fabric asset cache avoided a second fetch.
- `run-8lpmladi` (clean commit above, `--suite mv1 --online`) passed 4/4
  with the rebuilt probes and screenshot checks.
- `run-7flzzy4f` (26.3 `--profile acceptance`, started at `8713317`
  with MV1 edits present) recorded 25 client, three integrated, one LAN and
  six dedicated TCP passes. Paper LuckPerms was BLOCKED offline because it
  downloads libraries into the disposable fixture.
- `run-i8u4gd1m` (clean `84f65ad`, `AT3-PAPER-LUCKPERMS --online`)
  passed the remaining TCP case. Together the runs cover 36/36 cases on
  26.3. The original offline report retains its BLOCKED verdict.

Quick checks passed for `:libs:core:test` (16), `:client:common:test`
(68), `:client:fabric:test` (664), `:client:neoforge:test` (3, up to date),
`verifyDist`, 22 acceptance runner tests and the workflow trigger guard.
Protocol V1, release profiles, production artifacts and CI triggers remain
unchanged.

## MV2.1 Fabric client [Approved 2026-12-12]

Build the existing client for 26.4 as `26.4.0-alpha.1-SNAPSHOT` alongside
the default 26.3 build. All owning feature specifications (including ET1.1),
the Development-only Inventory Tabs boundary, C1–C12, Protocol V1 and the
integrated host apply unchanged. Share implementation and isolate Minecraft
API differences. Validate both directions of configuration reuse with the
packaged clients in disposable profiles. Keep the client independent of any
26.4 server release. No production server or other loader port is included.

The root build selects the client target before applying Loom. The default
keeps 26.3 pins and `dist/`. With `-Punified.mc=26.4`, the client, integrated
server code and test fixtures use private `build/26.4` outputs. The client
distribution has its own directory and runs the Fabric client contract
including nested Protocol V1 checks. The shared core still targets Java 21.
The game uses Java 25 and MV1 Loom 1.20.2. Additional verified inputs are
[Fabric API 0.169.3+26.4](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.169.3%2B26.4/)
and optional [Mod Menu 22.0.0-rc.1](https://modrinth.com/mod/modmenu/version/hlDwy5VJ).
Mod Menu stays compile-only outside its integration test.

The Gradle adapter in `targets/mc26_4/client` stages only Java files named
by the target patches, then runs Git to apply context-checked deltas under
the module build directory. JavaCompile substitutes those files while using
all other shared sources directly. Git must be installed. A conflicting
shared edit fails the build and requires reviewing the affected delta.
Keep feature logic, ids, resource bundles and storage in shared sources.

26.4 takes mouse and timing data from the graphics extractor, uses GUI
pipelines, widget visibility setters and slot groups, and restores the
screen pose before extracting slots. Search restores container coordinates
for its marks. Gesture hit testing resolves active slot widgets at event
coordinates and respects bundle mouse actions. The enchantment clue hook
moves to `getClue`, with the tooltip fixture capturing the cost lines at
the new join point. Other changes include the debug entry registry,
sound callback signature, dye color lookup, recipe query argument, key
repeat flag and SDL mouse state. See [acceptance](../qa/mv2-1-fabric.md).

Defects the 26.4 acceptance found and MV2.1 fixed (details in the
[evidence](../qa/mv2-1-fabric.md)):

- **Inventory Tabs dropped the carried stack.** 26.4 kept processing a click
  that a Unified control had handled as a click outside the container. Over
  any visible Unified-owned control, `hasClickedOutside` now answers false,
  so no Unified control can trigger a vanilla drop. The stronger
  carried-stack assertions (stack kept on refusal, put back in its original
  slot) run on 26.3 and 26.4.
- **Inventory Search did not expand in small windows.** 26.4 slot groups
  are screen widgets whose bounds cover the player model. They are no
  longer layout obstacles
  ([modular inventory GUI §10](../qol/specifications/modular-inventory-gui-v1.md#10-compatibility-strategy-proposed)).
- **Creative search focus (test only).** 26.4 focuses the creative search
  box when a click is released inside the screen, no longer when the search
  tab is selected. The Unified Search test clicks the box as a player does.

**Artifact integrity [MV2.1].** A test game never loads a JAR that a build
can rewrite. For each target, the runner copies the verified distribution
JAR once per run into `build/acceptance/<run>/artifacts/<minecraft>/` and
makes it read-only. It records the copy's SHA-256 in `results.json`
(`source.artifacts`) and passes the copy to every phase
(`-Punified.acceptance.clientJar`). Each phase must report having loaded
exactly those bytes.

**Q-MV21-1 (target deltas): [Approved 2026-12-12, PO; implemented in MV2.2](#mv22-adapter-consolidation-approved-2026-12-12).** The 26.4 deltas are context-checked
patches applied at build time. That is a form of the source preprocessing
the [tooling table](#tooling-trade-offs) does not propose adopting, and any
shared edit near a patched line fails the 26.4 build until the patch is
reviewed. MV2.1 keeps the mechanism, because it works and keeps all feature
logic in shared sources. Proposal for MV2 and later targets: move recurring
API differences (GUI pipeline constants, render callback signatures, widget
visibility) into small era adapter classes, as MV1 did with `EraSounds`.
Keep patches only for residual one-off deltas, or retire them. This needs a
technical-lead decision before more targets are added.

## MV2.2 adapter consolidation [Approved 2026-12-12]

PO decision Q-MV21-1: replace the build-time client source patches with
narrow version-specific adapters where practical, limited to the existing
26.3/26.4 incompatibilities, with no new framework and no duplicated
feature implementation.

**Layout.** Each target has its own adapter directories with classes of the
same names; the build compiles only the selected target's directory:

| Directory | Compiled into | Contents |
| --- | --- | --- |
| `targets/mc26_3/client/java`, `targets/mc26_4/client/java` | the client (main) | `unified.qol.core.era`: `EraGui`, `EraWidgets`, `EraClient`, `SlotLookup`; version-specific mixins `ContainerScreenEraAccessor`, `ContainerScreenEraMixin`, `HudEraMixin`, `EnchantmentScreenClueMixin` |
| `targets/mc26_3/client/test-java`, `targets/mc26_4/client/test-java` | client devFixtures, gametest and unit tests; `tests/server-runtime` | `unified.test.era.TestEra` (key events, server addresses, the client's command tree) |
| `targets/mc26_3/server/java`, `targets/mc26_4/server/java` | Unified Server Fabric | `EraCommands` (string arguments, server-side completion) |

What each adapter isolates:

- `EraGui`: the GUI pipeline type (26.3 `RenderPipelines.GUI_TEXTURED`
  and `GUI`, 26.4 `GuiPipeline.TEXTURED` and `DEFAULT`) behind sprite,
  blit and fill helpers, and renderable extraction with or without mouse
  and partial-tick arguments.
- `EraWidgets`: widget visibility (public field or setters), whether a
  screen child is a 26.4 slot group, and the held mouse buttons (26.3
  mouse handler, 26.4 SDL mouse state).
- `EraClient`: the F3 entry registry and line kind, the HUD element
  callback, the sound listener arity and the dye colour lookup.
- `SlotLookup`: slot hit testing at event coordinates and vanilla's own
  wheel actions (bundles).
- Version-specific mixins hold only the join points whose descriptors
  differ (GUI pipeline type, `extractSlots` and `extractContents`
  signatures, `getClue` versus `extractRenderState`, the hotbar delta
  tracker). On 26.4, `ContainerScreenEraMixin` also holds the MV2.1 guard
  that keeps a press over a Unified control from becoming an outside drop.
  Each mixin delegates to the shared feature code.

Shared code that works on both versions moved to shared sources:
`isHovered() || isFocused()` replaces `isHoveredOrFocused()`, and
`InventoryLayouts.overControl` is shared (26.3 does not call it).

**Residual patches.** The context-checked patches in `targets/mc26_4/client`
remain only where an adapter would mean a new base-class layer per widget
type, which is the speculative framework the PO excluded:

| Patch | Remaining deltas |
| --- | --- |
| `client-fabric-src-main-java.patch` (253 lines, previously 743) | changed override signatures of `extractRenderState`, `extractContent`, `extractContents` and `extractWidgetRenderState` in `EnhancedStatsScreen`, `InventorySearchBox`, `KeyboardMapScreen`, `SoundControlScreen`, `TabButton`, `FeatureSwitch` and `PanelList`; the stats tab bar builder |
| `client-common-src-main-java.patch` (55 lines, previously 53) | the same override signatures in Settings' `FeatureSwitch`, `HomeList` and `NavList` |
| `client-fabric-src-devFixtures-java.patch` (159 lines, previously 380) | test-only one-offs: debug entry status keys, recipe book search argument, sound resolution, component flattening, the enchanting tooltip capture join point and mouse coordinate scaling |

Removed: `client-fabric-src-gametest-java.patch`,
`client-fabric-src-test-java.patch` and
`tests-server-runtime-src-main-java.patch`. In total, 504 lines remain
of 1,274. The `isHoveredOrFocused` hunk of the common patch moved to
shared code; the common patch grew by two lines because it is now
regenerated with plain unified-diff context. A residual patch still
fails the 26.4 build when a shared edit conflicts with it.

**Unified Server 26.4.** See
[server companion §16](unified-server-companion.md#16-mv22-unified-server-fabric-for-minecraft-264-2026-12-12).

## MV2.3 the other 26.x targets [Approved 2026-12-23, PO brief, package 8]

**Layered adapters.** `adapters<suffix>` in `gradle.properties` names the
directories under `targets/` a Minecraft release compiles with, general to
specific. A file in a later directory replaces the one with the same path in an
earlier directory, so a target only holds what differs.

| Minecraft | Adapter directories |
| --- | --- |
| 26.1, 26.1.1 | `mc26_3`, `mc26_2`, `mc26_1`, `mc26_1_0` |
| 26.1.2 | `mc26_3`, `mc26_2`, `mc26_1` |
| 26.2 | `mc26_3`, `mc26_2` |
| 26.3 | `mc26_3` |
| 26.4, 26.4.1 | `mc26_3`, `mc26_4` |

Versions, outputs (`build/<target>`), distribution checks and acceptance stay
separate, so a patch release is never supported only because its line is.

- **Era classes** (`ClientEra`, `EraInputs`, `EraTabs`, `SaveFrames`,
  `EraPermissions` and others) hold the few calls whose names or shapes differ.
  Features call them and stay one source.
- **Input before 26.3** uses GLFW key symbols; 26.3 moved to SDL scancodes.
  `EraInputs` translates, so the Keyboard Map works on physical keys on every
  target. Configuration files and options keep each version's own values.
- **Tests before 26.3** use `tests/background-window-glfw` for windows that
  never take focus.
- **`MixinTargetsTest`** (`:client:fabric:test`) reads the target's Minecraft
  classes and fails when a Mixin class, method, call or accessor does not exist
  there. It found the one wrong target of the 26.1 port before a game ran.
- `fabric.mod.json` accepts exactly the Minecraft release of the build. The
  former `~26.4` also accepted 26.4.1, which contradicts the
  [version scheme](../development/versioning.md) of one build per release.
- The acceptance runner takes its targets from one table (`DATA_VERSIONS`)
  and finds an artifact's target from its version.
- `targets/adapters.gradle.kts` applies the residual patches for any target.

Evidence: [MV2.3 acceptance](../qa/mv2-3-modern-client.md).

### NeoForge client and universal client JAR (2026-12-24)

Development state, not a support claim. Evidence:
[NeoForge client](../qa/r4-neoforge-client.md).

- Features and Settings name no loader. `client/fabric` and `client/neoforge`
  implement the same `LoaderHooks`; `client/universal` assembles one JAR with
  both adapters and one copy of each nested library. `verifyDist` enforces the
  separation.
- NeoForge calls that differ between Minecraft versions are in
  `targets/<adapter>/client/neoforge-java`, layered like the other adapters.
- **Payload ownership (Q-MDA20, Q-R7) stays [Open].** As a reversible default
  Unified Client owns `unified:companion` in a client's process.

### KM2 · Fabric input inspection [Approved 2026-12-15]

Inspection of the pinned Mojang client JARs and Fabric Key Mapping API
modules on both targets found no owner or chord on a vanilla KeyMapping.
The Fabric helper exposes the bound key. On 26.4 the public
`KeyMappingContext.of` additionally distinguishes IN_GAME and IN_SCREEN.
The 26.4 source adapter reads those identities. Treat custom, all-context
and 26.3 mappings conservatively. Neither signatures nor shared inputs
prove that actions execute or compete.

The client mixin records only the class constructing each mapping and
its immediate caller on the common five-argument constructor. On map
open the feature resolves the Options constructor directly and looks
up other class files in Fabric mod roots, caching unique results by
class. For nested library factories, require the caller's mod to match
the containing mod. Missing or ambiguous evidence stays unknown.
This identifies creation provenance, not necessarily the consumer of
a shared action. No scan of mod fields, registration hooks or input
dispatch changes. See [KM2 evidence](../qa/km2.md).

### Forge client (2026-12-24)

- `client/forge` is its own Gradle build, so ForgeGradle never shares a class
  path with Loom and ModDevGradle. Build the main project first, then
  `./gradlew -p client/forge -Pmc=26.4.1 jar runtimeTestJar` (26.3 without
  `-Pmc`). It packs the classes that
  `:client:common` compiled.
- The JAR stays separate (`unified-client-<version>-forge.jar`), as R4-S0
  expected. Forge reads `META-INF/mods.toml`, takes Mixin configurations from
  the manifest and needs a `pack.mcmeta`. Its Mixin 0.8.7 knows no `JAVA_25`
  level, so the packed configurations declare `JAVA_21`.
- Forge 26.3-66.1.13 ships MixinExtras 0.5.4, which the shared Mixins need.
- `collectJars` builds it and puts it in `dist/forge/` beside the
  [Forge server](unified-server-companion.md#27-unified-server-forge-adapter-2026-12-25),
  under the [packaging guard](../development/packaging-guard.md) (2026-12-25).
  Evidence and limits:
  [record](../qa/r4-neoforge-client.md#3-forge-client-first-evidence).

### Distance to 1.21.11 (2026-12-24)

A static comparison only: nothing was ported or compiled against 1.21.11. The
imports of our sources were looked up in Mojang's official 1.21.11 mappings.

| Sources | Minecraft classes imported | Absent in 1.21.11 | Files affected |
| --- | --- | --- | --- |
| `client/common` | 278 | 4 | 48 of 391 |
| `server/common` | 80 | 0 | 0 of 14 |
| `client/fabric` | 27 | 1 | 1 of 7 |
| `client/neoforge` | 32 | 1 | 2 of 12 |
| `targets/mc26_3` | 77 | 8 | 14 of 35 |

- `GuiGraphicsExtractor` accounts for 42 of the 48 files in `client/common`. The
  others are `ContainerInput`, `GuiMessage` and `GuiMessageTag`.
- `javac --release 21` finds no syntax newer than Java 21, and `libs/protocol`
  compiles as Java 21 unchanged. Use of newer JDK classes elsewhere was not
  checked.
- **Not measured then:** changed methods and fields, Mixin targets, resource
  formats, and the remapping that an obfuscated release needs. The table is a
  lower bound.

**Compiled on 2026-12-25.** The sources of the 26.1 target, adapters included,
were compiled with `javac --release 21` against 1.21.11 in Mojang's names. This
is a measurement on temporary copies, made before the port below.

| Sources | Errors as they are | Errors after renaming | Files left |
| --- | --- | --- | --- |
| `server/common` | 4 | not needed | 3 of 17 |
| `client/common` | 265 in 65 files | 27 | 16 of 452 |

- The renaming is mechanical: `GuiGraphicsExtractor` is `GuiGraphics`,
  `ContainerInput` is `ClickType`, `extract…` methods are `render…`, and drawing
  calls such as `text` and `item` are `drawString` and `renderItem`. It touches 56
  files.
- One of the 27 is not about Minecraft: `InetAddress.ofLiteral` is newer than
  Java 21.
- **Still not measured:** Mixin targets, which only fail when the game starts,
  resource formats, remapping, the loader modules, and any run.

**How to apply the renames: [Approved 2026-12-26, PO]** a name table that the
build applies, described next.

### Name table (2026-12-26)

[`targets/mc1_21_11/names.txt`](../../targets/mc1_21_11/names.txt) lists names
that differ and nothing else. A difference in a signature, a lifecycle or
behaviour is a version adapter in `targets/`, as on every other target.

| Rule | Renames |
| --- | --- |
| `type A B` | Class A, where a source imports it, names it in full or uses its simple name |
| `call A.m n` | Calls of `m` on a variable declared as A, or on A itself |
| `override A.m n` | Methods `m` that take a parameter of a mapped class, and calls that pass one |
| `name A.m n` | Every call of `m`; refused when a shared source declares its own `m` |

- [`gradle/names/NameTable.java`](../../gradle/names/NameTable.java) reads the
  sources with the JDK's own parser. Text, comments and other identifiers never
  change.
- The build stops, and writes nothing, when a rule is unused, ambiguous or
  collides, when the target still has the old name or lacks the new one
  (checked in Minecraft's and Fabric API's classes), or when a string names
  something mapped. Mixin targets are strings, so a Mixin always needs an
  adapter.
- The result goes to `build/<target>/names/`. Shared sources are never written,
  nothing generated is committed, and the 26.x builds do not run the tool.
- `./gradlew verifyNameTable` tests correctness, reproducibility and isolation.
  Every use of the table runs it first.

### What an obfuscated target changes in the build

- Loom remaps, so the distributed archive is `remapJar`. Fabric runs mods in
  intermediary names and NeoForge in Mojang's: one JAR cannot serve both, and
  each has its loader suffix (`unified-client-1.21.11.0-…-fabric.jar`).
- `verifyDist` has its own contract. The rule against client classes in a server
  JAR reads Mojang's names, so `verifyNamedJars` checks the JARs before
  remapping.
- Everything is compiled by JDK 25 for Java 21, and games run on Java 21.
- Fabric Loader maps a remapped JAR back only from `fabric.addMods`, so
  acceptance adds the frozen JAR there and not to the class path.
- NeoForge and Forge run Mojang's names, so their JARs are not remapped. They
  compile the same renamed copies; `client/forge` and `server/forge` read them
  from `build/<target>/names/`, so build the main project first.

### Differences found in 1.21.11

| Difference | Kind | Handled by |
| --- | --- | --- |
| Drawing, `ClickType`, chat classes, Fabric API's Yarn-style names | Name | Name table |
| Chat, HUD, F3, container and enchantment screens; food, hearts; world field of view; item decorations; clicks on entities | Mixin target or descriptor | Adapters in `client/java/unified/qol/mixin` |
| Overlay messages, tags, chunk positions, block entity timers, age lock | Signature | `EraCalls`, `Cooking`, `AgeLock` |
| Object glyphs have no fallback text | Behaviour | `EraCalls.head` keeps the plain text empty |
| Text boxes report cursor moves as changes | Behaviour | `TextBoxes` |
| The game's classes have no local variable table | Mixin | The creative search captures no local |
| `InetAddress.ofLiteral`, `java.lang.foreign` | Java 21 | `Ipv6Literal`; the test window helper uses LWJGL |
| Forge's `ModList` is an instance, not static | Signature | `EraForge`, `EraMods` (`targets/mc1_21_11/*/forge-java`) |

No exceptional patch was needed. NeoForge needed no adapter of its own.

Two differences concern tests only. A click on an entity sends two interactions
(`interactAt`, then `interact`), and the MixinExtras of NeoForge 21.11 cannot
read the list form of `@Redirect.at` that Mixin 0.17 introduced, so
`tests/background-window-glfw` compiles against the older annotations.

### 1.21.10 and 1.21.9 (2026-12-28)

1.21.10 has its own name table and adapters on top of 1.21.11's. 1.21.9 adds a
folder to 1.21.10's: a target's own code starts at the last folder that has a
`names.txt`. A target's own file also replaces a shared source of the same class.

| Difference from 1.21.11 | Handled by |
| --- | --- |
| Operator levels are numbers, and Fabric API has no permission module | `OperatorLevel` (shared), `EraPermissions`, `EraCommandPermissions` |
| No gizmos (Light Overlay) | `WorldQuads` (shared), `EraWorldQuads`, `WorldQuadsMixin` |
| Descriptors of the HUD, F3, container screen, key mapping and disconnect methods | Adapters of those Mixins |
| No `scale_exponentially`, other calls for cycling buttons and the F3 entry list | `EraEnchantments`, `EraControls`, `EraDebugOptions` |
| Minecraft does not bring JSpecify | Compile-only `org.jspecify:jspecify:1.0.0`; never packaged |
| JEI's search API lacks what the adapter needs | Built without the JEI adapter, as on 26.1; the packaging guard forbids its class |
| 1.21.9 only: Fabric API has no world render events | `LevelExtractionMixin` at the same point |
| 1.21.9 and earlier: Forge brings no MixinExtras | Unified's Forge JAR nests MixinExtras 0.5.5 for Forge [Approved 2026-12-28, PO] |
| 1.21.9 only: Paper has ALPHA builds only | No Paper JAR |

### 1.21.8, 1.21.7 and 1.21.6 (2026-12-28)

One set of adapters (`targets/mc1_21_8`) serves the three versions.  The official mappings of 1.21.8 and 1.21.10 differ in
about 14 900 lines (1.21.9 and 1.21.10: 59). Of the Minecraft classes Unified's
sources import, 16 do not exist there:

- **Input events** (`KeyEvent`, `MouseButtonEvent` and others, in 19 files at most):
  a signature adapter.
- **The F3 options screen and its entry list**: Enhanced Debug builds on both.
- **Player heads as text** (`PlayerSprite`, `ObjectContents`): Chat Heads builds on
  them.

The PO decided on 2026-12-28 to keep both features before 1.21.9 **[Approved]**:

| Difference from 1.21.9 | Handled by |
| --- | --- |
| Input arrives as numbers; Shift, Control and Alt are read from the keyboard | Unified's own `KeyEvent` and `MouseButtonEvent`, made at the edge (`ScreenInput`, `FabricScreen`) |
| No F3 entries and no F3 options screen | `DebugLines` tells which entry a vanilla line belongs to; colors are chosen in Unified Settings ([specification](../qol/specifications/enhanced-debug-v1.md#67-before-minecraft-1219)) |
| No player heads in text | `PlayerHeads` and `HeadFont`: a character of a private font that draws the skin ([specification](../qol/specifications/chat-heads-v1.md#16-before-minecraft-1219)) |
| Key categories are names; no gizmos; no packet queue | `KeyCategory`, `LevelGizmosMixin`, a `PacketOrder` over the server's task queue |
| List rows have a fixed height | `RowList` |
| Forge has one event bus per mod and no MixinExtras; NeoForge loads differently | `ForgeBuses`, `EraFml`, nested MixinExtras |
| `pack.mcmeta` without `pack_format` is ignored | The Forge JARs write `pack_format` and `supported_formats` |
| Classes of later versions with nothing to adapt | `absent.txt` leaves them out |

### 1.21.5 and 1.21.4 (2026-12-28)

Each has its own folder and name table on top of 1.21.8's.

| Difference | Handled by |
| --- | --- |
| 1.21.5 draws its screens at once, without render states or layers | `EraGui`, `EraPose`, `HudEraMixin`, `LateTooltipMixin` |
| 1.21.5's F3 text passes its color without an alpha | `DebugTextEraMixin` writes it in full: the same color |
| 1.21.5's Forge has the old event bus: one per mod, events are not typed buses | `ForgeBuses`, `ModEvents` in the tests |
| 1.21.4 sends whole stacks in container clicks, not hashes | `EraDigest`, `EraClicks`, `CursorDigest`; `OffhandCell` and `ObservedMenuMixin` for the server |
| 1.21.4's saved data and effects are asked for differently | `EraSaves`, `Owners`, `Villagers` |
| 1.21.4 has another form of `@GameTest` | The tests' own annotation and `EraTests` |
| 1.21.4's NeoForge creates the game window in its own handler (tests only) | `GlfwWindowMixin` in `client/neoforge-window-java` |
| 1.21.4 and earlier, tests only: Fabric's game-test module keeps intermediary names, which NeoForge and Forge cannot resolve | `contents` in `tests/neoforge-gametest/build.gradle.kts` translates them with Loom's mappings; `GameTestSync` gives keys that NeoForge adds late their defaults |

**A library in the wrong names.** Until `c870677b` every NeoForge JAR for 1.21.x
nested `unified-server-common` as Loom remaps it for Fabric. Such a JAR passes
`verifyDist` and the game tests, which run from class folders, and fails only when
the game first uses the companion. The guard now reads nested libraries too.

### 1.21.3 and 1.21.2 (2026-12-29)

One set of adapters (`targets/mc1_21_3`) serves both. The older game differs as follows:

| Difference from 1.21.4 | Handled by |
| --- | --- |
| Gson has no strict mode; Fabric API has no named HUD layers; scrolling widgets have no common base class | `StrictReader`, `EraHooks`, the adapters of the widgets |
| The furnace keeps its fuel duration in its own data only | An accessor for the furnace's data; Block Progress shows the same rows |
| A list looks up the clicked row as if every row had the same height | `RowList.mouseClicked`: rows of different heights are clicked where they are drawn |
| Fabric's client game-test module starts at 1.21.4 | `olderGameTestModule` in the root build script makes a copy at build time, for tests only: without the Mixins whose targets are missing |
| 1.21.2 has no Forge and no Paper release | Two JARs for that target: Fabric and NeoForge |
| Paper's public API has the end of a trial spawner's cooldown only since 1.21.4 | No Paper JAR for 1.21.3 and older |

**Found on the way.** These were defects of the product, not of the ports:

- *1.21.4 and older:* Minecraft slows a ridden mount by 2 % each tick, so Target Info
  showed 2 % too much speed and up to 9 % too much jump height. `EraRiding.KEPT` holds
  the factor; the scenario compares both with a real ride.
- *1.21.4 on Fabric:* the game did not start, because a Mixin asked for a local
  variable by its type, and Fabric's older game JARs carry no variable names. NeoForge and Forge
  do. A Mixin for these targets remembers the value with `@Share` instead.

### 1.21.1 and 1.21 (2026-12-29)

`targets/mc1_21_1` serves both; 1.21 adds only `targets/mc1_21/absent.txt` and a test adapter.

| Difference from 1.21.2 | Handled by |
| --- | --- |
| Screens and HUD are drawn at once with a global color; sprites have no render type | `EraGui`, `EraEffects`, `HudEraMixin`, `TooltipPart` |
| The client has the recipes themselves | `RecipeResults`, `RecipeBookSearchMixin` |
| The mouse handler counts the wheel, and `GameRenderer` computes both fields of view | `ZoomMouseMixin`, `ZoomCameraFovMixin` |
| The cursor packet raises the menu's state number, which the client does not take over | `OwnerSlots.cursorChanged` sends the whole content after Shulker Access changed the cursor. The check for stale requests is unchanged |
| Only a menu itself may tell where a list draws a row; a container is locked with a key's name | Test adapters (`EraRows`, `EraData.lock`) |
| 1.21 on NeoForge 21.0 brings MixinExtras 0.3.5, which skips newer annotations such as `@WrapMethod` without an error | Unified's Mixins use nothing newer than 0.3.5: keep it so. For Fabric's test module the scenarios load 0.4.1 |
| 1.21 on NeoForge 21.0: attribute lines are Minecraft's own | The loader's `AttackDamageLineMixin` is left out |
| 1.21 on Forge 51: its game-test server does not fire the event that starts servers | A test Mixin fires it; real servers have it |
| 1.21.6 on Forge 56: its game-test launch starts an ordinary server | A test Mixin starts Minecraft's game-test server, as Forge 57 does (`server/forge/src/gametest56`) |
| JEI has the search API of 1.21.11 on 1.21.1 only | `jeiSearch` in the root build script |

A Mixin handler with the wrong parameters is found only when its class loads. The
name check of `MixinTargetsTest` does not see it, so each target also needs a packaged start.
