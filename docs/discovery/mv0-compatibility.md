# MV0 — Minecraft compatibility census

Upstream publication evidence captured 2026-12-11. Unified runtime support is
a separate claim. Baseline `5a41471` targets Minecraft 26.3, with the
production Fabric client, a Settings-only NeoForge adapter, Fabric server
companion and Paper plugin. Forge client work starts from discovery.

## Minecraft 26.4.1 [Approved 2026-12-23, PO: additional target]

Released 2026-12-17, after the census. The Fabric client passes local
acceptance ([MV2.3](../qa/mv2-3-modern-client.md)); dedicated servers are not
qualified yet. Upstream on 2026-12-23:

| Fabric API | NeoForge | Paper | Forge, viewers |
| --- | --- | --- | --- |
| `0.170.1+26.4.1` | `26.4.1.5-beta` (beta) | 14 builds, latest 85, all **ALPHA**: companion blocked | Forge not checked. JEI `32.5.0.18` and REI `26.4.827` run on it; EMI has no 26.x build |

Paper 26.4 still has no stable build. For 26.3, 273, 276, 277 and 278 are stable;
Shulker Access is qualified on 273, 277 and 278 only.

## Minecraft 26.2 and 26.1.x on Fabric (2026-12-23)

The client and Unified Server Fabric run on 26.2, 26.1.2, 26.1.1 and 26.1 with
the exact upstream versions listed in
[MV2.3](../qa/mv2-3-modern-client.md#2-minecraft-262-2612-2611-and-261).
JEI is not applicable on 26.1 and 26.1.1 (no advanced search interface).
Dedicated servers and Paper are not qualified on these versions.

## Every 26.x target by platform (2026-12-25)

What Unified has shown, not what upstream publishes. A game-test or packaged
start is not a support claim.

**The columns are of 25 to 29 December 2026.** Later results, real dedicated
servers and the other client scenarios included, are only in the
[qualification ledger](../development/qualification-ledger.md), which wins where
the two differ. On Fabric 1.21 to 1.21.11, Shulker
Access refused every storage on an installed game; the correction of 2027-01-01
passes in single player and is not tested on dedicated servers yet
([BL-SA1](../development/technical-backlog.md#a15-shulker-access-on-installed-fabric-games-before-261)).

| Platform | Evidence | Missing |
| --- | --- | --- |
| Client, NeoForge | Packaged start on all seven versions; focused scenarios ([record](../qa/r4-neoforge-client.md)) | Full scenario set and a real server outside 26.3 |
| Client, Forge | Packaged start on all seven versions; scenarios on 26.3 ([record](../qa/r4-neoforge-client.md#3-forge-client-first-evidence)) | Scenarios and a real server outside 26.3 |
| Server, NeoForge and Forge | Server game tests ([NeoForge](../architecture/unified-server-companion.md#26-sc94-unified-server-neoforge-adapter-2026-12-24), [Forge](../architecture/unified-server-companion.md#27-unified-server-forge-adapter-2026-12-25)) | A real start outside 26.3. On 26.3 both pass over TCP with a Fabric client, and negotiate with NeoForge and Forge clients |
| Server, Paper | 26.3 builds 273, 277 and 278 only | 26.2 build 135 passes on a real server, without Shulker Access (2026-12-26); 26.1.2 build 74 passes the same way, with the Paper and the universal JAR (2026-12-28); 26.4.1 has BETA and ALPHA builds, 26.4 and 26.1.1 ALPHA only, 26.1 none ([survey](../qa/sa4.md#paper-builds-for-the-other-targets-2026-12-25)) |
| Every module, 1.21.11 | One JAR per loader passes `verifyDist`; packaged start on Fabric, NeoForge and Forge; server game tests on the three; Paper build 133 on a real server, without Shulker Access; client scenarios on Fabric, NeoForge and Forge (2026-12-28, [record](../development/pre-rel1-handoff.md#desktop-session-of-2026-12-28)) | Real Fabric, NeoForge and Forge servers |
| Every module, 1.21.10 | One JAR per loader passes `verifyDist`; server game tests on Fabric, NeoForge and Forge; client scenarios on Fabric and NeoForge, some on Forge ([record](../development/pre-rel1-handoff.md#desktop-session-of-2026-12-28)) | Any real server; the other client scenarios on Forge |
| Every module, 1.21.9 | One JAR per loader passes `verifyDist`; packaged start on NeoForge and Forge; server game tests on the three; client scenarios on Fabric, one on Forge ([record](../development/pre-rel1-handoff.md#legacy-targets-2026-12-28-afternoon)) | No Paper JAR (ALPHA builds only); the other scenarios on NeoForge and Forge; any real server |
| Every module, 1.21.8, 1.21.7 and 1.21.6 | One JAR per loader passes `verifyDist`; packaged start on NeoForge and Forge; server game tests on the three; client scenarios on Fabric (1.21.8 only) and some on NeoForge and Forge ([record](../development/pre-rel1-handoff.md#legacy-targets-2026-12-28-afternoon)) | JEI and REI scenarios; Fabric scenarios on 1.21.7 and 1.21.6; any real server, Paper included |
| Every module, 1.21.5 | One JAR per loader passes `verifyDist`; packaged start on NeoForge and Forge; server game tests on the three; some scenarios on each loader ([record](../development/pre-rel1-handoff.md#legacy-targets-2026-12-28-afternoon)) | No Paper JAR (ALPHA builds only); any real server |
| Every module, 1.21.4 | One JAR per loader and one for Paper pass `verifyDist`; packaged start on NeoForge and Forge; server game tests on the three; focused client scenarios on Fabric, some on NeoForge and Forge ([record](../development/pre-rel1-handoff.md#desktop-session-of-2026-12-29)) | The other client scenarios on NeoForge and Forge; any real server, Paper included |
| Server, Paper 1.21.3, 1.21.1 and 1.21 | JAR for builds 83, 133 and 130 (2026-12-29), without the trial spawner timer, which Paper's API lacks there; the capability is not offered | Any real server |
| Every module, 1.21.3, 1.21.1 and 1.21 | One JAR per loader passes `verifyDist`; packaged start on NeoForge and Forge; server game tests on the three; focused client scenarios on Fabric, some on NeoForge and Forge ([record](../development/pre-rel1-handoff.md#desktop-session-of-2026-12-29)) | The other client scenarios on NeoForge and Forge; any real server | |
| Every module, 1.21.2 | **NeoForge is beta here** (tested build 21.2.1-beta, upstream has no stable one; label [Approved 2026-12-29]). Fabric and NeoForge JARs pass `verifyDist`; packaged start on NeoForge; server game tests on both; focused client scenarios on Fabric, two on NeoForge ([record](../development/pre-rel1-handoff.md#desktop-session-of-2026-12-29)) | Forge and Paper: no upstream release; any real server |

**NeoForge beta targets [Approved 2026-12-29 and 2026-12-30, Q-BETA].** Upstream has no stable NeoForge for 1.21.2
(tested build 21.2.1-beta), 1.21.6 (21.6.20-beta), 1.21.7 (21.7.25-beta), 1.21.9 (21.9.16-beta), 26.1 (26.1.0.19-beta),
26.1.1 (26.1.1.15-beta), 26.4 (26.4.0.34-beta) and 26.4.1 (26.4.1.5-beta). Compatibility there is **beta**, and so says the
JAR's description. **REI on NeoForge 26.2, 26.3, 26.4 and 26.4.1 (Q-REI):** confirmed incompatible with Unified Search inside
REI; the integration is off there and the rest works
([specification](../qol/specifications/unified-search-v1.md#184-rei-on-neoforge-one-plugin-object)).

## MV2.2 runtime update [Approved 2026-12-12]

| Minecraft | Unified Server Fabric | Unified Server Paper |
| --- | --- | --- |
| 26.4 | Development `26.4.0-alpha.1-SNAPSHOT`, Loader 0.20.1, Fabric API `0.169.3+26.4`; dedicated and integrated validation in [MV2.2](../qa/mv2-2-modern-server.md) | **Blocked**: Paper 26.4 has ALPHA builds only (build 65, 2026-12-12), no STABLE build |
| 26.3 | Unchanged | Unchanged (Paper 26.3 build 273) |

**SA4.1 (2026-12-19):** Shulker Access gestures recover from `BUSY`, and
`/unified player` shows effective access, on Paper 26.3 build 273 and
dedicated Fabric 26.3 and 26.4. Qualification is unchanged
([SA4.1](../qa/sa4.md#sa41-paper-stabilization-2026-12-19)).

**SA4 Shulker Access on Paper (2026-12-19):** qualified for Paper 26.3
**build 273**, via the approved NMS adapter, and since 2026-12-22 for
**build 277** ([record](../qa/sa4.md#build-277-qualification-2026-12-22)).
Build 276 is verified to be refused, with the reason in `/unified validate`.
Every other build and every fork stays off until it passes the
[qualification process](../qa/sa4.md#qualifying-another-paper-build).
Paper 26.4 is still blocked (no STABLE build). Unified Server Paper's
other providers are unchanged on every supported build.

**Viewers on Fabric (2026-12-22, [RV1](rm3-recipe-viewers.md#rv1-inventory-2026-12-22)).**
26.3: JEI 31.25.0.136 (beta), REI 26.3.825 (release). 26.4: JEI 32.5.0.18
(beta), REI 26.4.827 (release). EMI: no official 26.x build. These replace the
census cells below for those tuples; both were run in the game.

The 26.4 client is now built from shared sources and version adapters
([MV2.2](../architecture/multi-version-client.md#mv22-adapter-consolidation-approved-2026-12-12)).

## MV2.1 runtime update [Approved 2026-12-12]

| Minecraft | Fabric client | Other loaders and servers |
| --- | --- | --- |
| 26.4 | Development `26.4.0-alpha.1-SNAPSHOT`, Java 25, Fabric API `0.169.3+26.4`, optional Mod Menu `22.0.0-rc.1` | MV1 loader proofs only, no new companion claim |
| 26.3 | Default development build retained, shared Java 21 core | Existing baseline unchanged |

See [local validation](../qa/mv2-1-fabric.md) for the exact scope.
The historical upstream availability census follows.

## Exact release matrix

The Mojang launcher manifest supplies the complete ordered set of 25
`release` IDs and each linked version JSON supplies its bundled Java major.
Fabric Meta returned stable Loader **0.20.1** for every exact row. Fabric API
lists an exact suffix for every row. Its column gives the last matching Maven
publication in repository order. These are pin candidates.
[Mojang launcher manifest](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json),
[Fabric Loader metadata](https://meta.fabricmc.net/v2/versions/loader),
[Fabric API Maven](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml).

**S** = stable publication, or Forge Recommended. **B** = explicitly beta.
**A** = explicitly alpha. **U** = publication exists, stability unverified
(Forge Latest without Recommended). **L** = historical NeoForged Forge
fork, verified publication with compatibility and support still open.
**—** = unavailable in the authoritative platform catalog checked.
**?** = viewer tuple unverified, with no matching file tags in the publisher's
Modrinth index. Cross-listing on CurseForge, Maven-only builds and legacy
Forge-tagged files on the NeoForged fork need individual confirmation.
Viewer order is **Fabric / NeoForge / Forge**. Prefer stable, then beta,
then alpha, and list the first published file version in that channel as
returned by the API. These are exact upstream version labels, not a
declaration that all dependencies or APIs resolve. Paper lists the first
downloadable build in the best available channel.
[Forge promotions](https://files.minecraftforge.net/net/minecraftforge/forge/promotions_slim.json),
[Forge Maven](https://maven.minecraftforge.net/net/minecraftforge/forge/maven-metadata.xml),
[NeoForge Maven](https://maven.neoforged.net/releases/net/neoforged/neoforge/maven-metadata.xml),
[NeoForged legacy fork](https://maven.neoforged.net/releases/net/neoforged/forge/maven-metadata.xml),
[Paper project and build API](https://fill.papermc.io/v3/projects/paper),
[JEI publisher index](https://api.modrinth.com/v2/project/jei/version),
[REI publisher index](https://api.modrinth.com/v2/project/rei/version),
[EMI publisher index](https://api.modrinth.com/v2/project/emi/version).

| Minecraft | Java | Fabric API | Forge | NeoForge | Paper | JEI F/N/G | REI F/N/G | EMI F/N/G |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| 1.20 | 17 | 0.83.0+1.20 | U 46.0.14 | — | S #17 | B 14.0.0.11 / ? / B 14.0.0.11 | S 12.1.785+fabric / ? / B 12.1.785+forge | S 1.0.3+1.20+fabric / ? / S 1.0.3+1.20+forge |
| 1.20.1 | 17 | 0.92.13+1.20.1 | S 47.4.28 | L 1.20.1-47.1.106 | S #196 | S 15.75.0.244 / ? / S 15.75.0.244 | S 12.1.785+fabric / ? / B 12.1.785+forge | S 1.1.24+1.20.1+fabric / ? / S 1.1.24+1.20.1+forge |
| 1.20.2 | 17 | 0.91.6+1.20.2 | S 48.1.0 | S 20.2.93 | S #318 | B 16.0.0.2 / ? / B 16.0.0.2 | S 13.1.773+fabric / B 13.1.773+neoforge / B 13.1.773+forge | S 1.1.22+1.20.2+fabric / ? / S 1.1.22+1.20.2+forge |
| 1.20.3 | 17 | 0.91.1+1.20.3 | U 49.0.2 | B 20.3.8-beta | — | ? / ? / ? | S 14.0.680+fabric / ? / ? | ? / ? / ? |
| 1.20.4 | 17 | 0.97.3+1.20.4 | S 49.2.13 | S 20.4.253 | S #499 | B 17.3.1.5 / B 17.3.1.5 / B 17.3.1.5 | S 14.1.786+fabric / B 14.1.786+neoforge / B 14.1.786+forge | S 1.1.22+1.20.4+fabric / S 1.1.22+1.20.4+neoforge / ? |
| 1.20.5 | 21 | 0.97.8+1.20.5 | — | B 20.5.21-beta | A #22 | ? / ? / ? | S 15.0.787+fabric / B 15.0.787+neoforge / ? | ? / ? / ? |
| 1.20.6 | 21 | 0.100.8+1.20.6 | S 50.2.14 | S 20.6.144 | S #151 | B 18.0.0.66 / B 18.0.0.66 / B 18.0.0.66 | S 15.0.787+fabric / B 15.0.787+neoforge / ? | S 1.1.22+1.20.6+fabric / S 1.1.22+1.20.6+neoforge / ? |
| 1.21 | 21 | 0.102.0+1.21 | U 51.0.33 | S 21.0.167 | S #130 | S 19.76.1.484 / S 19.76.1.484 / S 19.76.1.484 | S 16.0.799+fabric / B 16.0.799+neoforge / ? | S 1.1.12+1.21+fabric / S 1.1.12+1.21+neoforge / ? |
| 1.21.1 | 21 | 0.116.19+1.21.1 | S 52.1.20 | S 21.1.268 | S #133 | S 19.76.1.484 / S 19.76.1.484 / S 19.76.1.484 | S 16.0.799+fabric / B 16.0.799+neoforge / ? | S 1.1.24+1.21.1+fabric / S 1.1.24+1.21.1+neoforge / ? |
| 1.21.2 | 21 | 0.106.1+1.21.2 | — | B 21.2.1-beta | — | ? / ? / ? | S 17.0.807+fabric / B 17.0.807+neoforge / ? | ? / ? / ? |
| 1.21.3 | 21 | 0.114.1+1.21.3 | S 53.1.16 | S 21.3.100 | S #83 | ? / ? / ? | S 17.0.807+fabric / B 17.0.807+neoforge / ? | ? / ? / ? |
| 1.21.4 | 21 | 0.119.4+1.21.4 | S 54.1.22 | S 21.4.161 | S #232 | ? / B 20.0.0.4 / ? | S 18.0.815+fabric / B 18.0.815+neoforge / ? | ? / ? / ? |
| 1.21.5 | 21 | 0.128.2+1.21.5 | S 55.1.18 | S 21.5.101 | A #114 | ? / B 21.4.0.27 / ? | S 19.0.809+fabric / B 19.0.809+neoforge / ? | ? / ? / ? |
| 1.21.6 | 21 | 0.128.2+1.21.6 | U 56.0.9 | B 21.6.20-beta | S #48 | ? / ? / ? | S 20.0.811+fabric / B 20.0.811+neoforge / ? | ? / ? / ? |
| 1.21.7 | 21 | 0.129.0+1.21.7 | U 57.0.3 | B 21.7.25-beta | S #32 | ? / B 23.1.0.8 / ? | S 20.0.811+fabric / B 20.0.811+neoforge / ? | ? / ? / ? |
| 1.21.8 | 21 | 0.136.1+1.21.8 | S 58.1.26 | S 21.8.57 | S #60 | ? / B 24.2.0.6 / ? | S 20.0.811+fabric / B 20.0.811+neoforge / ? | ? / ? / ? |
| 1.21.9 | 21 | 0.134.1+1.21.9 | U 59.0.5 | B 21.9.16-beta | A #59 | ? / B 26.1.1.24 / ? | S 21.9.813+fabric / B 21.9.813+neoforge / ? | ? / ? / ? |
| 1.21.10 | 21 | 0.138.4+1.21.10 | S 60.1.18 | S 21.10.64 | S #130 | B 26.3.0.31 / B 26.3.0.31 / ? | S 21.9.813+fabric / B 21.9.813+neoforge / ? | ? / ? / ? |
| 1.21.11 | 21 | 0.141.7+1.21.11 | S 61.2.6 | S 21.11.48 | S #132 | S 27.55.0.122 / S 27.55.0.122 / ? | S 21.11.816+fabric / B 21.11.816+neoforge / ? | ? / ? / ? |
| 26.1 | 25 | 0.145.1+26.1 | U 62.0.9 | B 26.1.0.19-beta | — | S 29.54.0.123 / S 29.54.0.123 / ? | S 26.1.819+fabric / ? / ? | ? / ? / ? |
| 26.1.1 | 25 | 0.145.4+26.1.1 | U 63.0.2 | B 26.1.1.15-beta | A #29 | S 29.54.0.123 / S 29.54.0.123 / ? | S 26.1.819+fabric / ? / ? | ? / ? / ? |
| 26.1.2 | 25 | 0.155.4+26.1.2 | S 64.1.5 | S 26.1.2.130 | S #74 | S 29.54.0.123 / S 29.54.0.123 / ? | S 26.1.819+fabric / B 26.1.819+neoforge / ? | ? / ? / ? |
| 26.2 | 25 | 0.161.1+26.2 | S 65.1.7 | S 26.2.0.95 | S #135 | S 30.42.0.236 / S 30.42.0.236 / ? | S 26.2.820+fabric / B 26.2.820+neoforge / ? | ? / ? / ? |
| 26.3 | 25 | 0.169.0+26.3 | S 66.1.11 | S 26.3.0.119 | S #273 | S 31.24.0.132 / S 31.24.0.132 / ? | S 26.3.824+fabric / B 26.3.824+neoforge / ? | ? / ? / ? |
| 26.4 | 25 | 0.169.3+26.4 | U 67.0.4 | B 26.4.0.21-beta | A #64 | B 32.2.0.2 / B 32.2.0.2 / ? | ? / ? / ? | ? / ? / ? |

## Toolchains and mapping boundaries

| Target set | Fabric | Forge | NeoForge | Paper companion toolchain |
| --- | --- | --- | --- | --- |
| 1.20–1.20.4 | Remapping Loom, Mojang names recommended for Unified source, Intermediary at runtime. Yarn is an alternative source namespace | ForgeGradle, Mojang names in development, legacy reobfuscation and MCPConfig/SRG runtime path per MDK | Legacy fork at 1.20.1 needs its own Forge-era MDK verification. NeoGradle/NeoForm for available subsequent releases, pin via version MDK | Bukkit API where possible. Older server runtime uses Spigot names for internals. Paper currently recommends Java 21 even for these legacy game versions |
| 1.20.5–1.21.11 | Same remapping model, Java 21 | ForgeGradle, validate mappings, access transformers, Mixin refmaps and reobfuscation against each pinned MDK | NeoForm with Mojang names. ModDevGradle or NeoGradle where versioned MDK supports it. Java 21 | Mojang-mapped runtime from 1.20.5. Paperweight userdev only if internal access is necessary |
| 26.1–26.4 | Unobfuscated Loom and normal Java dependencies, no remapJar. Java 25. Fabric documents Loom 1.15 and Gradle 9.4.0 at the 26.1 transition | ForgeGradle 7 candidate for modern targets. Unobfuscated Mojang names, validate the exact MDK and runtime metadata | Unobfuscated NeoForm. 26.1 release notes pin MDG 2.0.141 or NeoGradle 7.1.21 at launch. Use per-version MDK and Java 25 | Mojang names, removed Spigot plugin remapping path. Pin exact Paper build and Java 25 |

[Fabric 26.1 toolchain](https://www.fabricmc.net/2026/03/14/261.html),
[Forge 1.20.1 MDK and Java](https://docs.minecraftforge.net/en/1.20.1/gettingstarted/),
[ForgeGradle 6](https://docs.minecraftforge.net/en/fg-6.x/gettingstarted/),
[ForgeGradle 7](https://github.com/MinecraftForge/ForgeGradle/blob/FG_7.0/docs/Overview.md),
[NeoForge MDKs by version](https://github.com/NeoForgeMDKs),
[NeoForge 26.1 toolchain](https://neoforged.net/news/26.1release/),
[NeoForge legacy guidance](https://docs.neoforged.net/user/docs/),
[Paper Java requirements](https://docs.papermc.io/paper/getting-started/),
[Paper mapping eras](https://docs.papermc.io/paper/dev/userdev/).

Gradle's compatibility table allows running on Java 17 from 7.3, Java 21
from 8.5 and Java 25 from 9.1. These are Gradle bounds. MDK wrapper, plugin
version, Gradle daemon JVM, compiler `--release`, game JVM and test JVM are
separate pins. The current repo uses Gradle 9.9.2, Loom 1.19.4 and MDG
2.0.149 for 26.3. Exact plugin/wrapper tuples outside the published examples
and current repository pins remain unverified for Unified. Require a
clean offline-after-resolution build and launch before freezing each tuple.
[Gradle compatibility](https://docs.gradle.org/current/userguide/compatibility.html).

## Build and sharing disposition [Proposed]

Budget one independently compiled and packaged target for **every populated
Fabric, NeoForge and Forge cell** above, including historical and preview
cells pending PO policy. Fabric applies to every row. Every dash remains a
blocked release coverage cell under the literal three-loaders-per-release
reading. No cross-row or cross-loader sharing has been verified. Viewer
build sharing in the table establishes upstream metadata overlap only.

First investigate same-loader sharing for 1.20/1.20.1, 1.20.3/1.20.4,
1.20.5/1.20.6, 1.21/1.21.1, 1.21.2/1.21.3, 1.21.6–1.21.8,
1.21.9/1.21.10 and 26.1–26.1.2. Keep 1.20.2, 1.21.4, 1.21.5,
1.21.11, 26.2, 26.3 and 26.4 standalone in the initial plan. Require the
same final SHA to pass every advertised exact runtime, with compatible
metadata ranges, dependency resolution, signatures, access changes, Mixin
application, assets and applicable viewer tests. Mapping-era and Java-major
boundaries always start separate. Fabric/Forge/NeoForge adapters and
compilation stay isolated even if packaging later combines outputs. Paper
rows are optional companion candidates and do not add a client build.

## Historical MV0 blockers and PO decisions

- **[Open]** Confirm how literal three-loader coverage applies to those
  absent upstream. Forge has no catalog entry for 1.20.5 or 1.21.2 and
  NeoForge has none for 1.20. Keep the requested 25-release range and carry
  these cells as release blockers until explicitly resolved.
- **[Open]** Decide whether official alpha, beta, Latest-only and historical
  fork builds may satisfy REL1, including NeoForge and Paper on 26.4.
  Confirm whether compatible Forge-tagged viewer builds on NeoForge 1.20.1
  count after testing. Paper 26.4 alpha does not gate client work.
- **[Open]** Approve toolchain trials, patch-sharing gates, packaging policy
  and a companion support matrix separate from the client scope. Confirm supported
  dependency ranges and handling of unmaintained upstreams before publishing.


## AT1 follow-up

The AT1 brief technically accepts this census. Its
historical availability proposal was followed by the approved PO direction
below. The matrix remains publication evidence. AT1 exercised Minecraft
26.3 Fabric only.

## REL1 application [Approved 2026-12-11, PO clarification]

| Census subset | Exact releases | REL1 disposition | Java |
| --- | ---: | --- | --- |
| 1.20–1.20.6 | 7 | Optional future work. Historical research retained | 17 or 21 |
| 1.21–1.21.11 | 12 | Mandatory wherever officially available and technically applicable. Planned Legacy after launch | 21 |
| 26.1–26.1.2 | 3 | Mandatory. Planned Supported, maintained until Unified 27.1 | 25 |
| 26.2 and 26.3 | 2 | Mandatory. Planned Supported, maintained until Unified 27.2 and 27.3 respectively | 25 |
| 26.4 | 1 | Mandatory. Planned Current for REL1, maintenance through Unified availability on 27.4 | 25 |

Across the 18 included rows, there are 54 nominal client-loader cells.
Forge 1.21.2 is absent in the captured upstream catalog and is
inapplicable on that evidence. The remaining 53 publication candidates
need exact technical applicability and autonomous runtime validation.
Beta and stability-unverified publications remain separately classified.
Viewer requirements apply to each validated tuple with upstream availability.
The next-year transitions apply to Unified launches and are not implied
by this publication census. Paper and other optional companion targets
remain separate.
[Support lifecycle and distribution policy](../development/versioning.md#minecraft-support-lifecycle-approved-2026-12-11-po-clarification).

### Shulker Access compatibility note (2026-12-16)

The [SA3 review](../qa/sa3.md) covers Fabric 26.3 and 26.4.
Singleplayer owner evidence does not qualify either dedicated target.
Dedicated Fabric, LAN guests and Paper have no mutation grant from these
builds. Existing read-only preview behavior remains available. The new
observation schema is approved for dedicated Fabric but not shipped.
