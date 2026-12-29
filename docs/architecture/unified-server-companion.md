# Architecture: optional Unified server companion

> **First release (RM0, 2026-12-10):** the companion ships in the first
> official release only after real-network validation and the PO's own
> Paper server QA; the validation list, backup and rollback are in the
> [release plan §6](../development/release-plan.md#6-server-companion-release-validation).
> Protocol V1 is unchanged. EULA blockers stay open until a person resolves
> them by hand.

> **SC9-D and SC9.1 (2026-12-11):** live configuration, remote
> administration through Unified Settings, protocol evolution and secure
> update discovery are designed in the
> [SC9-D discovery](../discovery/unified-server-administration-and-updates.md)
> and the [specification](../specifications/unified-server-administration-v1.md).
> **SC9.1 (live configuration) is implemented** on Fabric and Paper
> ([§15](#15-sc91-live-server-configuration-2026-12-11)); it replaces
> Q-SC11's "read once" and SC7's read-only scope (Q-SC16). Protocol work
> stays under **Protocol V1 until the first release** (Q-SC17 revised).
> Remote administration is pre-release scope approved under the
> pre-release development policy: SC9.2 (Protocol V1 extensions, §20) and
> SC9.3 (Unified Server Settings module, §21) ship in the first release.

Status (2026-12-04): the direction is **[Approved 2026-12-03]** by the PO's
decisions Q-SC1 to Q-SC12
([discovery §18](../discovery/unified-server-companion.md#18-open-product-owner-decisions)):
optional server components, a shared plain-Java protocol library, separate
Fabric and Paper adapters (Fabric first), no bundling into QoL, JSON server
configuration. **SC1 is implemented:** `:libs:protocol` exists and the wire
contract is [protocol V1](../specifications/unified-server-protocol-v1.md).
**SC2 is implemented (2026-12-03):** `:mods:server` (Unified Server Fabric)
and QoL's client half, with one provider, the exact trial spawner cooldown
([§8](#8-sc2-implementation-fabric-2026-12-03)). **SC3 (2026-12-03):**
benchmarks, security review and `dist/server/` done; real-network
validation Blocked on the user's EULA acceptance
([§9](#9-sc3-validation-fabric-2026-12-03)). **SC3.1 (2026-12-03):**
overload hardening, Q-SC13 approved ([§10](#10-sc31-overload-hardening-2026-12-03)).
**SC4 (2026-12-03):** Unified Server Paper implemented and unit-tested;
its real-network test is **Blocked** on the user's EULA acceptance
([§11](#11-sc4-unified-server-paper-2026-12-03)). **SC4.1 (2026-12-04):**
offline Paper adapter benchmark and same-day Fabric baseline done; the
in-server Paper benchmark and the real-network test are ready and
**Blocked** on the same EULA acceptance
([§12](#12-sc41-paper-validation-and-benchmark-2026-12-04)). **SC7 (2026-12-10):**
read-only `/unified` administration commands and diagnostics on both
companions ([§13](#13-sc7-server-administration-and-diagnostics-2026-12-10)).
**SC8 (2026-12-11):** shared core and the Shulker summary
([§14](#14-sc8-integrated-server-data-and-the-shulker-summary-2026-12-11)).
**SC9.1 (2026-12-11):** live configuration
([§15](#15-sc91-live-server-configuration-2026-12-11)).
Later providers remain
**[Proposed]** detail for SC5–SC6. Evidence and
alternatives: [discovery](../discovery/unified-server-companion.md).

> **MDA-R0 (2026-12-08):** the server companion stays an optional product,
> now planned as one server JAR per platform (Fabric, NeoForge, Paper) around
> a shared `server/common`; protocol, security and lifecycle rules here are
> unchanged. NeoForge payload ownership (Q-MDA20) is reframed in
> [consolidation discovery §13](../discovery/unified-consolidation-java-rust.md#13-server-implications).

## 1. Principles

1. **Optional everywhere.** No player, server or world ever needs the
   companion. Unified: QoL without it behaves exactly as today
   (Target Info TP1–TP3, client-only).
2. **Zero work for non-participants.** A player who has not completed the
   handshake causes no per-tick work, holds no state and receives no
   companion payload.
3. **Request-driven.** The server only answers; it never scans, polls or
   pushes in V1.
4. **Server authority.** Every request is validated as untrusted input
   before any data is read; a known revision never skips validation.
5. **Read-only.** No world, block-entity, entity or player data is
   written; no persistent companion data
   ([vanilla world compatibility](vanilla-world-compatibility.md)).
6. **Bounded.** Fixed limits on request size, response size, request rate,
   per-tick time and memory (protocol §6).
7. **Plain wire format.** The protocol uses only encodings that a Fabric
   `StreamCodec` and a Paper `byte[]` produce identically.

## 2. Module layout (`libs/protocol`, `mods/server`, `plugins/paper` implemented)

Follows the existing monorepo layout (`mods/` for Fabric mods, `libs/` for
shared libraries, one workflow per module):

```text
Unified/
├── mods/
│   ├── qol/            Unified: QoL (client), with the client half of the protocol (SC2)
│   ├── optimizations/  unchanged
│   └── server/         Unified Server Fabric: environment "*", server receivers only (SC2, exists)
├── libs/
│   ├── settings/       unchanged; client-only, never on a server
│   └── protocol/       pure Java 25: frames, codecs, limits, handshake, rate limiter (SC1, exists)
└── plugins/
    └── paper/          Unified Server Paper: Paper plugin, same protocol (SC4)
```

| Module | Depends on | Never depends on |
| --- | --- | --- |
| `:libs:protocol` | JDK only (`java.nio`, `java.util`); JUnit for tests. Verified: empty runtime classpath | Minecraft, Fabric, Paper, Netty, Kotlin, `unified_settings` |
| `:mods:server` | `:libs:protocol` (nested), Fabric Loader, `fabric-networking-api-v1`, `fabric-lifecycle-events-v1`, Minecraft (common classes) | client classes, `unified_settings`, QoL, Paper |
| `:plugins:paper` | `:libs:protocol` (bundled unchanged, isolated by the `paper-plugin.yml` class loader; §11.1), `paper-api` 26.3 (`compileOnly`); bundles `:plugins:paper-shulker` and `server/common`'s Shulker engine (SA4, §25) | Fabric, Minecraft internals (outside the SA4 adapter) |
| `:plugins:paper-shulker` (SA4) | paperweight-userdev dev bundle 26.3 build 273 (`compileOnly`), `:server:common`, `:libs:protocol` | Fabric; anything but Shulker Access (§25) |
| `:client:fabric` (Unified Client; `:mods:qol` until R1) | adds `:libs:protocol` (nested) | `:mods:server`, Paper |

Notes:

- There is no "server core" module. Logic that is genuinely identical
  across platforms (validation order, rate limiter, limits, revision
  comparison, provider ids, request identity, timed snapshots and, since
  SC4, the receive loop `CompanionEndpoint`, the policy file
  `CompanionConfig` and `RateLimitedLog`) lives in `:libs:protocol` as
  plain classes over primitives; live-world checks are the adapter's
  `TargetChecks`. Data extraction is per platform: Fabric reads Minecraft
  fields, Paper reads the Bukkit API. A wrapper layer over both would add
  abstraction without removing code.
- `:plugins:paper` uses the Paper Maven repository and `paper-api` as a
  `compileOnly` dependency, never bundled in the plugin (Q-SC12, approved).
  It is a plain Java project: no Loom, no paperweight. NMS was approved for
  Shulker Access only (SA4, 2026-12-19), in its own module
  `:plugins:paper-shulker` with paperweight-userdev (§25).
- The protocol library is the approved second shared library besides
  `unified_settings` (Q-SC2). It is a plain JAR, not a mod: Loom nests it
  into QoL and the Fabric companion (Fabric Loader loads nested plain
  libraries), and the Paper plugin bundles its classes. It is never
  installed on its own and is not in `dist/`.

## 3. Runtime boundaries

| Environment | Client | Server side |
| --- | --- | --- |
| Singleplayer | Unified Client + protocol client | Since SC8 (Q-SC4 revised 2026-12-11): Unified Client's own integrated-server host (§14), or `:mods:server` when the player installed it (then the host stays off); talks over the normal integrated `Connection`; same budgets as dedicated servers (Q-SC10) |
| LAN host | Same as singleplayer | Same, for the host only; LAN guests are ordinary remote players: client-only unless `:mods:server` is installed on the host |
| Fabric dedicated | QoL on players who want it | `:mods:server` |
| Paper dedicated | Same | `:plugins:paper` |
| Vanilla dedicated | Same | Nothing possible; client stays client-only |

The client never reads integrated-server objects; there is one code path
for all environments.

### Fabric companion lifecycle

- `main` entrypoint (as implemented in SC2): read `config/unified-server.json`
  once; if `enabled` is false, register nothing (the channel is never
  announced). Otherwise register the payload type (serverbound and
  clientbound play, only if absent), one global receiver,
  `ServerPlayConnectionEvents.DISCONNECT`, and
  `ServerLifecycleEvents.SERVER_STARTING`/`SERVER_STOPPED`, which create and
  drop the `CompanionServer` of each running server. One read-only Mixin
  accessor: `TrialSpawnerStateData.cooldownEndsAt` (package-private in 26.3).
- Per-player state (session, token bucket, last HELLO tick) is created on a
  valid `HELLO` and removed on `BYE`, disconnect, repeated malformed frames
  or server stop. Stored in a map keyed by player UUID inside the
  per-server `CompanionServer`, not on the player entity (no Mixin into
  `ServerPlayer`, unlike Jade). A second `HELLO` within 20 ticks is ignored.
- Handlers run on the server thread (Verified: Fabric schedules play
  payload handlers through `MinecraftServer.execute`).
- When installed in a client and no integrated server runs, the companion
  registers payload types only; its receiver is idle.

### Paper plugin lifecycle (implemented in SC4)

- `onEnable`: read `plugins/UnifiedServer/config.json` once; if `enabled`
  is false, register nothing. Otherwise create the `CompanionEndpoint`,
  register incoming and outgoing channel `unified:companion` with the
  `Messenger` and a `PlayerQuitEvent` listener.
- `onDisable` (shutdown or reload): unregister channels and the listener,
  log one line of counters, drop all sessions. Clients see no
  `WELCOME`/`RESULT` any more and time out to client-only.
- `onPluginMessageReceived`: runs on the main thread (Verified: Paper hops
  there before dispatching, §11.2); anything seen elsewhere is dropped,
  never rescheduled.

### Client (QoL) lifecycle

- On join, and again when the server registers channels
  (`ServerboundPlayChannelEvents.REGISTER`), and while Target Info is
  enabled: if the server can receive `unified:companion` (Fabric
  `ClientPlayNetworking.canSend`), send `HELLO`; otherwise do nothing.
  No `WELCOME` within 5 s: companion absent for this connection.
- On disconnect or leaving singleplayer: drop session and cache.
- Target Info asks the companion only for providers the server announced,
  only for the current target, and renders server lines **in addition to**
  client lines; client-only lines never wait for the server.
- No separate client setting in SC2: per Q-SC9 server-backed lines are
  used automatically while Target Info is enabled.

## 4. Server policy configuration (JSON [Approved 2026-12-03]; SC2 keys implemented)

Server policy belongs to the companion, not to Unified Settings:

- Settings (in Unified Client since R1; `libs/settings` before) is client-only (`environment: "client"`, depends on
  `fabric-screen-api-v1` and imports `net.minecraft.client.*`), so a
  dedicated server must not load it.
- JSON on both platforms (Q-SC11): Fabric `config/unified-server.json`,
  Paper `plugins/UnifiedServer/config.json` (SC4); one shared
  implementation, `CompanionConfig`, parsed with each platform's Gson. Read once at start,
  rewritten only to add missing defaults. Since SC9.1 an administrator can
  also change it while the server runs (`/unified config set`,
  `/unified reload`, [§15](#15-sc91-live-server-configuration-2026-12-11)). The JSON parser is part of SC2's
  design (Minecraft's bundled Gson on Fabric and Paper; no new library).
- Keys and defaults (conservative):

| Key | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | SC2. `false`: the companion registers nothing |
| `providers.trial_spawner_cooldown` | `true` | Public state (SC2) |
| `providers.tame_owner` | `true` (Q-SC6) | Identity |
| `providers.owner_name` | `true` (Q-SC6) | Identity; server-local profile cache only |

*TI-D2 (2026-12-11, [Proposed]): the two owner providers would become one
entity-targeted `providers.entity_owner` with a separate names switch;
see [TI-D2 §2.6](../discovery/target-info-provider-discovery-ti-d2.md#26-consolidating-unifiedtame_owner-and-unifiedowner_name-proposed).*
| `providers.timers.*` | `false` | Later providers |
| `providers.containers.*` | absent | Not implemented (Q-SC7) |
| `limits.requests_per_second` | `4` | Per player (1–20), burst 8 (1–64) |
| `limits.requests_per_tick` | `64` | Global |
| `limits.max_tick_micros` | `500` | Companion time budget per tick for every frame but Shulker Access |
| `limits.shulker_access_tick_micros` | `1500` | Shulker Access's own time budget per tick ([Approved 2026-12-20, PO, SA4.1]) |
| `diagnostics.log_rejections` | `false` | Counters only; no player names in logs at INFO |

SC2 implements `enabled`, `providers.trial_spawner_cooldown`, the four
`limits.*` keys (`requests_per_tick` 1–256, `max_tick_micros` 50–5000) and
`diagnostics.log_rejections`. The other rows are for later providers. The
file is written atomically only when missing; an unreadable file is left
untouched and the defaults apply; wrong types fall back to the default and
out-of-range numbers are clamped, with one warning each; unknown keys are
reported and ignored. Warnings that name a player (a session closed for
malformed frames, a provider failure) are rate-limited to one per minute.

- Client feature settings stay in QoL's own configuration; a server policy
  never changes a client setting and vice versa.

## 5. Providers

A provider is one small, stateless class per platform with:

- `id` (e.g. `unified:trial_spawner_cooldown`) and `schema` (int),
- `category` (public, identity, personal, timer, sensitive),
- `target kind` (block or entity) and a cheap type test,
- `read(target) → primitives` on the server thread, and
- an optional opaque revision (protocol §5), and
- data bytes in the capability's schema (time values as `TimedSnapshot`).

Registration is a fixed list in each adapter (no reflection, no
discovery), in the style of Target Info's `BlockProviders.ENTRIES`.

## 6. Distribution (names [Approved 2026-12-03]; details [Proposed])

- Artifacts: **Unified Server Fabric** (`unified-server-fabric-<version>.jar`)
  and **Unified Server Paper** (`unified-server-paper-<version>.jar`) (Q-SC8), versioned
  independently (`mods/server/gradle.properties`,
  `plugins/paper/gradle.properties`), tags `server-fabric/v…`,
  `server-paper/v…`. The protocol library is not a download.
- `dist/` [Approved 2026-12-03]: since SC3 `collectJars` syncs Unified
  Server Fabric into `dist/server/`, apart from the three client-side JARs
  at the root (unchanged), so server and client JARs are not mixed;
  `verifyDist` checks the result (§9.6). Since SC4 Unified Server Paper is
  collected there too (§11.6).
- CI: `protocol.yml` since SC1; `server.yml` since SC2 (build, unit tests and
  headless server game tests); `qol.yml` also watches `libs/protocol/**`;
  `paper.yml` since SC4 (build, unit tests, benchmark compilation).
- Compatibility is negotiated by protocol version range and provider schema,
  never by artifact versions; any QoL patch release talks to any companion
  release that shares a protocol version.

## 7. Failure behavior

| Situation | Behavior |
| --- | --- |
| No companion | No `HELLO` sent or no `WELCOME`; client-only lines |
| Client without Unified | Never contacted |
| Protocol versions do not overlap | `WELCOME` with `INCOMPATIBLE`; client-only; one log line on each side, no chat spam |
| Client disables Target Info or server lines | Client stops sending; server state expires with the session |
| Provider disabled by server | Not announced; a request for it answers `UNSUPPORTED` |
| Rapid target change | Rate limiter; client drops results whose request id is not current |
| Chunk unload, entity despawn, dimension change | Server answers `UNAVAILABLE`; client drops matching cache entries on its own unload/dimension events |
| Disconnect, server restart | Session gone; new session id on next join invalidates the client cache |
| Integrated server stops | Same as disconnect |
| Paper plugin disable or reload | Channels unregistered, sessions dropped; clients' queries go unanswered (timeout, client-only); on re-enable, clients `HELLO` again only on the next join |
| Overload | One `BUSY` with retry hint, then the session's frames are dropped unread until the hint (§10); the client sends nothing to that server until its wait ends (doubling on consecutive `BUSY`, up to 5 s). The time budget is a target, not a hard deadline (§10.4) |
| Lost or late packets | 1 s query timeout; late results ignored unless they match the current generation |

Companion failure never kicks a player, never blocks the client and never
affects gameplay.

## 8. SC2 implementation (Fabric, 2026-12-03)

Brief: "SC2: Fabric Server Companion & First End-to-End Provider".

### 8.1 Unified Server Fabric (`mods/server`)

- Mod id `unified_server`, `environment: "*"`, Java only (no Fabric
  Language Kotlin needed), depends on `fabric-networking-api-v1` and
  `fabric-lifecycle-events-v1`. Version `26.3.0-alpha.1-SNAPSHOT`, artifact
  `unified-server-fabric-<version>.jar`, protocol library nested.
- Compiled with Loom's `serverOnlyMinecraftJar()`: a reference to a client
  class fails the build, so the companion cannot load client code on a
  dedicated server.
- Classes: `UnifiedServerFabric` (entrypoint), `CompanionPayload`,
  `CompanionServer` (sessions, HELLO throttle, counters),
  `FabricTargetChecks` (live-world checks), `TrialSpawnerProvider`, and the
  accessor Mixin. Since SC4 the configuration, the receive loop and the
  rate-limited log are the shared `CompanionConfig`, `CompanionEndpoint`
  and `RateLimitedLog` of `:libs:protocol` (§11.1); `CompanionServer` is
  the Fabric platform for them.
- Validation per query (protocol §6, order fixed by `QueryPipeline`):
  negotiated session and capability → per-player token bucket → global
  per-tick request and time budgets (else `BUSY`) → dimension equals the
  player's → chunk already loaded (`getChunkNow`, never loads) → within the
  player's block interaction range + 1 block → the block at the position
  is the claimed `minecraft:trial_spawner` → provider enabled → read →
  bounded encode → reply. No scans, watchers or writes.

### 8.2 Singleplayer and the shared library

- Superseded by SC8 (§14, Q-SC4 revised 2026-12-11): Unified Client now
  answers its own integrated server; Unified Server Fabric is still needed
  for LAN guests and dedicated servers. Before SC8: a player who wanted
  exact cooldowns in singleplayer installed Unified Server Fabric in the
  same profile. Both mods
  nest the protocol library; Fabric Loader loads one copy (verified at run
  time, Loom-generated id `io_github_brener_fregulia_protocol`). The
  integrated server uses the same budgets as a dedicated one (Q-SC10).
- Both mods register `unified:companion` only if absent and read frames
  through `FrameCarrier` (protocol §1.1).

### 8.3 Tests

| Suite | What runs | Result 2026-12-03 |
| --- | --- | --- |
| `:libs:protocol:test` | 126 unit tests incl. the capability's vectors | Passed |
| `:mods:server:test` | 7 configuration tests (defaults, clamping, wrong types, unknown keys, file written once, invalid file untouched) | Passed |
| `:mods:server:runGameTestServer` | 10 game tests on a headless dedicated game-test server with fake players; frames enter through `CompanionServer.receive`, as from the network receiver | Passed (twice) |
| `:tests:server-runtime:runGameTest{Companion,QolOnly,ServerOnly}` | Production JARs via `fabric.addMods`; real client; singleplayer world through Fabric networking (integrated server, in-memory connection) | Passed |
| same, dedicated part | In-process dedicated server joined over a real local connection | **Not run** (needs `eula=true` in the run directory, set by the person running it) |

Indicative only (not a benchmark, cold JVM, one development machine):
with the default 0.5 ms budget, 14–21 answered queries fit in one tick
(about 25–35 µs each before JIT warm-up); 96 queries in one tick were
answered or refused with `BUSY`, never over budget. SC3 measures properly.

### 8.4 Running the dedicated-server runtime test

The person running it accepts the Minecraft EULA in the disposable run
directory, then runs the scenario, for example:

```text
./gradlew :tests:server-runtime:runGameTestCompanion   # creates the directory
echo eula=true > tests/server-runtime/build/run-gametest-Companion/eula.txt
./gradlew :tests:server-runtime:runGameTestCompanion
```

The run directory is under `build/`, so `clean` deletes it and the EULA
must be accepted again afterwards. The scenarios `QolOnly` and
`ServerOnly` use their own directories
(`tests/server-runtime/build/run-gametest-<scenario>/eula.txt`). The test
only reads `eula.txt`; it never writes it.

## 9. SC3 validation (Fabric, 2026-12-03)

Brief: "SC3: Server Performance, Security & Real-Network Validation".
PO decisions recorded for SC3 [Approved 2026-12-03]: the Minecraft EULA is
accepted only by the user, by hand, never by a test or agent; server
companions are collected in `dist/server/`; the 0.5 ms/tick budget stays
until measurements justify a change; rate-limited warnings may name the
player for troubleshooting but never include payloads, provider results or
other personal information.

### 9.1 Real-network validation: Blocked

`tests/server-runtime/build/run-gametest-Companion/eula.txt` says
`eula=false` (written by the dedicated server's own EULA check during SC2);
the other scenario directories have no `eula.txt`. The dedicated-server
part therefore did not run: **no test in SC3 sent a frame over a real
network connection.** What did run over Fabric networking is the
singleplayer part (integrated server, in-memory connection) of the
Companion and QolOnly scenarios with the production JARs (passed,
2026-12-03). To enable the real-network part, the user accepts the EULA as
in §8.4 and runs the three scenarios.

Not automated even then (they stay manual, SC3-01 in the QA backlog): a
vanilla client on a companion server (the harness client always has
Fabric), reconnecting and switching between dedicated servers, the provider
turned off in a running dedicated server's configuration, and delayed or
lost replies on a real link.

### 9.2 Method

- Machine: AMD Ryzen 7 5700X (8 cores, 16 threads), 32 GB RAM, Windows 11;
  Temurin OpenJDK 25.0.5.1, `-Xms2G -Xmx2G`, default GC (G1); JFR
  (`settings=default`) recording during the run.
- `./gradlew :mods:server:runBenchmarkServer` (development-only `benchmark`
  source set, not in CI or the JAR) starts a headless game-test server,
  paces it to 20 TPS (the wait is excluded from tick times) and runs
  phases of 300 ticks (lag phase 200) with a fresh `CompanionServer` and
  the default limits. Report: `mods/server/build/benchmark/sc3-benchmark.md`
  (not committed; reproduce with the command).
- **Simulated load only.** Frames enter `CompanionServer.receive` on the
  server thread from Fabric fake players: Netty, packet decoding and
  Fabric's payload dispatch are not measured, and fake players are not
  ticked, so "100 players present" costs nothing besides the companion.
  Participants ask at 4 req/s (every fifth tick, staggered) for a trial
  spawner within reach.
- Cold: the first 200 queries of the JVM, in one tick. Warm: everything
  after a 10-tick warm-up of about 20,000 queries.
- Bandwidth is estimated: frame bytes plus 21 bytes of custom-payload
  framing per packet (length, compression marker, packet id, channel name),
  without TCP/IP headers. Allocation is the server thread's allocated bytes
  around each `receive`. Session heap is used heap after `System.gc()`
  with 1,000 sessions open and after closing them (approximate).

### 9.3 Results (one run, warm unless stated)

| Phase | Query µs p50 / p95 / p99 / max | Companion µs per tick mean / p99 / max | Server tick ms mean / p99 | Outcome |
| --- | --- | --- | --- | --- |
| Cold, first 200 queries | 38.6 / 105 / 175 / 5,166 | 14,606 in one tick | — | all answered (wide limits) |
| Idle, companion without sessions | — | 0 | 0.79 / 1.37 | no work |
| 100 players present, none participating | — | 0 | 0.90 / 0.93 | no work |
| 1 participating | 17.8 / 24.1 / 37.1 / 37.1 | 3.8 / 24.1 / 37.1 | 0.63 / 0.85 | 60 OK |
| 10 participating | 8.2 / 20.1 / 43.6 / 95.7 | 19.3 / 81.8 / 106 | 0.65 / 0.95 | 600 OK |
| 30 participating | 1.9 / 16.2 / 21.0 / 107 | 25.8 / 56.3 / 120 | 0.62 / 0.81 | 1,800 OK |
| 100 sessions, 10 participating | 8.2 / 20.3 / 34.4 / 78.3 | 19.0 / 70.6 / 81.9 | 0.62 / 0.84 | 600 OK |
| 30, rapid target switching (9 spawners) | 2.0 / 16.3 / 24.9 / 122 | 26.8 / 90.2 / 134 | 0.61 / 0.93 | 1,800 OK |
| 30, unchanged target, known revision | 2.0 / 16.7 / 23.8 / 102 | 27.3 / 72.1 / 112 | 0.60 / 0.79 | 1,800 `NOT_MODIFIED` |
| 30, targets in unloaded chunks | 1.5 / 11.4 / 16.0 / 96.2 | 18.9 / 53.6 / 105 | 0.58 / 0.74 | 1,800 `UNAVAILABLE`, no chunk loaded |
| Heavy: 100 participating | 1.7 / 9.3 / 19.8 / 92.1 | 54.5 / 132 / 154 | 0.63 / 0.81 | 6,000 OK |
| Overload: 100 × 8 queries every tick | 0.5 / 0.9 / 1.9 / 233 | 496 / 1,016 / 2,527 | 1.15 / 2.27 | 4,775 OK, 235,225 `BUSY` (98 %) |
| Invalid: 100 non-negotiated × 10 random frames/tick | — | 305 / 962 / 5,530 | 1.02 / 1.88 | all ignored, no state |
| Reconnect storm: 100 HELLO + disconnect per tick | — | 56.9 / 158 / 280 | 0.68 / 0.95 | 30,000 `WELCOME`, 0 sessions left |
| Artificial lag (+70 ms/tick, about 13 TPS), 30 participating | 1.5 / 15.5 / 19.5 / 80.9 | 22.1 / 61.4 / 104 | 70.4 / 70.6 | 1,200 OK |
| 10,000 trial spawner block entities, no queries | — | 0 | 2.74 / 4.20 | baseline for the next row |
| 10,000 block entities, 30 participating | 1.6 / 12.5 / 17.1 / 34.2 | 20.8 / 52.3 / 58.1 | 2.56 / 4.18 | 1,800 OK |

- **Request cost.** Warm p99 is 16–44 µs per answered query in every
  realistic phase, within the discovery's ≤ 50 µs p99 target; p50 is 2–18
  µs (fewer queries per tick keep caches colder). Cold, the first queries
  cost about 40 µs (p50) to 175 µs (p99), with one 5 ms outlier from class
  loading: with the default 0.5 ms budget a cold server answers only about
  10–20 queries in its first busy tick and refuses the rest with `BUSY`.
- **Tick time.** The companion's own time per tick stays under 0.16 ms
  (max) in every realistic phase, 0.02–0.05 ms on average, against a 50 ms
  tick. Server tick time does not change measurably with 1–100
  participants (0.6 ms at this world size); it does not depend on the
  number of block entities (the companion never scans) or on lag (budgets
  are per tick, not per second). Isolated server tick outliers (up to 78 ms
  in a phase with no frames) are not companion time.
- **Overload and invalid traffic.** The global budgets hold for processed
  queries (about 16 answered per tick in the overload phase), but refusing
  costs about 0.5–1 µs per frame and is not charged to the time budget: 800
  abusive frames per tick took 0.5 ms per tick on average, up to 2.5 ms;
  1,000 random frames per tick 0.3 ms on average, up to 5.5 ms (cause not
  established: SC3.1 found no GC pause over 1.3 ms in that phase of the
  recording, so the earlier "GC pauses" reading was wrong; §10.5). Both
  phases need clients sending 80–200 frames
  per second each, far beyond the QoL client; a vanilla-protocol flood of
  other packets costs a server similar work. Recorded as a remaining risk
  (§9.7).
- **Memory.** About 99 bytes of heap per open session (1,000 sessions:
  +99 KB), within the discovery's ≤ 256 bytes; all of it is released on
  disconnect (0 sessions left; +8 KB residual heap noise). Non-participants
  have no state. Allocation is about 2.2–2.3 KB per answered query (mostly
  Minecraft's own reach and block-shape checks, per JFR), 1.9 KB per
  `UNAVAILABLE`, 260 bytes per ignored frame: about 280 KB/s with 30
  participants. Before SC3's `WireWriter` change each reply allocated a full
  4 KiB buffer (first run: 5.6 KB per query).
- **Bandwidth.** Per participant at 4 req/s: about 332 B/s up and 200 B/s
  down (estimated wire bytes: 83 bytes per query packet, 50 per OK reply;
  query frame 62 bytes, OK reply 29 bytes, `NOT_MODIFIED` 5 bytes before
  framing), within the ≤ 1 KiB/s target. (Corrected 2026-12-04, SC4.1:
  this line first gave the per-packet sizes as per-second rates.) One
  packet per query and one per reply; none for non-participants.
- **Cache.** The server keeps no cache. With the client's known revision an
  unchanged spawner answers `NOT_MODIFIED` (5-byte payload). The client's
  own cache (TTL 10 s) is not measured here: it is client-side and needs a
  real client; the runtime test checks that no repeated queries are sent
  while an answer is fresh.

### 9.4 Security review

Covered by `CompanionSecurityGameTest` (8 game tests),
`CompanionServerGameTest` (10), `RateLimitedLogTest` (3) and the protocol
library's vectors, fuzz and pipeline tests.

| Check | Result |
| --- | --- |
| Malformed, empty, unknown-type and clientbound frames | No reply and no state without a session; `MALFORMED` in one; the session closes after 32 |
| Oversized frames | Fabric payload codec keeps at most 4,097 bytes, never throws; the codec rejects over 256 |
| Unknown grant indices | `UNSUPPORTED`, no world access |
| Queries before negotiation | Ignored, no reply |
| Request ids | Echoed, never interpreted; zero or invalid ids are malformed |
| Wrong dimension, unloaded chunks, positions outside the world | `UNAVAILABLE`; `getChunkNow` only, loaded chunk count unchanged |
| Out of reach, replaced or different block | `UNAVAILABLE` |
| Forged or stale revisions | Data is sent; a revision matches only after authorization, never for a replaced spawner |
| Repeated HELLO, renegotiation | One answer per second per player; a later HELLO replaces the session |
| Reconnect storms | 1,000 HELLO/disconnect cycles leave no state |
| Frames after disconnect | **Fixed in SC3:** a frame handled after the disconnect event could open a session that nothing removed; now ignored |
| Log volume | Warnings at most once a minute; **fixed in SC3:** opt-in rejection logging was unbounded, now at most one line per second; neither includes payloads or provider results |
| Unauthorized providers | Disabled providers are not granted (`UNSUPPORTED`); permission is checked before extraction and before revision comparison (`PipelineTest`) |
| Fuzzing | 20,000 random and mutated frames from a negotiated and a vanilla player: every reply decodes, at most one reply per frame, largest 47 bytes, at most 2 sessions |

No request loads a chunk, scans the world, touches disk, makes an HTTP
call or runs off the server thread; there is no queue and no retry on the
server. Recoverable protocol errors never disconnect a player.

### 9.5 Cache and lifecycle

Server: sessions and per-player token buckets live in one map entry per
negotiated player, removed on BYE, disconnect, malformed close or server
stop (the `CompanionServer` is dropped). Nothing is persisted; no identity
cache. Client (unchanged since SC2, reviewed): the cache is keyed by
session id, dimension, position, block and target generation, so a value
never moves to another spawner, session or dimension; it is cleared on
disconnect, session end and new connection; entries expire after 10 s
(+2 s grace); frozen ticks are shown as paused. **Added in SC3:** after
consecutive `BUSY` replies the client waits 50, 100, 200 … ms up to 5 s
(`RetryBackoff`; a longer server hint wins), reset by any `RESULT`.

### 9.6 Distribution

`collectJars` syncs `dist/` (unchanged: `unified-qol-…`,
`unified-optimizations-…`, `unified-settings-…`) and `dist/server/`
(`unified-server-fabric-<version>.jar`, protocol library nested, no
separate download). `verifyDist` runs after it and fails if a JAR is
missing or extra, a server JAR is outside `server/`, the server JAR is not
`unified_server` or lacks the nested library, or any JAR contains
game-test, benchmark or runtime-test classes. Checked: stale and misplaced
server JARs are removed by the sync, a stray file fails the check.

### 9.7 Recommended limits and remaining risks

- **Keep the defaults** (4/s, burst 8, 64/tick, 0.5 ms/tick, 256-byte
  requests, 4 KiB responses). Warm, the 0.5 ms budget fits about 25–250
  answered queries; realistic load (100 participants at 4/s = 20 per tick)
  used about 0.05 ms on average. Cold, the budget, not the 64 cap, limits
  the first busy ticks, which is the intended behavior. No measurement
  justifies a change; the 64/tick cap was never reached by realistic load.
- Risk: refusal cost is outside the time budget (§9.3); bounded per frame
  but not per tick. Addressed by SC3.1 (§10), Q-SC13 approved.
- Risk: one benchmark run on one machine; game-test fake players, no real
  network, no Paper. Real clients and a real network remain unvalidated
  (§9.1).
- Risk: the cold-JVM first tick can spend up to one query beyond the
  budget (5 ms seen once, class loading).

## 10. SC3.1: overload hardening (2026-12-03)

Brief: "SC3.1: Server Overload Hardening". **Q-SC13 [Approved
2026-12-03]:** the PO approved dropping excessive or abusive frames
silently when needed to protect server performance. Wire format unchanged;
when the server replies changed (protocol §7.1).

### 10.1 Incoming path and who pays

| # | Step | Thread | Controlled by |
| --- | --- | --- | --- |
| 1 | TCP read, decryption, decompression, packet framing | Netty | Minecraft (outside every Unified budget) |
| 2 | Custom payload decode: our `StreamCodec` copies the frame (serverbound: at most 257 bytes since SC3.1; never throws) | Netty | Unified (copy only) |
| 3 | `handleCustomPayload` → Fabric's mixin schedules the packet on the server thread (`PacketProcessor.scheduleIfPossible`, one task per packet) | Netty → server | Minecraft and Fabric API (`fabric-networking-api-v1` 6.4.1, verified in bytecode) |
| 4 | Fabric dispatches to `UnifiedServerFabric.receive` | Server thread | Fabric |
| 5 | Session lookup by the player's UUID (server-authoritative) | Server thread | Unified |
| 6 | **Admission** (`libs/protocol` `Admission`): first byte, session, quiet window, bucket, global budgets | Server thread | Unified; not charged (map lookup and comparisons) |
| 7 | Full decode (`Codec`) of admitted frames only | Server thread | Unified; charged |
| 8 | World validation (dimension, `getChunkNow`, reach, block type), permission | Server thread | Unified; charged |
| 9 | Data extraction (provider) | Server thread | Unified; charged |
| 10 | Reply encode and `ServerPlayNetworking.send` | Server thread (send continues on Netty) | Unified for encoding (charged); Minecraft for the packet and write |
| 11 | Logging (at most one warning a minute; opt-in rejection lines at most one a second) and cleanup on disconnect | Server thread | Unified |

Unified cannot reject a packet before steps 1–4: Fabric offers no hook
before scheduling, and the payload codec must return a payload. Every
handler runs on the server thread, so all companion state is
single-threaded: no locks, no atomics, nothing touched from Netty threads
besides the immutable copy in step 2.

### 10.2 Root cause of the SC3 overload cost

SC3 decoded every frame completely before rate limiting, and answered every
refused query (one `BUSY` each, a full encode and a packet) and every
malformed frame (one `FAILURE` each); frames from players without a session
were decoded too. None of that was charged to the time budget, which only
covered query processing. Each reply also cost a Minecraft packet and a
Netty write that the benchmark did not even measure.

### 10.3 Admission, BUSY and drops

Implemented as protocol §7.1:

- **Drop (no reply, not decoded):** non-`HELLO` frames without a session;
  `HELLO`s within 20 ticks of the player's last answered one; every frame
  of a quiet session.
- **`BUSY` (once per window):** a query when the player's bucket is empty
  (hint: time to the next token) or a global per-tick budget is spent
  (hint: 50 ms); the session is then quiet until the hint.
- **`FAILURE MALFORMED`:** a malformed frame in a session; quiet for 250
  ms; the protocol session closes after 32 (the Minecraft connection is
  never touched). A closed session's frames are then dropped like any
  non-session frame; the player may negotiate again after a second.
- **Answer:** a query within every limit; it still passes steps 2 and 4–10.

State added: one quiet flag and deadline per session, and one `Long` per
online player who sent a `HELLO` (removed on disconnect). No queues. A
quiet window is never longer than the hint the player was sent, so nobody
is punished beyond the moment, and a client that honors hints never loses
a frame. Identity comes from the connection, so nobody can silence another
player.

### 10.4 Budget accounting

The time budget is now charged with the whole server-thread time of every
admitted frame (decode, validation, extraction, reply encode). It is still
checked before admitting a query and cannot interrupt work in progress, so
a tick can exceed it by one admitted frame's cost. On top of that come, per
tick: the admission checks of dropped frames (tens of nanoseconds each),
one `BUSY` per session whose window starts in that tick, and steps 1–4 and
the packet send, which belong to Minecraft and Fabric. Garbage collection
pauses are outside any budget. **There is no strict 0.5 ms ceiling**: the
bound is "0.5 ms of processed frames + one frame + one reply per session
starting a window + transport".

### 10.5 Client recovery

| Case | Client behavior |
| --- | --- |
| One `BUSY` | Wait for the hint (at least 50 ms); during the wait nothing is sent to that server, for any target |
| Consecutive `BUSY` | 50, 100, 200 … ms up to 5 s, never shorter than the hint |
| Silent drop | The query times out after 1 s; that target waits 5 s; other targets are unaffected unless a `BUSY` wait runs |
| Target change | New target generation; asked once the wait ends; never a value from the old target |
| Companion answers again | Any `RESULT` resets the streak |
| Reconnect or new session | Everything resets |

No polling and no rendering waits: Target Info shows the client-only lines
until an answer arrives.

### 10.6 Measurements (same machine, JVM and method as §9.2)

One run each; SC3's run is the "before" (`693fe53`), SC3.1's the "after".
Raw report: `mods/server/build/benchmark/sc3-benchmark.md` (not committed;
`./gradlew :mods:server:runBenchmarkServer`). Simulated load.

| Phase | Companion µs/tick mean / p99 / max, before → after | Replies before → after | Alloc B/frame before → after |
| --- | --- | --- | --- |
| 1 participating | 3.8 / 24.1 / 37.1 → 2.6 / 14.1 / 20.1 | 60 → 60 | 2,296 → 2,200 |
| 10 participating | 19.3 / 81.8 / 106 → 14.4 / 20.9 / 50.9 | 600 → 600 | 2,296 → 2,200 |
| 30 participating | 25.8 / 56.3 / 120 → 21.2 / 50.3 / 66.5 | 1,800 → 1,800 | 2,296 → 2,200 |
| 100 sessions, 10 participating | 19.0 / 70.6 / 81.9 → 19.3 / 74.0 / 181 | 600 → 600 | 2,296 → 2,200 |
| 100 present, none participating | 0 → 0 | 0 → 0 | — |
| Heavy: 100 participating at 4/s | 54.5 / 132 / 154 → 48.9 / 116 / 179 | 6,000 → 6,000 | 2,296 → 2,200 |
| **Overload: 100 × 8 queries per tick** | **496 / 1,016 / 2,527 → 91 / 390 / 792** | **240,000 → 12,595** (4,775 → 4,333 answered; 235,225 → 8,262 `BUSY`; 227,405 dropped) | **1,526 → 60** |
| Recovery: the same 100 back to 4/s (new) | — → 43.5 / 88.2 / 109 | — → 6,000, all answered | — → 2,200 |
| Malformed flood, 100 negotiated × 10 frames per tick (new) | — → 89.5 / 372 / 1,961 | — → 3,200 `FAILURE` (32 per session, then closed) | — → 20 |
| **Random frames, 100 non-negotiated × 10 per tick** | **305 / 962 / 5,530 → 34.2 / 54.8 / 64.7** | 0 → 0 | **259 → 16** |
| Repeated handshakes, 100 × HELLO per tick (new) | — → 38.0 / 166 / 205 | — → 1,500 `WELCOME` (one per player per second) | — → 50 |
| Reconnect storm, 100 × HELLO + disconnect per tick | 56.9 / 158 / 280 → 51.1 / 106 / 135 | 30,000 → 30,000 | 784 → 776 |
| Artificial lag (~13 TPS), 30 participating | 22.1 / 61.4 / 104 → 24.0 / 48.6 / 53.7 | 1,200 → 1,200 | 2,216 → 2,200 |
| 10,000 block entities, 30 participating | 20.8 / 52.3 / 58.1 → 21.9 / 46.6 / 63.6 | 1,800 → 1,800 | 2,216 → 2,200 |

Raw observations (after):

- Answered-query cost: p50 1.3–12.5 µs, p99 13–49 µs (before 16–44 µs).
- Overload: estimated outgoing bytes 400 KB/s → 28 KB/s; 98 % of refused
  frames are dropped unread.
- Allocation per replied / silent frame in overload: 867 / 16 bytes; in
  the random-frame flood, silent frames 16 bytes (the benchmark's own reply
  lambda; the companion's drop path allocates nothing).
- Worst ticks: overload's (792 µs) and the malformed flood's (1.96 ms) are
  each phase's first measured tick, when every session is open at once.
- Server tick outliers: 77 ms and 42 ms ticks match G1 young pauses of
  76.3 and 41.2 ms in the JFR recording at the same moments (phases with no
  or little companion work). A 26 ms tick in the reconnect storm had no GC;
  JFR's default settings do not record compilations or safepoints, so it is
  not attributed.
- Session heap: about 200 bytes per open session including the HELLO
  throttle entry (before 99 bytes without it; approximate, used heap after
  `System.gc()`); 0 sessions and 0 throttle entries after disconnect.
- The SC3 5.5 ms peak: the SC3 recording shows one G1 pause (1.31 ms) in
  that phase, so it was not GC; its cause was not established. That path
  (decoding non-session frames) no longer exists; the same phase now peaks
  at 65 µs.

Conclusions:

- Normal load did not regress; differences between runs are within run
  to run noise.
- Flood cost no longer grows with frames: per tick it is bounded by the
  budget plus about one frame and one reply per open session starting a
  window. The first tick of a flood from 100 sessions can still reach
  about 0.8–2 ms (one decoded frame and one reply per session).
- What remains per flooded packet is outside Unified: Netty read, packet
  decode, Fabric scheduling (one server task per packet) and garbage. The
  benchmark does not measure it (no network); a real flood also costs the
  server those steps for any other custom or vanilla packet.
- Defaults unchanged (4/s, burst 8, 64/tick, 0.5 ms).

### 10.7 Tests

| Suite | Result 2026-12-03 |
| --- | --- |
| `:libs:protocol:test` | 135 passed (8 new `AdmissionTest`) |
| `:mods:server:test` | 10 passed |
| `:mods:server:runGameTestServer` | 19 passed, twice (new: flood resilience; updated: abusive clients, global budget, malformed frames, fuzz) |
| QoL `RetryBackoffTest` | 4 passed |
| `:tests:server-runtime` Companion, QolOnly, ServerOnly (singleplayer, Fabric networking in memory) | Passed |
| Same, dedicated server over a real connection | **Blocked** (EULA not accepted in the run directories) |

## 11. SC4: Unified Server Paper (2026-12-03)

Brief: "SC4: Optional Paper Server Companion". Unified Server Paper
(`plugins/paper`, artifact `unified-server-paper-<version>.jar`) runs the
same protocol and behavior as Unified Server Fabric on Paper 26.3. Status:
implemented, unit-tested and in `dist/server/`; **the real-network test
against a real Paper server is Blocked** (no EULA accepted in its isolated
directory), so SC4 is **partially complete** until it runs (§11.8).

### 11.1 Module

```text
plugins/paper/
├── build.gradle.kts        plain `java`; paper-api compileOnly; protocol classes unpacked into the JAR
├── gradle.properties       version 26.3.0-alpha.1-SNAPSHOT; paper_api_version 26.3.build.273-stable
├── CHANGELOG.md
└── src/
    ├── main/java/unified/server/paper/
    │   ├── UnifiedServerPaper.java   JavaPlugin: config, channel, listener, lifecycle, transport
    │   ├── PaperTargetChecks.java    steps 4–9 through the Bukkit/Paper API
    │   ├── TrialSpawnerReader.java   the provider
    │   └── Reach.java                Minecraft's interaction-range check from public values
    ├── main/resources/paper-plugin.yml
    └── test/java/…                   unit tests (JDK proxies of Bukkit interfaces, no mocking library)
```

- Dependencies: `io.papermc.paper:paper-api:26.3.build.273-stable`
  (compile-only, Q-SC12; Paper Maven repository, verified 2026-12-03:
  build 273 is the latest STABLE Paper 26.3 build) and `:libs:protocol`.
  No Fabric, no Minecraft internals, no Unified Settings, no client code,
  no new Gradle plugin (the library is unpacked by the `jar` task).
- `paper-plugin.yml` (Paper's own descriptor, plugin name `UnifiedServer`,
  `api-version: '26.3'`) instead of `plugin.yml`: Paper gives such plugins
  an isolated class loader, so the bundled `unified.protocol` classes are
  invisible to other plugins and theirs to it; no relocation (shading
  tool) is needed. No commands, permissions or other endpoints.
- What both platforms share, in `:libs:protocol` since SC4:
  `CompanionEndpoint` (admission, HELLO throttle, negotiation, sessions,
  query pipeline, counters), `CompanionConfig` (keys, defaults, bounds,
  file handling; each platform passes its Gson) and `RateLimitedLog`.
  Unified Server Fabric was refactored onto them without behavior change
  (its 19 game tests and the benchmark, §11.7). What stays per platform:
  transport, player identity, tick counter, lifecycle and the live-world
  `TargetChecks` and provider.

### 11.2 Networking (verified in Paper 26.3 build 273 bytecode)

| Question | Finding |
| --- | --- |
| Incoming path | Netty decodes an unknown custom payload as `DiscardedPayload` (raw bytes, up to 32,767); `ServerCommonPacketListenerImpl.handleCustomPayload` calls `PacketUtils.ensureRunningOnSameThread` (one vanilla task per packet onto the main thread), handles `minecraft:register`/`unregister`, then `Messenger.dispatchIncomingMessage` → the plugin's `PluginMessageListener` |
| Thread | Main server thread, as on Fabric; no rescheduling, no queue of ours |
| Outgoing | `Player.sendPluginMessage` → `ClientboundCustomPayloadPacket(DiscardedPayload)`, only if the client registered the channel |
| Channel advertisement | Every incoming channel in one `minecraft:register` at join (`PlayerList.placeNewPlayer` → `CraftPlayer.sendSupportedChannels`) |
| Fabric client detection | `fabric-networking-api-v1` 6.4.1 `AbstractChanneledNetworkAddon.handle` reads `minecraft:register` (`RegistrationPayload`) in play and fires the register event QoL listens to; `canSend` becomes true. **No client or protocol change needed** |
| Framing | Raw frame both ways, as Fabric's codec; the shared vectors decode identically (unit test) |
| Lifecycle | `PlayerQuitEvent` (main thread) removes session and HELLO entry; vanilla drops queued packet tasks of a closed connection; the plugin also ignores offline players |
| Pre-plugin protection | Paper's packet limiter (`paper-global.yml`, default 500 packets/s per player over 7 s → kick) bounds any flood before Unified sees it |

Options compared for discovery: (a) rely on Paper's `minecraft:register`
announcement (chosen: no change anywhere, no traffic to vanilla clients);
(b) an optional client probe `HELLO` without announcement (rejected: sends
plugin messages to servers that never asked, needs a client change);
(c) a separate discovery channel (rejected: duplicates (a)).

### 11.3 Thread safety and costs before the plugin

All companion state is touched only on the main thread
(`onPluginMessageReceived`, `PlayerQuitEvent`, `onDisable`), so the shared
endpoint needs no locks, exactly as on Fabric. Rejected messages create no
task: admission runs inside the listener and drops on the first byte.
Paid before the plugin and outside every Unified budget: network read and
decompression, the full payload copy (up to 32,767 bytes, where Fabric's
codec keeps 257), the vanilla per-packet task, Bukkit's channel lookup and
listener dispatch. Disconnect during processing cannot happen: processing
and the quit event run on the same thread.

### 11.4 Provider

`unified:trial_spawner_cooldown`, schema 1, same as Fabric:

- Steps 4–9 with the public API: dimension = `World.getKey()`; loaded =
  bounds check, then `World.isChunkLoaded(cx, cz)` (never loads), then
  `getBlockAt`; reach = `Reach.withinBlock` from the eye location and the
  `BLOCK_INTERACTION_RANGE` attribute plus 1 block (Minecraft's own rule,
  same buffer as Fabric); type = `Material.TRIAL_SPAWNER` and the client's
  block id; permission = provider switch.
- Data: block data `TrialSpawner.State.COOLDOWN`, then
  `TrialSpawner.getCooldownEnd()` from `getState(false)` (a live view, no
  data copy, never written back), game time `World.getGameTime()`, frozen
  = `ServerTickManager.isFrozen() && !isStepping()`. Verified:
  `CraftTrialSpawner.getCooldownEnd` returns
  `TrialSpawnerStateData.cooldownEndsAt`, the field Fabric reads, so both
  platforms produce the same revision and snapshot without any
  normalization. Normal and ominous spawners are read alike.

### 11.5 Configuration

`plugins/UnifiedServer/config.json`: the same keys, defaults and bounds as
Fabric's `config/unified-server.json` (§4), one shared implementation.
Read once in `onEnable`; written only when missing; invalid values clamped
or defaulted with one warning each; an unreadable file is left untouched.
`enabled: false` registers nothing. Logging: Paper's SLF4J logger through
`RateLimitedLog` (one warning a minute, opt-in rejection lines one a
second, never payloads), plus one line of counters at disable.

### 11.6 Distribution

`collectJars` puts the plugin into `dist/server/` beside Unified Server
Fabric. `verifyDist` checks: exactly one JAR per companion; the plugin has
`paper-plugin.yml` for `unified.server.paper.UnifiedServerPaper`, bundles
`unified/protocol/…`, and holds nothing else (no Fabric, Minecraft or
Paper API classes, no nested JARs, no test or development classes); the
Fabric JAR has no Paper classes. Installation: a Paper server puts the
plugin in `plugins/`, a Fabric server the mod in `mods/`; each server
needs only its own platform's companion, and players need only QoL.

### 11.7 Performance

**Paper (SC4): not measured; SC4.1 added an offline adapter benchmark,
see [§12](#12-sc41-paper-validation-and-benchmark-2026-12-04).** Every Paper-side number (per-query cost through
the Bukkit API, main-thread scheduling, plugin-message dispatch, retained
memory in a real server) needs a running Paper server, which is blocked
on the EULA like the network test. Nothing here claims equivalence with
Fabric. What is known without a server:

- The protocol work is the same code on both platforms
  (`CompanionEndpoint`), so admission, drops, `BUSY` and the per-session
  state cost what §10.6 measured on Fabric. Paper adds, per admitted query
  only, its world reads (`isChunkLoaded`, `getBlockAt`, block data,
  `getState(false)`, the attribute and eye location), a handful of small
  wrapper objects that Fabric does not allocate.
- Per frame, admitted or not, Paper pays before the plugin: the full
  payload copy (up to 32,767 bytes instead of Fabric's 257), the vanilla
  task, Bukkit's channel lookup and listener call (§11.3).
- Zero participants: nothing is announced to vanilla clients beyond
  Paper's own `minecraft:register`, nothing is sent to them, and the
  plugin holds no state for them (unit test).
- When the network test runs, it records the plugin's counters at stop
  (queries, answered, `BUSY`, dropped, processing time) for a real 2,000
  query flood from one client.

**Fabric after the shared-endpoint refactor** (same machine and method as
§10.6, one run, `./gradlew :mods:server:runBenchmarkServer`):

| Phase | Companion µs/tick mean / p99 / max, SC3.1 → SC4 | Alloc B per replied / silent frame, SC3.1 → SC4 |
| --- | --- | --- |
| 1 participating | 2.6 / 14.1 / 20.1 → 2.9 / 19.5 / 22.0 | 2,200 / – → 2,200 / – |
| 30 participating | 21.2 / 50.3 / 66.5 → 23.4 / 62.6 / 97.0 | 2,200 / – → 2,200 / – |
| Heavy: 100 at 4/s | 48.9 / 116 / 179 → 48.7 / 111 / 132 | 2,200 / – → 2,207 / – |
| Overload: 100 × 8 per tick | 91.4 / 390 / 792 → 86.4 / 241 / 603 | 867 / 16 → 858 / 16 |
| Malformed flood | 89.5 / 372 / 1,961 → 83.3 / 357 / 1,862 | 454 / 16 → 454 / 16 |
| Random frames, no session | 34.2 / 54.8 / 64.7 → 36.1 / 66.5 / 424 | – / 16 → – / 16 |
| Repeated handshakes | 38.0 / 166 / 205 → 35.6 / 161 / 270 | 712 / 16 → 712 / 16 |

Observations: replies, drops and allocations are unchanged (the 16 bytes
per silent frame are the benchmark's own reply lambda); means are within
run-to-run noise. Single-tick maxima of 424 µs (random frames) and 475 µs
(unloaded chunks) appeared once each in this run and not in the previous
one; they are not attributed. A first version of the refactor allocated a
24-byte peer object per frame before admission (silent frames 40 bytes);
the endpoint was made generic over the platform's player type so it
allocates nothing before admission, as in SC3.1. Session heap about
151–200 bytes per session (approximate). Defaults unchanged.

### 11.8 Tests and status

| Suite | Result 2026-12-03 |
| --- | --- |
| `:libs:protocol:test` | 154 passed (new: `CompanionEndpointTest` 10, `CompanionConfigTest` 6, `RateLimitedLogTest` 3, moved from Fabric) |
| `:plugins:paper:test` | 14 passed: provider and checks against Bukkit interface proxies (dimension key, never loading chunks, world bounds, replaced block, provider switch, read-only, frozen and stepping), reach rule, shared vectors byte for byte, revisions |
| `:mods:server:test` | 3 passed (config file through Gson; the other 7 config and log tests moved to the library) |
| `:mods:server:runGameTestServer` | 19 passed after the refactor (twice) |
| `:tests:server-runtime` `Companion`, `QolOnly`, `ServerOnly` | Not rerun for SC4 (no QoL or Fabric networking change); SC3.1 results stand |
| `:tests:server-runtime` `Paper`, `PaperNoQol` | **Blocked, not run**: they start Paper 26.3 build 273 (downloaded, SHA-256 checked) only in `tests/server-runtime/build/run-paper/` and only after a person accepts the EULA there; the test never writes `eula.txt`. On 2026-12-03 the file did not exist |
| `collectJars` + `verifyDist` | Passed: `dist/server/` holds both companions |
| CI | `paper.yml` builds and unit-tests the plugin |

What the Paper scenarios check once unblocked: QoL negotiates with the
plugin over TCP (HELLO, WELCOME, capability), the exact cooldown appears
for normal and ominous spawners and follows changes, a 2,000-query flood
gets bounded `BUSY` replies and is dropped unread, the client is answered
again afterwards, reconnect negotiates again, disconnect leaves no session
(`0 open sessions` at stop), a disabled provider and a missing plugin both
fall back to client-only lines, and a client without QoL never gets a
session.

**SC4 is partially complete**: its critical criterion, a real Fabric QoL
client negotiating with Unified Server Paper, is implemented and verified
in bytecode but not yet observed on a real network.

## 12. SC4.1: Paper validation and benchmark (2026-12-04)

Brief: "SC4.1: Paper Real-Network Validation & Performance Benchmark",
from `e1e97e3`. Full method, tables and reproduction:
[docs/benchmarks/unified-server-paper-sc4-1.md](../benchmarks/unified-server-paper-sc4-1.md).

### 12.1 EULA and real-network status

On 2026-12-04 `tests/server-runtime/build/run-paper/` did not exist, so it
had no `eula.txt` (checked read-only; no `eula.txt` exists anywhere in the
repository). The Paper network scenarios (`runGameTestPaper`,
`runGameTestPaperNoQol`) and the new in-server benchmark
(`runPaperBenchmark`) were therefore **not run: Blocked**. Nothing writes
`eula.txt`, passes an EULA flag or touches a personal server.

What those tasks do, from their code (not observed): `PaperServer` starts
`java -jar paper-26.3-273.jar --nogui` as a separate process with
`online-mode=false` on a free 127.0.0.1 port, the real plugin JAR in
`plugins/`, and waits for `Done (`; `PaperScenario` connects the Fabric
client with `ConnectScreen.startConnecting` to that address, so the
connection is a real TCP socket, not an in-memory channel. Evidence of
HELLO, WELCOME, negotiation, QUERY and RESULT on that link comes from the
client (`QolProbe.session()`, `hasCooldownGrant()`, the Target Info lines)
and from the plugin's stop line (`0 open sessions`, counters).

SC4.1 extended the `Paper` scenario (compiled, not run): block
replacement, frozen server ticks (`tick freeze` shows "Cooldown paused"),
50 malformed frames over the connection without a disconnect, an
unreadable `config.json` (defaults, provider on), and the server stopping
while the client is connected (client disconnected, session dropped).

### 12.2 Code changes

- `PaperCompanion` (new, package-private): the listener, quit handler and
  `Platform<Player>` moved out of `UnifiedServerPaper`, unchanged in
  behavior, so the benchmark drives exactly the production path.
  `UnifiedServerPaper` keeps loading, registration and the stop line.
  `PaperCompanionTest` (5): main thread only, online players only, other
  channels ignored, `WELCOME` sent, quit closes the session.
- Development only, never in a production JAR or `dist/`: source sets
  `benchmark` (in-server plugin `PaperBenchmarkPlugin`,
  `SimulatedPlayer`; JAR `unified-server-paper-benchmark-*.jar` in
  `plugins/paper/build/benchmark-libs/`) and `adapterBenchmark`
  (`AdapterBenchmark`, `FakeRegistryAccess`); tasks
  `:plugins:paper:runAdapterBenchmark` and
  `:tests:server-runtime:runPaperBenchmark`. CI compiles both.
- `:mods:server:runBenchmarkServer` creates its JFR directory first (it
  failed after a clean).

### 12.3 Results in brief

- Offline adapter (Paper API's real `StandardMessenger`, production
  adapter, fake world): adapter time per tick 0.2–21 µs mean in normal
  phases (1–100 participants), 107 µs mean and 305 µs max under the
  100 × 8 per tick overload, about 100 µs mean and 307–403 µs max for
  1,000 invalid frames per tick; about 202 bytes per session; recovery on
  the first tick after the flood. One unattributed 8.2 ms tick in one run.
- Same inputs give the same `FAILURE`, `WELCOME`, drop and ignore counts as
  Fabric (shared endpoint). Paper adds about 36–60 ns and 64 bytes per
  frame in `StandardMessenger`.
- Fabric baseline (same machine, same day) agrees with SC3.1.
- Per-query cost, TPS/MSPT, GC and the real send on Paper are **not
  measured** (need the running server). The offline numbers are not
  comparable with Fabric's for anything that reads the world.
- Defaults, admission and protocol unchanged.

### 12.4 Status

| Suite | Result 2026-12-04 |
| --- | --- |
| `:plugins:paper:test` | 19 passed (14 + `PaperCompanionTest` 5) |
| `:plugins:paper:runAdapterBenchmark` | Run twice, 5 measured passes each |
| `:mods:server:runBenchmarkServer` | Run once (baseline) |
| `:tests:server-runtime:compileJava` | Passed (extended `PaperScenario`) |
| `:tests:server-runtime:runPaperBenchmark` | **Blocked** (logs BLOCKED, exit 0) |
| `runGameTestPaper`, `runGameTestPaperNoQol` | **Blocked**, not started |
| `collectJars` + `verifyDist` | Passed (benchmark JAR not in `dist/`) |

**SC4 real-network validation is not complete**; SC4 stays partially
complete until a person accepts the EULA in the isolated directory and
the two Paper scenarios pass.

## 13. SC7: server administration and diagnostics (2026-12-10)

Brief: "SC7 — Server Administration & Diagnostics", from `0326ca6`, after
the PO deployed Unified Server Paper on a real Paper server and found no
administrative commands or runtime diagnostics. Commits `b4b3982`
(shared diagnostics), `72e2091` (platform commands), `9562084` (tests).
Protocol V1, its wire bytes, the configuration keys, the limits and the
admission rules are unchanged.

### 13.1 Commands

The same read-only commands on both platforms:

| Command | Reports |
| --- | --- |
| `/unified` or `/unified help` | The command list |
| `/unified status` | Companion version; server platform and versions; Minecraft version; enabled state; protocol versions offered; incoming and outgoing registration of `unified:companion`; advertised capabilities; active sessions; configured limits |
| `/unified validate` | Local health checks, each PASS, WARN or FAIL, and a summary (§13.3) |
| `/unified stats` | The endpoint's existing counters (§13.4) |
| `/unified player <name>` | Whether that online player has a negotiated session, with its protocol and granted capabilities (§13.5) |

No reload, session reset or other write command exists (out of scope for
SC7). The commands are registered even when `"enabled": false`, so an
administrator can see why the companion is off; the channel is still not
registered and clients stay client-only.

| | Paper | Fabric |
| --- | --- | --- |
| Registration | Brigadier `BasicCommand` through the `LifecycleEvents.COMMANDS` event (Paper API) | Brigadier literals through `CommandRegistrationCallback` (`fabric-command-api-v2`) |
| Permission | `unified.admin`, declared in `paper-plugin.yml` with `default: op`; any permission plugin can grant it | Fabric permission `unified:admin` (`fabric-permission-api-v1`), falling back to operator level 3 (administrators) when no permission mod answers |
| Console | Yes (the console has every permission) | Yes (the console is level 4) |
| Completion | Subcommands; player names the sender can see | Subcommands from the command tree; online player names |
| Namespaced fallback | `/unifiedserver:unified`, always registered by Paper; `/unified` only when free | `/unified_server:unified`, always registered; `/unified` only when no other mod registered it first |

Both Fabric API modules are part of the Fabric API the companion already
required; `fabric.mod.json` now declares them. **Paper conflict handling
(verified in Paper 26.3 build 273 bytecode, `PaperCommands`):** Paper
registers `<namespace>:<label>` first, the namespace being the plugin name
lower-cased (`PluginMeta.namespace()`, so `unifiedserver`), then the plain
label only if no other plugin owns it; the returned label set tells the
plugin which it got, and a taken `/unified` is logged as a warning naming
the fallback. **Fabric conflict handling:** Brigadier merges children
into an existing node of the same name, so registering into another mod's
`/unified` would mix commands; the companion therefore registers the
short label only when the root has no `unified` child at that moment and
logs the fallback otherwise. A mod registering `/unified` *after* the
companion merges into the companion's node instead; that order is not
detectable at registration time and is not handled.

Output is plain English text on both platforms (PASS green, WARN yellow,
FAIL and errors red), like the companions' log lines. The companions have
no translation infrastructure; see Q-SC15 below.

### 13.2 Shared code

`libs/protocol` (`unified.protocol.server`), no platform classes:

- `CompanionDiagnostics`: the reports, from a `Source` the adapter
  implements by reading the running server at the moment the command runs
  (nothing remembered from start-up except how the configuration was
  loaded); `startupLine` for the log.
- `AdminCommand`: argument parsing, usage and help lines, completions,
  and whether the command succeeded (bad usage, an unknown player or any
  FAIL check do not).
- `CompanionConfig.loadReport`: the configuration with its origin (`FILE`,
  `CREATED`, `UNREADABLE`) and its warnings; `load` delegates to it, so
  behavior is unchanged.
- `CompanionEndpoint`: `session(UUID)` returns a `SessionView` with the
  protocol and grants only (never the session id); `helloSeen(UUID)` tells
  whether a HELLO was handled since the player joined (the existing HELLO
  throttle entry, removed on disconnect); `grants(config)` is the
  advertised capability list, now shared with the start-up line.

Adapters: `PaperDiagnostics` and `PaperAdminCommand`; `FabricDiagnostics`
and `FabricAdminCommand`. Commands run on the server thread on both
platforms, the endpoint's only thread. Paper suggestions may run elsewhere,
so they read only the online player list, never the endpoint.

### 13.3 Validate

Read-only, local, no world access:

| Check | PASS | WARN | FAIL |
| --- | --- | --- | --- |
| Configuration | File read, every value valid; or no file existed and the defaults were written | Values fell back or were clamped; or the default file could not be written | File unreadable: defaults in use, file unchanged |
| Companion | (not shown when enabled) | Disabled by the configuration; nothing else is checked | |
| Companion endpoint | Initialized | | Enabled but not initialized |
| Protocol | The offer includes this library's protocol; a HELLO and the WELCOME it would get survive the codec, in memory | | Either fails |
| Incoming channel | Paper: `Messenger.isIncomingChannelRegistered`; Fabric: `ServerPlayNetworking.getGlobalReceivers()` | | Not registered |
| Outgoing channel | Paper: `Messenger.isOutgoingChannelRegistered`; Fabric: both payload directions registered at start (Fabric has no lookup) | | Not registered |
| Capabilities | | Every provider disabled | |
| Provider `trial_spawner_cooldown` (when enabled) | Paper: the trial spawner and tick-manager API methods exist; Fabric: the Mixin accessor is applied to `TrialSpawnerStateData` | | Missing |
| Runtime dependencies | Paper: Gson parses; Fabric: the four Fabric API modules are loaded (versions listed) | | Missing |

The self-test sends no frame, opens no session and changes no counter
(asserted in `DiagnosticsTest`). Every report ends with: "Local checks
only: no client connection was tested." A working client connection is
shown only by `/unified player <name>` for a real player.

### 13.4 Stats

Exactly the endpoint's existing counters since the companion started (a
server start on Fabric, the plugin's enable on Paper): active sessions and
HELLO throttle entries, queries, answers, busy responses, dropped,
ignored and malformed frames, provider failures, total processing time of
admitted frames (with the average per query when there were queries), and
the last query outcome (`ValidationStep`). No new counter, timer or
profiler was added.

### 13.5 Player

From evidence only, never from assumptions:

| State | Evidence |
| --- | --- |
| Negotiated | A session exists: protocol and granted capabilities are shown |
| No active session after a HELLO | A HELLO was handled during this connection but no session exists (refused negotiation, BYE, or closed after malformed frames) |
| Pending or unknown | The client announced `unified:companion` (Paper: `getListeningPluginChannels`; Fabric: `ServerPlayNetworking.canSend`) but sent no HELLO |
| No Unified session | No HELLO and no channel announcement |
| Companion disabled | No endpoint |

The UUID, session id, payloads, queries and positions are never shown.
Offline players are reported as not online.

### 13.6 Start-up logging

One line per start, from `CompanionDiagnostics.startupLine`, for example
(real output of the Fabric game-test server):

```text
Unified Server Fabric 26.3.0-alpha.1-SNAPSHOT enabled: protocol 1, channel unified:companion, capabilities unified:trial_spawner_cooldown (schema 1); default unified-server.json written
```

Disabled: `… disabled by config.json: no channel registered, no capability
advertised`. Paper adds one line with the registered labels and the
permission. Per-query logging is unchanged: nothing per query, rejections
only with `diagnostics.log_rejections`, rate-limited (§10).

### 13.7 Tests and results (2026-12-10)

| Suite | Result |
| --- | --- |
| `:libs:protocol:test` | Passed; `DiagnosticsTest` 12 (real endpoint and frames: status, validate pass, failures, disabled, every config origin, counters, every player state, parsing, completion, start-up line) |
| `:plugins:paper:test` | 26 passed (`PaperAdminCommandTest` 7: `unified.admin` and its `op` default in the built `paper-plugin.yml`, console execution, disabled configuration, missing and negotiated sessions after a real HELLO through `PaperCompanion`, a missing channel failing validation, live counters, completion) |
| `:mods:server:runGameTestServer` | 23 passed (`CompanionAdminGameTest` 4: both labels and every subcommand registered; levels 0 and 2 refused, 3 and the console allowed; console `status` and namespaced `validate` with 7 PASS; `stats` reading a real session; unknown player, usage and help) |
| `./gradlew build`, benchmark source sets compiled, `collectJars`, `verifyDist`, `verifyDistNegative` (33 scenarios) | Passed |
| Paper commands on a real Paper server | **Not run**: needs the EULA in the isolated directory (BL-SC1) or the PO's own server; manual SC7-01 to SC7-04 |

BL-SC1 and BL-SC2 are unchanged: no real-network run happened, and SC7's
local checks are no substitute for it.

### 13.8 Open questions

- **Q-SC14 [Approved 2026-12-11]:** level 3 kept. Fabric fallback permission level. Implemented: level
  3 (administrators, `Commands.LEVEL_ADMINS`); level 2 (game masters, the
  level of most operator commands and of command blocks) is the
  alternative. Paper's `default: op` grants every operator.
- **Q-SC15 [Approved 2026-12-11]:** commands stay English. Command output language. Implemented: English only,
  like the server log; the client's `en_us`/`pt_br` rule has no server
  counterpart yet. Translating would need server-side language selection.

## 14. SC8: integrated-server data and the Shulker summary (2026-12-11)

**[Approved 2026-12-11]** Brief: Unified Client alone provides
authoritative local-server data in singleplayer and as LAN host (Q-SC4
revised), and a second capability, `unified:shulker_summary`, is served by
the local host, Unified Server Fabric and Unified Server Paper. The PO
approved on 2026-12-11 that `providers.shulker_summary` is **off by
default on remote companions** (opt-in), while integrated-server access is
on by default.

### 14.1 Architecture: one shared core, two hosts

- **`server/common`** (`:server:common`, mod id `unified_server_common`,
  version 0.1.0-SNAPSHOT): `CompanionServer`, `VanillaTargetChecks`,
  `TrialSpawnerProvider` and `ShulkerSummaryProvider`. Vanilla Minecraft and
  the protocol only: no Fabric API, no Mixin, compiled against Loom's
  server-only Minecraft JAR (no client class can leak). It is the first
  piece of R4's planned `server/common`.
- **Nested in both JARs** like the protocol: Unified Client and Unified
  Server Fabric both `include` it; its own `fabric.mod.json` lets Fabric
  Loader keep **one copy** when both are installed (verified by the
  runtime test). Paper does not use it (Bukkit API instead).
- **No Mixin any more.** The trial spawner's `cooldownEndsAt` is read
  through the public `TrialSpawnerStateData.pack()` record copy; the accessor
  Mixin and `unified_server.mixins.json` were removed from Unified Server
  Fabric (its `/unified validate` check became "Companion core").
- **Evaluated alternatives.** Duplicating the ~150 lines of providers in the
  client (rejected: duplicate provider logic, and two copies of the same
  classes when both mods are installed); bundling Unified Server Fabric
  into the client (rejected: entry point, commands and policy file are a
  server product, and Q-SC4 kept them separate); reading the integrated
  server's world from client code (rejected: a second code path that
  bypasses the protocol's validation, budgets and revision rules). The
  embedded host reuses the protocol, the endpoint, the budgets, the
  validation order and the client's `CompanionClient` unchanged.

### 14.2 The integrated-server host (`IntegratedHost`, Unified Client)

- **Only the host.** The receiver is registered per connection
  (`ServerPlayConnectionEvents.INIT`) and only for the integrated server's
  owner (`isSingleplayerOwner`), so the channel is never announced to LAN
  guests: they stay client-only unless a companion is installed.
- **Never with Unified Server Fabric.** When `unified_server` is loaded,
  the host registers nothing: no second receiver, endpoint, session or
  provider; Unified Server Fabric serves the integrated server.
- **Never on a dedicated server**, including one started in the client's
  own process.
- **Lazy and bounded.** Start-up registers three listeners; the endpoint is
  created when the owner joins and dropped when the server stops, so
  nothing crosses worlds. The host uses `CompanionConfig.defaults()` (it
  reads no file): the same budgets as a dedicated server (Q-SC10).
- **Server thread only.** Frames run on the integrated server's thread
  (Fabric's play payload handlers), never on the render thread. While the
  game is paused the integrated server does not tick and no frame is
  handled; a frozen tick rate is reported in the trial spawner snapshot as
  before.
- **Stale results** are rejected by the existing `RequestTracker` and
  target generations (target, dimension, world or session change), and a
  disconnect or world change ends the session (`onSessionEnd`).
- **Target Info disabled:** the client never sends HELLO, so the host
  answers nothing.
- **Unified Server Fabric on an integrated server** also offers the Shulker
  summary to the owner (`CompanionServer.offered`); the file's opt-in
  governs every other player.

### 14.3 `unified:shulker_summary`, schema 1

Protocol §15. Item capacity (basis points, each stack's own limit),
occupied and total slots, item count, first occupied and predominant item
ids: Shulker Preview's rules, computed by `ShulkerBoxSummary.of` in the
protocol library and shared by every platform. No slot list, per-kind
counts, components or NBT. At most 143 bytes.

Safety, on every platform: server thread; dimension, loaded chunk without
loading, reach, block identity (the named block, a Shulker Box with its
block entity), then access: the box's own lock (`canOpen`, which also
refuses spectators a box with pending loot), spawn protection and the
world border (`mayInteract`). A box whose loot table is still pending is
**unavailable** and never read, so loot is never generated. The box is
never opened (no menu, viewer count, sound or game event) and nothing is
written. Paper is more conservative: any locked box is withheld (Paper
cannot evaluate a lock's item predicate), and so is a box within the main
world's spawn-protection radius for a non-operator.

Policy: `providers.shulker_summary` (default **false**) in
`unified-server.json` and Paper's `config.json`. When on, the start-up log
warns that third-party protection plugins and mods (claims, regions) are
**not** consulted, and `/unified status` and `/unified validate` report the
provider's state. Administrators of servers with such protection should
leave it off: a player within reach could see a summary of a box the
protection would not let them open. Integrations with protection APIs are
a backlog item, outside SC8.

### 14.4 Revisions and payload size (byte counts, no timing)

`ShulkerBoxSummary.revision()` is a 64-bit FNV-1a fingerprint of the
encoded summary: deterministic, cheap, equality only (not cryptographic;
authorization runs first, protocol §5). The client sends no revision on
the first query and the cached one afterwards; an unchanged box answers
`NOT_MODIFIED`, a changed one the full summary with its new revision in
the same answer (no hash-only round trip). Codec byte counts
(`ShulkerBoxSummaryTest.serializedSizes`, frames with protocol overhead):

| Frame | Bytes |
| --- | --- |
| QUERY without / with a cached revision | 71 / 79 |
| RESULT `NOT_MODIFIED` | 5 |
| RESULT OK, typical summary (36 B data) without / with revision | 43 / 51 |
| RESULT OK, small summary (30 B) / long ids (90 B), with revision | 45 / 105 |

Per repeat, without revisions a query and a full answer cost 114 B
(typical); with revisions an unchanged repeat costs 84 B (saves 30 B) and
a changed one 130 B (16 B more). Break-even: revisions win when more than
16–40 % of repeats are unchanged (34.8 % for the typical summary). While
a player looks at a box, the client revalidates every second and most
answers are unchanged; ten unchanged polls cost 878 B instead of 1,140 B.
**Revision caching is kept** (it reuses V1's mechanism, needs no wire
change and costs nothing extra to implement); the benefit is modest and
grows with longer item ids.

### 14.5 Client presentation (Target Info §23)

An authoritative summary always wins: the icon follows the Shulker Preview
icon-source choice, the overlay draws Shulker Preview's two slot-overlay
bars on the box icon and a "Contents: N/27 slots · M items" line. A
`DENIED` answer hides the last-seen snapshot for that box until the
session ends. Without the capability the last-seen fallback is unchanged
("Contents as last seen").

### 14.6 Tests and results (2026-12-11)

- Protocol: `ShulkerBoxSummaryTest` (rules, bounds, revision, sizes),
  shared vectors (3 valid, 4 invalid), config and diagnostics tests.
- Unified Server Fabric game tests (29 passed): opt-in offer, contents and
  no change (empty, partial, mixed limits, full), revisions, a locked box
  denied even with a matching revision, pending loot never generated,
  replaced or misnamed blocks.
- Paper unit tests: lock, world border, spawn protection, loot guard.
- Client: parity of the server and Shulker Preview rules (5,000 random
  boxes; bars within one pixel), Target Info game test (client-only scenes
  with the host suspended; then the host: unopened box, preference, change
  while targeted, empty box, denial).
- Production JARs (`tests/server-runtime`): QolOnly (the client alone
  answers the exact cooldown and the Shulker summary in singleplayer),
  Companion (one core copy, no local host, Server Fabric answers the
  owner), ServerOnly. The dedicated real-network parts were **skipped**:
  no EULA is accepted in those run directories, and this task never
  accepts it.
- Not run: LAN with a real guest (needs a second client; manual QA SC8-03),
  Paper and Fabric real-network runs (EULA).

### 14.7 SC8.1: BUG-SC8-01, Paper never answered (2026-12-11)

**Report (PO, real Paper server, SC8 artifact SHA-256 `40dae93c…`).** Both
providers on, protocol 1 negotiated, both channels registered, both
capabilities granted in the player's session, `/unified validate` 8 PASS;
yet `/unified stats` showed zero queries and Target Info only client-only
lines. The same client worked in singleplayer.

**Root cause (Verified in bytecode; not yet reproduced on a real network).**
A handshake-ordering race between the Fabric client and Paper:

1. Paper sends the Login packet and, right after it, its
   `minecraft:register` channel list (`PlayerList.placeNewPlayer` →
   `CraftPlayer.sendSupportedChannels`).
2. Fabric's client handles `minecraft:register` at the head of
   `handleCustomPayload`, **on the network thread**
   (`AbstractChanneledNetworkAddon.handle`; other payloads are re-run on
   the client thread). So `ClientPlayNetworking.canSend(unified:companion)`
   can already be true when the client thread processes Login.
3. On Login, Fabric's `ClientPlayNetworkAddon.onServerReady` fires
   `ClientPlayConnectionEvents.JOIN` **and then** sends the client's own
   `minecraft:register` (`sendInitialChannelRegistrationPacket`).
   `CompanionClient` sent HELLO from JOIN when `canSend` was true, so HELLO
   reached Paper **before** the client's registration.
4. Paper handles both in order on the main thread. HELLO created a session
   and the endpoint sent WELCOME through `Player.sendPluginMessage`, which
   **drops a message silently** when the channel is not in the player's
   registered set (`CraftPlayer.sendPluginMessage` checks `channels()`).
5. The client never got WELCOME, timed out (5 s) and stayed client-only
   for the connection; the server kept a session that never received a
   query. This matches every observation.

Singleplayer was unaffected: Fabric↔Fabric connections exchange channels
in the configuration phase, and the integrated host replies through
Fabric's `ServerPlayNetworking`. Integrated-server success is therefore no
evidence for Paper. The race depends on Login and the registration list
being read together, which is typical over a real network.

**Fix.**
- **Client** (`CompanionLink`, new, plain Java; `CompanionClient` is now
  the Fabric adapter): HELLO is sent only from a client tick, never from
  JOIN or the channel-registration event. Fabric sends the client's
  registration synchronously right after the JOIN callbacks, so any later
  tick is after it; TCP keeps the order to the server. The first HELLO
  leaves on the first client tick after JOIN (at most 50 ms later).
- **Client, transport honesty:** a QUERY counts as dispatched only when the
  channel took it. If `canSend` is false or sending throws, nothing is
  tracked, the pending map stays empty and `query()` returns false (no
  rate token is spent when the channel cannot send). A HELLO that was not
  sent leaves the handshake idle, to be retried on a later tick, instead of
  awaiting a WELCOME that cannot come. A handshake that times out after a
  HELLO now logs one INFO line.
- **Paper, defence in depth** (`PaperCompanion`): a frame for a player who
  has not registered the channel is held (one frame per player, the
  latest) and sent when Paper fires `PlayerRegisterChannelEvent` for
  `unified:companion` (verified: fired on the main thread right after the
  channel is added), if the session still exists. Older client builds
  therefore also negotiate. Held frames are dropped on quit and on a live
  disable (SC9.1 `BYE`).

**What did not change:** Protocol V1 frames, codes and vectors; the
Fabric companion (its `ServerPlayNetworking.canSend` already reflects the
configuration-phase exchange); SC9.1 live configuration, permissions,
persistence, audit and session policy.

**Query discipline (regression coverage, SC8.1).** Target Info queries the
server only for a target with server data and only while the overlay is
drawn:

| Situation | Verified by | QUERY frames |
| --- | --- | --- |
| Stone, dirt, grass, oak log, chest | Target Info game test (host session open) | 0 |
| Trial spawner outside cooldown | same | 0 |
| An entity (pig) | same | 0 |
| Every client-only scene, Shulker Boxes and cooling spawners included, without a companion | same (host suspended) | 0, and no HELLO |
| HUD hidden (F1), a screen open, Target Info disabled, block details hidden (spawner) | same | 0 |
| Cooling trial spawner, 3 s | same | 1 (TTL 10 s) |
| Filled Shulker Box, 3 s | same | 3 (TTL 1 s, revision sent: `NOT_MODIFIED` when unchanged) |
| At most one request waiting for the one target | same (sampled every tick) | ≤ 1 pending |
| No session, capability not granted, other session's key, BUSY wait, rate limit, unsendable or failing channel | `CompanionLinkTest` | 0 |
| Late answers for an earlier target, duplicate and unknown ids | `CompanionLinkTest` | never shown for the current target |

Counts are frames handed to Fabric's channel by `CompanionLink`
(development accessors); HELLO (control) is counted apart from QUERY
(data). No timing was measured.

**Validation.**
- Unit: `CompanionLinkTest` 11 (client), `PaperCompanionTest` +2 (held
  WELCOME delivered on registration, dropped on quit).
- Client game test `runGameTestTargetinfo`: passed, including the new
  query-discipline scenes and every SC8 scene.
- Production JARs: `QolOnly`, `Companion`, `ServerOnly` passed (integrated
  part; their dedicated-server parts skipped: EULA). The `Paper` scenario,
  a real Paper 26.3 server over a real local connection, now also checks
  the opted-in Shulker summary; it is **BLOCKED, not run**: no EULA is
  accepted in `tests/server-runtime/build/run-paper/`, and agents never
  accept it. A person can run it by writing `eula=true` into that
  isolated directory's `eula.txt`.
- **PO manual result (2026-12-11, RM1 brief):** Shulker Summary works on the
  real Paper server after SC8.1. The other SC8.1-01 steps and the automated
  Paper runtime scenario remain pending.

## 15. SC9.1: live server configuration (2026-12-11)

Brief "SC9.1 — Live Server Configuration"; behaviour specified in the
[administration specification §1–§4](../specifications/unified-server-administration-v1.md#2-live-configuration-lifecycle-sc91)
(approved 2026-12-11). Protocol V1 is unchanged: no frame, code or
vector changed. SC9.1 was approved as an operational exception to the
feature freeze, which the PO revoked later the same day.

### 15.1 Code

| Where | What |
| --- | --- |
| `libs/protocol` `ConfigKey` | The keys ([registry](../specifications/unified-server-administration-v1.md#1-configuration-keys)): type, bounds, default, strict parsing, completion values |
| `libs/protocol` `ConfigFile` | Tree editing that keeps unknown keys, order and number text; temporary file, `force`, `.bak`, atomic move; an `Io` seam for failure tests |
| `libs/protocol` `LiveConfig` | `set` and `reload`: validation, persistence, apply on the caller's (server) thread, rollback, revision, audit, effect lines |
| `libs/protocol` `CompanionConfig.parseStrict` | Strict reading for `reload` (problems versus unknown keys) |
| `CompanionEndpoint.reconfigure`, `byeAll` | New offer and admission; open sessions' buckets rebuilt; `BYE` to every session |
| `QueryPipeline` | A grant the current offer no longer contains is answered `UNSUPPORTED` |
| `AdminCommand` | `config`, `config get`, `config set`, `reload`, completion; a `Caller` carries the actor and whether it may change |
| `server/common` `CompanionServer` | `reconfigure` and `byeAll` for the Fabric host |
| `mods/server` `UnifiedServerFabric` | Applies changes: registers or unregisters the global receiver at run time; the payload types and the disconnect hook are always registered |
| `mods/server` `FabricAdminCommand` | `unified:admin.config`, fallback level 4, on `config set` and `reload` |
| `plugins/paper` `PaperRuntime` | Applies changes on Paper: creates and registers, or `BYE`s and unregisters, the `PaperCompanion` |
| `plugins/paper` `paper-plugin.yml` | `unified.admin.config`, `default: false` |

Gson parses with `ToNumberPolicy.LAZILY_PARSED_NUMBER` on both platforms,
so a `set` rewrites numbers as they were written (`4.50` stays `4.50`).

### 15.2 Paper live activation (Q-SC21)

Investigated in Paper 26.3 build 273 bytecode: Paper sends its
`minecraft:register` list to a player when the player joins; registering
a plugin channel later does not announce it to players already online.
So on Paper `enabled: true` applies live for players who join afterwards,
and players already connected reconnect. Turning the companion off sends
`BYE` and unregisters both channels and the listener.

The "registered but disabled endpoint" option (keep the channel
registered while disabled and stay silent) was investigated and
**not adopted**: it announces the channel from a server whose
administrator turned the companion off, makes every client wait for the
negotiation timeout, and still does not reach V1 clients already
connected, which send `HELLO` only on join. No restart is required on
either platform.

On Fabric, registering the global receiver at run time makes Fabric API
send a register packet to connected players (verified in
fabric-networking-api-v1 6.4.1), and the client starts a handshake on a
late register when it has no session. This path is **not validated end to
end**, so the command tells connected players to reconnect on both
platforms.

### 15.3 What reaches existing sessions

| Change | Existing sessions | New sessions |
| --- | --- | --- |
| Provider off | `UNSUPPORTED` from the next query | Not offered |
| Provider on | Since SC9.2: `OFFER_CHANGED`, the client renegotiates. Plain V1 clients: not until the player reconnects | Offered |
| Per-player limits | Buckets rebuilt at once. Since SC9.2-D12 (corrected 2026-12-14): `OFFER_CHANGED`, the client renegotiates and paces by the new limits. Plain V1 clients keep their negotiated pacing and get `BUSY` | New limits in `WELCOME` |
| Per-tick limits, rejection log | Next frame | Same |
| `enabled: false` | `BYE`, then client-only until reconnect | No channel |
| `enabled: true` | Reconnect (see §15.2) | Negotiate |

### 15.4 Tests and results (2026-12-11)

| Check | Result |
| --- | --- |
| `:libs:protocol:test` | 198 passed. New: `LiveConfigTest` 10 (registry, strict parsing, `set` keeping unknown keys, nested data, order and number text, `.bak`, audit line; invalid, unknown and unchanged values; injected move failure; apply failure rolled back; missing and broken files; `reload` valid, invalid, unchanged, unknown keys; JSON writer escaping), `CompanionEndpointTest` +3 (provider off mid-session answered `UNSUPPORTED` and back, lowered limits on an open session, `byeAll`), `DiagnosticsTest` +1 (config commands, permission refusal, completion, status revision line) |
| `:plugins:paper:test` | 34 passed. New: `PaperRuntimeTest` 3 (live enable registers both channels and a joining player negotiates; disable sends `BYE` and unregisters; provider and limit changes keep the companion and its sessions; unknown keys kept through Gson; `unified.admin.config` `default: false` in the built descriptor; an operator without it is refused and not offered `set`) |
| `:mods:server:test` | 3 passed (lazy-number parser) |
| `:mods:server:runGameTestServer` (headless) | 33 passed. New: `CompanionLiveConfigGameTest` 4 (level 3 reads but cannot `set` or `reload`, level 4 and the console can; strict refusals; provider off answered `UNSUPPORTED` to an open session through the real dispatcher; `enabled false` ends the session with `BYE` and unregisters the receiver, `enabled true` registers it again and `validate` passes) |
| `./gradlew check`, `collectJars`, `verifyDist`, `verifyDistNegative` | Passed |
| Real network (client and server), real Paper server, LuckPerms | **Not run**: EULA rule (BL-SC1) and the PO's own server; manual QA SC9.1-01 to SC9.1-05 |

### 15.5 Limitations

- Players already connected do not discover a newly enabled companion
  without reconnecting (no session exists to tell them). *Updated
  2026-12-14:* since SC9.2, clients that declared `unified:offer_changed`
  discover a newly enabled provider and new per-player limits without
  reconnecting; plain V1 clients still need a reconnect.
- For plain V1 clients a lowered per-player limit is enforced with `BUSY`
  rather than communicated: they keep their negotiated pacing.
- Permission plugins (LuckPerms on Paper, a Fabric permission mod) and a
  permission revoked mid-session are not tested on real servers; the check
  runs on every command.
- External edits to the file apply only on `/unified reload`; there is no
  file watcher.

## RM3 / MV0 / AT0 scope (2026-12-11)

**[Approved]** Keep the companion optional and preserve Protocol V1 before
REL1. Client loader coverage and companion coverage are separate product
decisions. **[Open]** Choose exact Fabric and Paper companion targets,
whether NeoForge or Forge companions enter REL1, and whether a stable-only
server policy applies. Cross-version client/server pairing needs a separate
scope decision. The [census](../discovery/mv0-compatibility.md) records Paper
availability independently. Use the [AT0 isolated TCP design](autonomous-acceptance.md#real-tcp-and-eula-proposed)
for formal acceptance, subject to explicit PO EULA fixture setup. Historical
PO-run observations remain evidence for their original environments.

AT3 (2026-12-12) implements those isolated fixtures for Fabric 26.3 (in-process
dedicated server) and Paper 26.3 build 273. Every case uses loopback TCP,
the production companion JARs and runner-verified PO `eula.txt` fixtures,
and the dedicated cases are BLOCKED until the PO creates the fixtures. See the
[AT3 section](autonomous-acceptance.md#at3-dedicated-server-and-tcp-acceptance-implemented-by-the-at3-brief-2026-12-12).
No companion target, protocol or production behaviour changed.

## 16. MV2.2: Unified Server Fabric for Minecraft 26.4 (2026-12-12)

Brief "MV2.2 — Modern Server Port and Client Adapter Consolidation".
`-Punified.mc=26.4` builds Unified Server Fabric as
`26.4.0-alpha.1-SNAPSHOT` (`mod_version_26_4` in
`mods/server/gradle.properties`) into `build/26.4/dist/server/`, next to
the 26.4 client. The 26.3 artifacts, versions and `dist/` are unchanged.
Protocol V1, `libs/protocol` and `server:common` are unchanged. The
server JAR still nests one copy of each; Fabric API is
[0.169.3+26.4](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/0.169.3%2B26.4/),
the pin MV2.1 verified, and Loader 0.20.1, the stable Loader for 26.4 on
`meta.fabricmc.net/v2/versions/loader/26.4` (checked 2026-12-12).

### 16.1 26.4 differences

All of them are in `/unified` (SC7, SC9.1). Trial Spawner Cooldown,
Shulker Summary, query discipline and rate limits, configuration
persistence, permissions and audit needed no change.

| 26.4 change | Handling |
| --- | --- |
| Commands reject raw Brigadier argument types (`StringArgumentType.word()` fails with "Invalid argument type") | `EraCommands.word()`/`string()`: Minecraft's `StringArgument` on 26.4, Brigadier on 26.3 |
| Commands accept only Minecraft's own suggestion types; the client asks the server | `EraCommands.suggest(...)`: `SuggestionProviders.serverOnly` on 26.4 (the server and the parsed arguments, no command source), a Brigadier provider on 26.3 |
| `SharedSuggestionProvider` removed | `FabricAdminCommand.suggest` matches candidates with vanilla's rule (prefix at the start or after `.`, `_`, `/`), on both versions; `SuggestionMatchTest` |
| `Commands.getDispatcher()` removed | Server game tests read the tree from Fabric's `CommandRegistrationCallback` (`CommandTree`), on both versions; the runtime tests read the client's tree through `TestEra.hasCommand` (26.4: `commandSuggestions().dumpReport()`) |

Completion values, permission requirements, the namespaced fallback and
every message are unchanged.

### 16.2 Paper 26.4

Not ported. The previously approved requirement is a STABLE Paper build.
On 2026-12-12 `fill.papermc.io/v3/projects/paper/versions/26.4/builds`
lists 16 builds, all ALPHA (latest build 65, 2026-12-12T18:49:07Z).
**[Blocked]** Unified Server Paper stays 26.3 (build 273) only; the 26.4
runner never selects the AT3 Paper cases. Port when a STABLE Paper 26.4
build exists and the PO approves it.

### 16.3 Validation

Server game tests: 33 of 33 pass on 26.4 and on 26.3. Runtime acceptance
on the exact frozen bytes (integrated companion, integrated host, LAN,
dedicated TCP, configuration persistence, restart and permissions) is
recorded in [MV2.2 acceptance](../qa/mv2-2-modern-server.md). The 26.4
dedicated cases need the PO's `fabric-26.4` fixture
([setup](../../tests/acceptance/README.md#one-time-eula-setup-for-the-po)).

### 16.4 Minecraft 26.4.1 (MV2.3, 2026-12-23)

`-Punified.mc=26.4.1` builds `unified-server-26.4.1.0-alpha.1-SNAPSHOT.jar`
with the 26.4 adapters. The integrated host and LAN pass; dedicated TCP cases
wait for the PO's `fabric-26.4.1` fixture. Paper 26.4.1 has ALPHA builds only
and stays **[Blocked]**. Evidence: [MV2.3](../qa/mv2-3-modern-client.md).

### 16.5 Minecraft 26.2, 26.1.2, 26.1.1 and 26.1 (MV2.3, 2026-12-23)

`-Punified.mc=<version>` builds `unified-server-<version>.0-alpha.1-SNAPSHOT.jar`
from the same sources. The 52 server game tests, the integrated host and LAN
pass on each; dedicated TCP waits for a fixture per version, and Paper was not
tested. Two differences come from the versions:

- Fabric API for 26.1 and 26.1.1 has no permission module: only the operator
  level counts, named `unified.*` permissions do not exist there.
- Before 26.3 a brewing stand does not save its total time; the companion uses
  the fixed 400 ticks of those versions.

## 17. TI-O1: entity owners (2026-12-13)

`unified:entity_owner` ([Protocol V1 §16](../specifications/unified-server-protocol-v1.md#16-capability-unifiedentity_owner-schema-1-ti-o1))
is served by the shared core on Unified Server Fabric 26.3 and 26.4 and the
integrated host (`EntityOwnerProvider`, `VanillaTargetChecks` entity
targets) and by Unified Server Paper 26.3 (`EntityOwnerReader`,
`PaperTargetChecks`). Two live keys, both on by default
[Approved 2026-12-13, D3]: `providers.entity_owner` (turning it off answers
`UNSUPPORTED` from the next query) and `providers.entity_owner_names`
(owner without a name from the next query). `/unified status` shows
`entity_owner on (names on)`. Unlike the Shulker summary, both keys apply
to the integrated server's host too (it uses the defaults).
Paper 26.4 remains blocked as before (MV2.2).

## 18. TI-B1: block progress (2026-12-13)

`unified:block_progress` ([Protocol V1 §17](../specifications/unified-server-protocol-v1.md#17-capability-unifiedblock_progress-schema-1-ti-b1))
is served by the shared core on Unified Server Fabric 26.3 and 26.4 and the
integrated host (`BlockProgressProvider`) and by Unified Server Paper 26.3
(`BlockProgressReader`, public API only). Live key
`providers.block_progress`, on by default; `/unified status` shows
`block_progress on`. Platform differences: Paper has no furnace total burn
time (sent as unknown) and no comparator output (answered `UNAVAILABLE`
since TI-E1). Paper 26.4 remains blocked (MV2.2).

## 19. TI-E1: entity timers (2026-12-13)

`unified:entity_timers` ([Protocol V1 §18](../specifications/unified-server-protocol-v1.md#18-capability-unifiedentity_timers-schema-1-ti-e1))
is served by the shared core on Unified Server Fabric 26.3 and 26.4 and the
integrated host (`EntityTimersProvider`) and by Unified Server Paper 26.3
(`EntityTimersReader`, public API only). Live key `providers.entity_timers`,
on by default; `/unified status` shows `entity_timers on`; `/unified
config` lists twelve keys. The client may batch `entity_owner` and
`entity_timers` items for one entity in a single QUERY. Platform
differences: Paper has no armadillo scute timer, and its age lock is
Bukkit's flag. Paper 26.4 remains blocked (MV2.2).

## 20. SC9.2: Protocol V1 extensions (2026-12-13)

Implements [administration specification §5](../specifications/unified-server-administration-v1.md#5-protocol-extensions-sc92)
(details SC9.2-D1–D15 in §5.7, **[Approved 2026-12-14]** with the D6, D7
and D12 corrections of §20.2).

| Part | Where |
| --- | --- |
| Frames and codec | `libs/protocol`: `MessageType` 0x21/0x22/0x30/0x31, `Message.{OfferChanged,Schemas,AdminRequest,AdminResult}`, `admin/` (ops, values, payloads, statuses), `negotiation/Extensions` |
| Server endpoint | `CompanionEndpoint` offers the extension grants after the providers, answers `SCHEMAS` with a same-session `WELCOME`, paces `OFFER_CHANGED` (`tick()`), and hands `ADMIN_REQUEST` to `AdminDesk` |
| Administration | `AdminDesk` (order, permissions per request, revisions, remembered results, limits) over a platform `AdminDesk.Backend`; `SourceAdmin` is the dedicated companions' backend (version and checks from the `/unified` diagnostics source, the running `LiveConfig`, two permission predicates) |
| Fabric server | `UnifiedServerFabric.adminBackend`: `unified:admin` / `unified:admin.config` (op levels 3 / 4) on the player's command source; out-of-band sender and `END_SERVER_TICK` hook |
| Paper | `PaperRuntime` attaches `SourceAdmin` with `unified.admin` / `unified.admin.config`; `PaperCompanion` runs the tick task and finds online players |
| Integrated host | `IntegratedHost.HostAdmin`: `INFO` only |
| Client | `ClientHandshake` accepts the same-session regrant; `CompanionLink` declares `unified:offer_changed` (and `unified:admin` when granted) through `SCHEMAS`, renegotiates on `OFFER_CHANGED`, and keeps the last 16 admin results; the admin request API is development-only until SC9.3 |

Old peers: a V1 client never declares an extension, so it gets no extension
frame and the extension ids in its `WELCOME` are ignored (E3). A new client
on an old server is never granted `unified:schemas`, so it sends nothing new.
Target Info query discipline is unchanged: renegotiation sends one `HELLO`,
and queries follow the new grants.

Tests: protocol vectors (SC9.2 section), `AdminEndpointTest` (negotiation,
pacing, authorization, malformed and replayed requests, conflicts, rate
limits, reconnects), `CompanionLinkTest`, `PaperRuntimeTest`, and the Fabric
server game test `AdminProtocolGameTest` (real permission predicates and
LiveConfig). Acceptance: AT3-FABRIC-TCP (renegotiation, guest and operator
administration over TCP, audit `via protocol`), AT3-PAPER-TCP
(renegotiation, guest administration), AT3-INTEGRATED-HOST (host `INFO`),
AT2-TARGET. Evidence: §20.1. Paper 26.4 stays blocked (MV2.2).

### 20.1 Evidence (2026-12-13)

Local-first runner, frozen artifacts (SHA-256), desktop concurrency 2.

| Target | Artifacts | Verdicts |
| --- | --- | --- |
| 26.3 | client `41656cba948c9cd8bb362069debf0436ce4bb858c43017a6c322a6a29fa419a7`, Fabric server `8a55c2d266ec318d337dc904167c2229ac7434b6de9e3d6c2180b5bdb21e4e6b`, Paper `53bad3c6872f9a8f102afca3314b84f8a56be351c92b0523e711353be8cc2352` | AT3-FABRIC-TCP, AT3-PAPER-TCP, AT3-INTEGRATED-HOST, AT3-INTEGRATED-COMPANION PASS (`run-1td4uvb6`); AT2-TARGET PASS (`run-05zff19k`) |
| 26.4 | client `a96d70fe3b83349ffe9075244b0be4c07bf3173aa22af8627733dd18d4874e2e`, Fabric server `485b2cd073ab8e2bce6d0aa9b5120c6111becf52aa737675440e9a3d6330a3e4` | AT3-INTEGRATED-HOST, AT3-INTEGRATED-COMPANION PASS (`run-o3g7e3uu`); AT2-TARGET PASS (`run-179093ij`); AT3-FABRIC-TCP PASS (`run-sf6moeoq`, after an `--online` fetch of the pinned Fabric server launcher) |

The first AT2-TARGET run failed on an intended change: with a provider
turned off live, the client now renegotiates before asking, so the owner
check expects no query instead of one `UNSUPPORTED` answer (the fixture
was updated; the artifacts are unchanged). Server game tests: 52/52 on
26.3 and 26.4. Paper 26.4: blocked (MV2.2).

### 20.2 Decision closure (2026-12-14)

The PO approved SC9.2-D1–D15 in the SC9.3 brief, with three corrections,
implemented in `AdminDesk` and `CompanionEndpoint`:

| Decision | Correction | Test (`AdminEndpointTest`) |
| --- | --- | --- |
| D6 | Writing needs `admin.config` **and** `admin`; `admin.config` alone is refused everywhere (no write-only state, nothing granted implicitly). The commands already behaved this way. | `writeNeedsReadAndTheConfigPermissionAloneGrantsNothing` |
| D7 | A remembered result is re-authorized: still never applied twice, but `DENIED` (no values, revision 0) after the permission is revoked; `INFO` stays public | `aReplayIsReauthorizedAndNeverReapplied` |
| D12 | A change of the advertised `WELCOME` limits sends `OFFER_CHANGED` too, with the same pacing and coalescing; server-only budgets do not | `liveChangesArePacedToOnePerSecondPerSession` |

## 21. SC9.3: Unified Server Settings module (2026-12-14)

Implements [administration specification §7](../specifications/unified-server-administration-v1.md#7-unified-server-settings-module-sc93)
and the module navigation of
[Settings §31](unified-settings-integration.md#31-module-selector-and-contextual-sidebar-sc93-implemented-2026-12-14).
No server or protocol change: the module uses the SC9.2 frames.

| Part | Where |
| --- | --- |
| Module | `client/fabric` `unified.serversettings`: `UnifiedServerSettingsComponent` (registered by `UnifiedClientFabric` after QoL), `ServerSettingsProvider`, `ServerSettingsWorkspace` (Overview, Configuration) |
| State machine | `ServerAdminModel` (pure Java): link state, access from the server's answers, drafts and local validation, sequential revision-checked `SET`s, `RELOAD`, reports, the client's own pacing (2 requests/s, burst 4; writes 1.1 s apart), 5 s answer timeout, one `BUSY` retry |
| Runtime | `ServerSettingsRuntime`: one model, results through `CompanionClient.adminSink`, ticked while the page is open or a request is outstanding |
| Companion link | `CompanionClient.wantForSettings()` negotiates for the page even with Target Info off; `status()` exposes the handshake, mismatch range and BYE; `CompanionLink` resets the request bucket on a new `WELCOME` (client half of D12) and delivers late `ADMIN_RESULT`s for evidence |
| Translations | `assets/unified_client/lang/{en_us,pt_br}.json` (required by `verifyDist`) |

Tests: `ServerSettingsModelTest` (19 cases) runs the real `CompanionLink`
against the real `CompanionEndpoint`, `AdminDesk` and `LiveConfig`: guest,
reader and writer views, invalid input, sequential saves, conflicts,
partial success, `BUSY`, `DENIED` after revocation, `FAILED` writes (an
injected I/O failure), lost answers, reload, provider and limit changes
mid-batch, session replacement, disconnects and the remote disable.
Real-network evidence: `ServerSettingsUiScenario` in the AT3 cases
(integrated host, Fabric TCP guest/operator/reader/disable, Fabric without
a companion, Paper guest), screenshots `sc93-*`.

Runtime verdicts (2026-12-14, local-first runner, frozen SHA-256-verified
JARs, source `86553e4` plus the SC9.3 working tree):

| Target | Cases | Verdict |
| --- | --- | --- |
| 26.3 (run `ybeg6gu8`, client `b0b252c7…`) | AT2-SETTINGS, AT3-INTEGRATED-HOST, AT3-INTEGRATED-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-NO-COMPANION, AT3-PAPER-TCP | 6 PASS |
| 26.4 (run `vbnau225`, client `a114695f…`) | AT3-INTEGRATED-HOST, AT3-INTEGRATED-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-NO-COMPANION | 4 PASS |
| 26.4 (run `v4nhajuc`, same client) | AT2-SETTINGS | PASS (its first attempt in `vbnau225` failed to compile an untouched file while a concurrent scenario built; see the technical backlog) |
| Paper 26.4 | — | not run: no stable Paper 26.4 (existing blocker) |

On the real network the page reported a `BUSY` from the shared admin
budget (`sc93-fabric-busy` when it occurs), `CONFLICT` with the draft kept,
`DENIED` after revocation, a reload, and the remote disable as "switched
off by this client". `FAILED` writes and lost answers are covered by
`ServerSettingsModelTest` only (they need an injected failure).

### 21.1 SC9.3.1 stabilization (2026-12-14)

- **Sensitive entries:** the code was already consistent (registry →
  `SCHEMA` flag → client decoding → warning). The SC9.3 report was wrong.
  Now asserted over real TCP on 26.3 and 26.4 (exactly
  `providers.shulker_summary` carries `SENSITIVE`, the warning is on screen;
  `sc93-fabric-sensitive`).
- **Remote disable:** confirmed only by an `OK` (spec §7.3); a pending
  request followed by the end of the session is now unknown, and a session
  the server ended by itself is not this client's change.
- **Runtime fault injection without development code:** a read-only
  `config/` directory on the dedicated server makes the atomic save fail;
  the page shows `FAILED`, nothing changed, the draft kept
  (`sc93-fabric-failed`, 26.3 and 26.4). Lost answers and a forced `BUSY`
  stay unit-test evidence (`ServerSettingsModelTest`); `BUSY` was observed
  at runtime once in SC9.3 but is not forced.
- **Concurrent acceptance race:** cause and fix in the
  [technical backlog](../development/technical-backlog.md) (prepare built
  nothing; 26.4 adapters always rewrote shared sources). No launch rebuilt
  anything in the runs below (no `rebuilt-tasks.txt`).

| Target | Run | Verdict |
| --- | --- | --- |
| 26.3 acceptance profile (AT1, AT2, AT3), client `688d0a4b…` | `run-9p9lyp0j` | 32 PASS, 4 FAIL (AT1-SETTINGS, AT2-MODMENU, AT2-MODMENU-PACKAGED, AT2-FAST-PING: tests still expecting SC9.3's removed module rows) |
| 26.3, the four after the test fixes | `run-_bviemeh` | 4 PASS |
| 26.4 suite at2 (AT1, AT2), client `77384f71…` | `run-9_e1zxgw` | 25 PASS (AT2-SETTINGS includes the boolean-row check that failed once in SC9.3) |
| 26.4 suite at3 | `run-zw5ldj3w` | 8 PASS |
| Fabric server GameTests (`:mods:server:runGameTestServer`) | 26.3, 26.4 | 52/52 each |
| Paper 26.4 | — | not run: no stable Paper 26.4 |

## 22. R4-S1: universal Unified Server JAR (2026-12-14)

**[Approved 2026-12-14, PO brief R4-S1]** Implement the production universal
server artifact for the companions that exist today (Fabric and Paper),
including the Q-U6 Paper library-loading requirements
([MV1 Q-U6 behaviour](multi-version-client.md#paper-nested-libraries-q-u6),
approved by this brief). Universal Server packaging is the highest
priority ([roadmap](../../ROADMAP.md)). Evidence labels as in R4-S0:
**Verified** (observed at run time), **Static**, **Inferred**, **Proposed**.

### 22.1 Artifacts

| Artifact | Platforms | Role |
| --- | --- | --- |
| `dist/server/unified-server-<version>.jar` | Fabric 26.3 + Paper 26.3 (one file); Fabric 26.4 (`build/26.4/dist/server/`) | **Universal** production JAR (Q-U2, Q-U3 naming) |
| `dist/server/unified-server-<version>-fabric.jar` | Fabric 26.3, 26.4 | Loader-specific **fallback** (named per Q-R4S1-2 since 2026-12-14; formerly `unified-server-fabric-<version>.jar`) |
| `dist/server/unified-server-<version>-paper.jar` | Paper 26.3 | Loader-specific **fallback** (protocol flattened, no loader; formerly `unified-server-paper-<version>.jar`) |

The fallbacks stay until universal packaging is proven safe across the
REL1 matrix ([Open] which release drops them). Install **one** of them per
server: the universal JAR and a fallback share the mod id `unified_server`
and the plugin name `UnifiedServer`, so Fabric refuses the duplicate mod and
Paper loads only one plugin of that name.

The universal version is the Unified Server product version, read from
`mods/server/gradle.properties` (the 26.3 build requires the Paper
companion to carry the same version). Server product consolidation into
one version file stays **[Open]** (MV1).

### 22.2 Layout (`:server:universal`, assembly only)

The assembly takes the **production Fabric JAR unchanged** (classes,
`fabric.mod.json`, Loom manifest and the two nested libraries in
`META-INF/jars/`: `unified-protocol` and `unified-server-common`) and adds:

- the Paper classes (`unified/server/paper/**`, compiled against
  `paper-api` only), including the loader `unified.server.paper.boot`;
- `paper-plugin.yml` with `loader: unified.server.paper.boot.UnifiedServerPaperLoader`
  (name `UnifiedServer`, same permissions as the fallback);
- `META-INF/unified/server-libraries.txt`: one line per nested library,
  `<sha256> <length> <name> <platforms>` (protocol `fabric,paper`, companion
  core `fabric`);
- `META-INF/unified/server-platforms.properties`: the Minecraft releases
  each platform of this artifact is validated on (Q-VER2): 26.3 build
  `fabric.minecraft=26.3`, `paper.minecraft=26.3`; 26.4 build
  `fabric.minecraft=26.4`, `paper.minecraft=` (empty: Paper 26.4 blocked).

Duplicates fail; timestamps and order are fixed, so a rebuild gives the
same SHA-256 (**Verified**: clean rebuild, identical digest).

### 22.3 Fabric

Fabric Loader reads `fabric.mod.json` and the nested JARs as before; the
Paper classes and `paper-plugin.yml` are inert files. Nothing about the
Fabric companion changed: same mod id, entry point, dependencies, nested
libraries (one protocol and one core copy with Unified Client installed,
SC2-08) and configuration file.

### 22.4 Paper: the library loader (Q-U6)

Paper does not read nested JARs. Before any plugin class loads,
`UnifiedServerPaperLoader`:

1. **Validated platform (fail closed).** Reads `paper.minecraft` and the
   running server's release (`ServerBuildInfo.minecraftVersionId()`); a
   release not listed refuses the plugin ("not validated on Paper …").
2. **Integrity before cache.** `NestedLibraries` (JDK only) parses the
   manifest (safe basenames, 64-hex digests, bounded lengths, no
   duplicates), requires the nested entries and the manifest to name
   exactly the same libraries, and hashes each Paper library entry with
   bounded reads. Any mismatch stops before the cache is created or
   changed.
3. **Fixed safe cache.** `plugins/UnifiedServer/libraries/` only;
   digest-qualified names (`unified-protocol-<v>-<sha256[0:16]>.jar`);
   the directory, the cache file and the lock file must not be symbolic
   links; the cache file must be a regular file.
4. **Concurrency.** An in-process lock and an exclusive `FileChannel` lock
   on `libraries/.lock` (60 s timeout, then refusal).
5. **Reuse or atomic repair.** An existing file is rehashed every start: a
   match is reused untouched (no write); otherwise the entry is streamed to
   a unique `.<name>.<uuid>.tmp` sibling (`CREATE_NEW`), length and digest
   checked, forced to disk, published with `ATOMIC_MOVE` (no atomic move:
   refusal), then the published file is verified again.
6. **Fail closed.** Every failure throws from `classloader(...)`: Paper
   logs "Error loading plugin: Unified Server: refusing to load …" and does
   not load the plugin; the server itself keeps running (**Verified**).
   Only the call's own temporary file is deleted; abandoned temporary files
   of an interrupted start are ignored; a destination is never truncated.
7. **Isolation.** Only libraries listed for `paper` (the protocol) are
   added, through `PluginClasspathBuilder.addLibrary(JarLibrary)`, to the
   plugin's own class loader. The companion core (Minecraft-based) and the
   Fabric adapter are never added.

**Fabric adapter bytes on Paper.** The Fabric adapter classes
(`unified/server/*.class`) are inside the outer JAR, which is the Paper
plugin's code source, so they are *resolvable* by the plugin class loader
but never referenced: `verifyDist` rejects any Paper class referencing
Fabric, NeoForge, Forge, Mixin, Minecraft or the companion core (and any
Fabric class referencing Paper), and the dedicated run's class-load log
shows none of them loaded (**Verified**). Fabric Loader, Fabric API, Mixin
and NeoForge classes are absent on Paper. Moving each adapter into its own
nested JAR would make them unresolvable too; that is **[Proposed]** and
not needed by the brief's evidence (Q-R4S1-1: kept, nested adapters deferred).

### 22.5 NeoForge and Forge: how they join later [Proposed]

> **2026-12-24:** the NeoForge part now exists ([§26](#26-sc94-unified-server-neoforge-adapter-2026-12-24)).
> The Forge part below still describes the plan.

No runtime support is claimed and no descriptor ships (`verifyDist`
forbids `META-INF/neoforge.mods.toml` and `META-INF/mods.toml` in the
universal JAR until an adapter is validated).

- **NeoForge.** Add a `server-neoforge` adapter project (`@Mod`, both
  dists, compiled against NeoForge only), `META-INF/neoforge.mods.toml`
  (mod id `unified_server`) and `META-INF/jarjar/metadata.json` pointing at
  the same `META-INF/jars/` entries (R4-S0 showed NeoForge selects them);
  list `neoforge` in the manifest platforms of the protocol and the core;
  add `neoforge.minecraft` to the platform list; extend the contract
  (`--neoforge-mod`, `--isolate unified/server/neoforge/**=…`). Payload
  ownership (Q-MDA20 / Q-R7) must be decided first. Evidence needed: the PO's
  `neoforge-26.3` fixture and a dedicated run of the same bytes.
- **Forge.** FML reads `META-INF/mods.toml`, takes Mixin configurations
  from the manifest and bundles a Mixin without `JAVA_25` (R4-S0 §24.4):
  until a Forge runtime run proves the shared bytes, Forge gets a
  **suffixed separate artifact** (`unified-server-<version>-forge.jar`),
  as the versioning policy allows.

Each new platform repeats the R4-S1 dedicated cases from the same SHA.

### 22.6 Configuration and protocol compatibility

- **No migration.** Fabric keeps `config/unified-server.json`; Paper keeps
  `plugins/UnifiedServer/config.json` (same plugin name). Switching
  between a fallback and the universal JAR, in either direction, reads and
  writes the same files with the same schema; the only new state is the
  library cache `plugins/UnifiedServer/libraries/`, which may be deleted at
  any time (rebuilt on the next start) and is ignored by the fallback.
- **Protocol V1** and the capability set are unchanged; clients cannot
  tell the artifacts apart (same channel, handshake and answers).
- No inventory-mutation capability, no Shulker Access and no Inventory Sort
  change in this milestone.

### 22.7 Packaging guard

`verifyDist` expects `server/unified-server-<version>.jar` beside the
fallbacks and checks: mod id, Fabric entry point, Paper main and loader,
the nested protocol and core with their provenance, the integrity manifest
recomputed (digest, length, no duplicate, omission, extra or unsafe name),
adapter isolation (`--isolate`), no NeoForge/Forge descriptor, no Mixin
configuration, no flattened core, no client code. 13 new negative scenarios
(U1–U13) run in `verifyDistNegative` on 26.3 (49 in total) and 26.4 (47)
([packaging guard](../development/packaging-guard.md)).

### 22.8 Validation (2026-12-14, desktop, local-first)

Artifacts (immutable; frozen read-only per run, SHA-256 checked before and after):

| File | SHA-256 |
| --- | --- |
| `dist/server/unified-server-26.3.0-alpha.1-SNAPSHOT.jar` (universal) | `b6d584ce11eb1a2f4456e78690ee7a64797a5c32df89d933575b2b30646d1781` |
| `dist/server/unified-server-fabric-26.3.0-alpha.1-SNAPSHOT.jar` (fallback) | `c68dec1eb019a64f4614949a06f6908b4b0e1f10269a31ad7d396bcacda42c90` |
| `dist/server/unified-server-paper-26.3.0-alpha.1-SNAPSHOT.jar` (fallback) | `04f0f66d963f1fe4100fde9c2c5196594b828e02c312a4b9b1a4e0660518b8ca` |
| `build/26.4/dist/server/unified-server-26.4.0-alpha.1-SNAPSHOT.jar` (universal, Fabric) | `879c31196d9ed298c9f5ce3eb57d0126c0b463b9af581b4cb31ee76032b93c13` |
| `build/26.4/dist/server/unified-server-fabric-26.4.0-alpha.1-SNAPSHOT.jar` (fallback) | `842268ea48818e86fdae036160abe6e6e8e045645cef3924cd2a0f7f3974b5b8` |

| Check | Result |
| --- | --- |
| `NestedLibrariesTest` (cold, warm without write, truncated and same-size repair, tampered entry before cache change, missing/extra libraries, unsafe names, symbolic links, interrupted write and abandoned temporaries, denied replacement, competing threads and three competing JVMs) | 14/14 PASS; `:plugins:paper:test` 53/53 |
| `verifyDist` + `verifyDistNegative` | 26.3: 49 scenarios; 26.4: 47; PASS |
| `:mods:server:runGameTestServer` | 52/52 PASS |
| `--suite at3 --online --jobs 2` (`build/acceptance/run-_8lwfdf5`), universal JAR for every companion role | 11/11 PASS: integrated 3, LAN 1, dedicated TCP 7 (Fabric TCP with restart, live configuration, permissions, every Target Info provider and SC9.3 administration; Paper TCP; Paper LuckPerms; vanilla and no-companion cases). Evidence `production-jars.txt`: the same `b6d584ce…1781` as `fabric-mod` (integrated), `fabric-server-mod` and `paper-plugin` |
| `--suite r4-s1` (`build/acceptance/run-zw5ldj3w`) | R4S1-FABRIC PASS, R4S1-FABRIC-26.4 PASS, R4S1-PAPER PASS (cold, warm, truncated, same-size, tampered refused, 26.4 artifact refused as not validated, final reuse; isolation and clean exit on every start) |

An earlier AT3 attempt failed AT3-FABRIC-TCP only because the harness
required the file name prefix `unified-server-fabric-`; the check now
accepts any `unified-server-` companion. Paper 26.4: **Blocked** (only
ALPHA builds, latest #67 on 2026-12-13, fill.papermc.io). NeoForge and
Forge: not ported, no claim.

### 22.9 Open questions

R4-S1 was accepted by the PO on 2026-12-14; the questions are closed:

- **Q-R4S1-1 [Approved 2026-12-14]:** keep the current adapter layout.
  Separate nested adapter JARs are **[Deferred]** unless a future loader's
  compatibility requires them.
- **Q-R4S1-2 [Approved 2026-12-14]:** universal packaging is the primary
  distribution. Loader-specific fallbacks stay as development artifacts,
  named `unified-server-<version>-<platform>.jar` (`collectJars` renames
  the module outputs; bytes unchanged), and are published only where
  necessary.
- **Q-R4S1-3 [Approved 2026-12-14]:** the release profile runs the
  applicable R4-S1 cases (`PROFILES["release"]` includes `r4-s1`); the
  acceptance profile does not.

**Closure validation (2026-12-14).** `verifyDist` and
`verifyDistNegative` pass on 26.3 (49) and 26.4 (47) with the renamed
fallbacks; 36 runner unit tests pass; `--suite r4-s1`
(`run-8gs2d_1s`) 3/3 PASS with the unchanged universal JARs;
AT3-FABRIC-TCP and AT3-PAPER-TCP with `--server-artifact fallback`
(`run-qxefm8ko`) PASS, loading `unified-server-26.3.0-alpha.1-SNAPSHOT-fabric.jar`
(`c68dec1e…2c90`) and `…-paper.jar` (`04f0f66d…b8ca`), the same bytes
as in §22.8 under their former names.

## 23. SA2: Shulker Access engine on the integrated host (2026-12-14)

SA2 adds the first inventory-write capability, `unified:shulker_access`, as
an additive Protocol V1 extension
([protocol draft](../specifications/shulker-access-protocol-v1-draft.md),
[Shulker Access V1 §17](../qol/specifications/shulker-access-v1.md#17-sa2-implementation-and-acceptance)).
Layout and codes are [Proposed] until the PO reviews SA2.

- **Modules.**
  - `libs/protocol`: the platform-neutral planner (`unified.protocol.shulker`), the frames and the per-session `ShulkerDesk` (tokens, replay, rate limit, fault disable).
  - `server/common`: `ShulkerEngine` and `CursorDigest`, on Minecraft classes.
  - The endpoint offers the capability only while an engine is attached (`CompanionEndpoint.attachShulkerAccess`).
- **Who attaches it.**
  - Only Unified Client's integrated host, for the singleplayer owner.
  - Unified Server Fabric and Paper do not attach it, so dedicated servers and LAN guests never see the capability. That is SA3 and SA4, each with its own brief.
- **Admission.** SA frames pass the global request and time budgets like admin frames. Over budget they are answered `BUSY`.
- **State.**
  - Tokens and remembered answers live in memory per session and die with it.
  - Nothing is persisted and no world data is added: the box keeps vanilla's `CONTAINER` component only, so vanilla world compatibility is unchanged.
- **Packaging.** No new artifact, entry point, Mixin configuration or nested library. `verifyDist` passes unchanged on 26.3 and 26.4.

## 24. L10N1: Brazilian Portuguese terminology (2026-12-15)

[Approved 2026-12-15, PO brief L10N1.] The literal "companheiro (do servidor)" for "companion" read as unnatural in
Brazilian Portuguese, so player-facing pt_br text follows this convention. English text, translation keys, feature,
capability, configuration and protocol identifiers, class and artifact names, permissions and commands are unchanged
(this is wording only).

| Use | Where | Example |
| --- | --- | --- |
| **Unified Server** (the product name, the same in both languages) | The thing the player is connected to or administers: status, errors, configuration, diagnostics. | "Unified Server ativado"; "Conexão estabelecida com o Unified Server."; "Unified Server indisponível" |
| **módulo do servidor** | A generic reference to the optional server component (not the named product), or a diagnostic row about the component itself. | "Ponto de acesso do módulo do servidor"; the integrated host "responde como o módulo do servidor" |
| **em tempo real** | The live (no restart) configuration. | "Configuração do Unified Server em tempo real (administradores)" |
| Not used | "companheiro", "acompanhante" for the server component. | |

Applied to `client/fabric/src/main/resources/assets/unified_client/lang/pt_br.json` and, as a consistency edit of the
Portuguese copy, to the website's pt-BR text (formerly "complemento"). Historical records, the engineering article about
the SC8 evidence, the English text and technical documentation keep their original wording. `ServerTerminologyTest`
keeps both language files complete, their placeholders equal and "companheiro" out of pt_br. Evidence: real pt_br
screenshots of the Unified Server module on the integrated host (`AT3-INTEGRATED-COMPANION`, `sc93-*-pt-br`) and with no
world (`AT2-SETTINGS`, screenshot 73); a dedicated-server connection in pt_br is manual QA (L10N-01).

## SA3 dedicated Fabric safety review (2026-12-16)

**[Approved requirements, PO].** Reuse the endpoint's server-thread
admission, negotiation, desk and common engine. Dedicated Fabric requires
`providers.shulker_access = false` by default and a separate
`unified.shulker_access` permission. Use operator level 2 only when the
permission provider has no decision. Explicit denial wins, including
on replays. Neither administration permission grants access by itself.
Reload, policy changes, spectator transitions and permission loss must
invalidate access and update the negotiated offer. Administration must
expose the policy, grant and per-session outcomes without item details.

**Controlled implementation [Approved 2026-12-17, PO].** Dedicated
Fabric attaches the same engine as the integrated host when enabled.
Fabric Permission API uses identifier `unified:shulker_access` and
`PermissionLevel.GAMEMASTERS` (level 2). The client must explicitly
negotiate schema 2. Each tick the server checks live authorization on
participating connections and invalidates stale revisions. Each request
also checks live authorization before replay. The two Fabric server
Mixins invalidate menu lifecycle and observation generations, including
vanilla inventory reuse and predicted clicks. The lifecycle hooks are
required in both Fabric and universal distributions.

`/unified status` includes attachment state. `/unified player <name>`
reports the negotiated grant, action outcomes and replay counts without
inventory details. Changing the policy through the existing configuration
path updates the offer. A disabled policy detaches the desk. Paper has no
backend. See the [SA3 evidence and limits](../qa/sa3.md#controlled-publication).

## 25. SA4: Paper Shulker Access adapter (2026-12-19)

**[Approved 2026-12-19, PO, A2]** after the [SA4 safety gate](../qa/sa4.md)
showed that the public Paper API cannot keep the qualified boundary:

- Shulker Access on Paper uses a Paper-specific NMS adapter. NMS is
  allowed only there, never in the shared protocol, the planner, the
  client, other Paper providers or the configuration contracts. Existing
  providers stay on the public API.
- Build tooling: the official `paperweight-userdev`, with the dev bundle
  pinned to Paper 26.3 build 273.
- Protocol V1 and observation schema 2 are unchanged. Schema 3 (A1) was
  rejected.
- One transaction engine: the adapter reuses `ShulkerEngine` and
  `VanillaStorage` from `server/common`. There is no second engine,
  escrow, journal or compensation.

### 25.1 Modules and the NMS boundary

| Module | Contains | May reference |
| --- | --- | --- |
| `:plugins:paper-shulker` (new) | `unified.server.paper.shulker`: `PaperShulkerAccess` (qualification, attachment, desk backend), `PaperMenus` (the engine's `Host`: menu generations, parent rule, the event), `UnifiedShulkerAccessEvent` | Paper API, Minecraft and CraftBukkit (dev bundle, `compileOnly`), `:server:common`, `:libs:protocol` |
| `:server:common` | `ShulkerEngine`, `VanillaStorage`, the planner glue; vanilla Minecraft only (compiled by Loom against 26.3) | Minecraft; never Fabric, Paper or Bukkit |
| `:plugins:paper` | the existing API-only plugin; `PaperRuntime` attaches the adapter through its public class | Paper API, `:libs:protocol`, the adapter's public classes; never Minecraft or CraftBukkit |

Paper 26.3 runs with Mojang names, so `server/common`'s classes link on
Paper unchanged. The plugin JARs carry the adapter and only
`unified/server/common/shulker/**`, flattened into the universal JAR and the
`-paper` fallback. The core library's platforms in
`META-INF/unified/server-libraries.txt` become `fabric,paper`. They never
bundle Minecraft, CraftBukkit or Paper classes.

`verifyDist` enforces the boundary in both Paper-capable JARs:

- `unified/server/paper/*` and `unified/server/paper/boot/**` must not reference
  `net/minecraft/`, `com/mojang/`, `org/bukkit/craftbukkit/` or `unified/server/common/`.
- The adapter must not reference Fabric, NeoForge, Forge or Mixin.
- The engine package must not reference Bukkit or Paper.
- The fallback may hold only `unified/server/common/shulker/` from the core (`--confine`).
- The adapter and engine classes are required.

The negative scenarios `14d`–`14h` and `U14`–`U17` prove each rule
([packaging guard](../development/packaging-guard.md)).

### 25.2 Engine host

`ShulkerEngine.Host` holds what differs between platforms; the Fabric
host is the former behaviour:

- **`generation`, `observed`.** Fabric uses its Mixins. Paper adds a vanilla
  `ContainerListener` to each observed menu (`addSlotListener`). It fires at
  the point the Fabric Mixin counts. Paper also bumps the generation on
  every Bukkit click, drag, open and close of that player. Untracked menus
  are refused.
- **`parent`.** On Paper, a menu a plugin opened
  (`AbstractContainerMenu.checkReachable == false`) is refused. That covers
  `/invsee`, remote, virtual and read-only viewers.
- **`permit`** (Q-SA6). Paper calls the cancellable
  `UnifiedShulkerAccessEvent` with copies of the planned change before
  anything is written. The engine then checks the live state again and
  answers `DENIED` or `STALE` when a listener cancelled, closed the menu or
  changed anything. No Bukkit click or drag event is synthesized.

Publication is unchanged: plain references without callbacks, then
`setChanged` after the commit point. A listener that changes a written
slot from inside the notification (for example a comparator's
`BlockPhysicsEvent`) causes a `FAULT` read-back. The engine never
restores.

### 25.3 Qualification and failure

`PaperShulkerAccess.incompatibility()` attaches only on brand `papermc:paper`,
Minecraft `26.3`, builds **273**, **277** and **278** (277 since 2026-12-22,
[record](../qa/sa4.md#build-277-qualification-2026-12-22); 278 since 2026-12-28,
[record](../qa/sa4.md#build-278-qualification-2026-12-28)); anything else, a
fork or a build between them included, is refused with the reason. Its own fields and the engine's storage primitives must
resolve (`ShulkerEngine.storageAvailable()`). Refusal is fail-closed:
- a warning is logged;
- `/unified validate` shows `[FAIL] Provider shulker_access` with the reason while the provider is on;
- the capability is not offered;
- every other provider, Shulker Preview and Shulker Summary keep working;
- the plugin keeps running.

The provider is off by default (`providers.shulker_access`). The
independent permission `unified.shulker_access` has default `false`, and
operator status does not grant it. Qualifying another build follows
[SA4 qualification](../qa/sa4.md#qualifying-another-paper-build).

## 26. SC9.4: Unified Server NeoForge adapter (2026-12-24)

`:server:neoforge` runs the companion on a NeoForge dedicated server. It is an
adapter only: configuration, live changes, `/unified`, permissions, limits,
providers, Shulker Access and the update check are the Fabric companion's own
code, moved to `:server:common`.

### 26.1 Shape

| Piece | Where |
| --- | --- |
| Life of the companion, live configuration, update check | `unified.server.common.CompanionHost` |
| What the companion asks of its loader | `CompanionHost.Loader` |
| `/unified` commands and diagnostics | `unified.server.common.AdminCommands`, `HostDiagnostics` |
| Fabric adapter | `unified.server.UnifiedServerFabric` |
| NeoForge adapter | `unified.server.neoforge.UnifiedServerNeoForge` |

There is one Shulker Access engine and one planner for every platform. The
safety gates are unchanged, direct Shulker dropping stays disabled, and
unsupported storage stays unsupported. The menu Mixins of `:mods:server` name
no loader; the NeoForge JAR carries the same classes.

### 26.2 Differences on NeoForge

- **Dedicated servers only.** NeoForge lets one mod register a payload once per
  process. In a client process Unified Client owns `unified:companion` and hosts
  the integrated server itself, so Unified Server is inert there. This is a
  reversible default; Q-MDA20 / Q-R7 stay **[Open]**.
- **The channel stays announced while the companion is disabled.** NeoForge
  collects payloads once, before the server starts. Frames are then dropped, and
  a client continues without a companion.
- **Any client may join.** The payload is optional.
- **Permissions** are NeoForge `PermissionAPI` nodes with the Fabric names
  (`unified:admin`, `unified:admin.config`, `unified:shulker_access`). Without a
  permissions mod the operator level decides, as on Fabric.
- **Command permissions on Minecraft 26.4.** Its command tree refuses predicates
  that are not its own type. NeoForge 26.4.1 offers a type for any check, so
  nothing changes there. NeoForge 26.4.0 offers none: there the operator level
  alone decides who may use `/unified`, whatever a permissions mod says. Typed
  administration and Shulker Access still ask the permissions mod
  (`EraCommandPermissions` in `targets/mc26_*/server/neoforge-java`).

### 26.3 Universal JAR

`unified-server-<version>.jar` also carries the NeoForge classes, its descriptor
and a jar-in-jar list over the same nested libraries.
`neoforge.minecraft` in the platform list is still empty. A dedicated run now
exists for 26.3 (§26.4); filling the list is a support decision.

### 26.4 Validation (2026-12-24, laptop)

| Check | Result |
| --- | --- |
| Unit tests of `:mods:server` and `:server:common` | PASS |
| Server game tests on Fabric after the move (26.3) | PASS, 52 of 52 |
| The same server game-test classes on NeoForge 26.3.0.119 | PASS, 52 of 52 |
| `collectJars`, `verifyDist`, `verifyDistNegative` (87 scenarios, U11–U11d for NeoForge) | PASS |
| Server game tests on 26.4.1, 26.4, 26.2, 26.1.2, 26.1.1 and 26.1, NeoForge and Fabric | PASS, 52 of 52 each, 26.4.x after the correction below |
| Unified Client after the shared code moved: packaged Fabric and NeoForge 26.3 starts | PASS |
| `AT3-INTEGRATED-COMPANION`, `AT3-INTEGRATED-HOST`, `SA2-FABRIC`, `SA3-STORAGE` on Fabric 26.3 | PASS |
| After the 26.4 correction: `AT3-FABRIC-TCP`, `AT3-INTEGRATED-HOST` and `R4S1-FABRIC` with the universal JAR `51a30ea3daec2b27596cfe93ff495e0550cb03fce2c1d6ea9170ca6d0e049ddd` | PASS. `AT3-FABRIC-TCP` first failed with `BUSY` while builds ran beside it and passed alone |
| Real Fabric 26.3 dedicated server, one client over TCP: `AT3-FABRIC-TCP`, `CA-TCP`, `AT3-FABRIC-NO-COMPANION` | PASS |
| `R4S1-FABRIC`: the universal JAR (SHA-256 `747a4f921b31815889d54f58639df9b27756bc335f399c745adb6987d51602aa`) on a real Fabric 26.3 server | PASS |
| `SA3-TCP` | **Deferred**: needs three JVMs; this laptop session allowed two |
| Official NeoForge 26.3.0.119 server install with the universal JAR | **Partial**: NeoForge finds Unified Server and its three nested libraries, then stops at the EULA gate before it starts any mod |
| `AT3-NEOFORGE-TCP` (2026-12-25): the universal JAR `51a30ea3daec2b27596cfe93ff495e0550cb03fce2c1d6ea9170ca6d0e049ddd` on a real NeoForge 26.3.0.119 server, one Fabric client over loopback TCP | PASS. The scenario of `AT3-FABRIC-TCP`: providers, limits, live configuration, `/unified`, operator levels, reconnection and a real restart |

The first NeoForge run failed 20 tests: NeoForge's game-test server does not
report itself as dedicated, so the companion applied the integrated-server
policy. Fabric's test module overrides that answer; the NeoForge test mod now
does the same. No product code changed for it.

The first 26.4.1 run could not start: the command tree rejected the permission
predicate. Building the adapter had not shown it; the command permissions above
are the correction. In that first run Fabric 26.4.1 also failed one test of 52
with `BUSY`, the per-tick time budget, while another game loaded the laptop. It
passed in two later runs.

NeoForge and Forge clients also negotiate with it over TCP
([record](../qa/r4-neoforge-client.md#4-neoforge-and-forge-clients-on-real-servers-2026-12-25)).

Still open for NeoForge: a dedicated start on the other versions, a permissions
mod and a Shulker Access transfer on a dedicated server (`SA3-TCP` needs three
JVMs).

## 27. Unified Server Forge adapter (2026-12-25)

`server/forge` runs the companion on a Forge dedicated server. Like §26 it is an
adapter only; `unified.server.common` decides everything, so the engine, the
safety gates, the configuration and `/unified` are the same code.

### 27.1 Shape

- `server/forge` is its own Gradle build, like `client/forge`, so ForgeGradle
  never shares a class path with Loom. It packs what the main build compiled: the
  two menu Mixins of `:mods:server`, which name no loader, and, nested, the
  libraries and the companion core. Until 2026-12-29 those were unpacked; with
  Unified Client installed too, Forge then refused to start, because two mods held
  the same packages (`settings.sh start forge with-server` is the check).
- The JAR is separate: `unified-server-<version>-forge.jar` in `dist/forge/`.
  Forge reads another descriptor (`META-INF/mods.toml`), needs a `pack.mcmeta` and
  takes Mixin configurations from the manifest, which in the universal JAR is
  Loom's. Adding Forge to the universal JAR was not tried.

### 27.2 Differences on Forge

- As on NeoForge (§26.2): dedicated servers only, the channel stays announced
  while the companion is disabled, any client may join, and permissions are
  Forge `PermissionAPI` nodes with the same names.
- **Command permissions on Minecraft 26.4 and 26.4.1.** Forge offers no
  permission type of its own for the command tree. There the operator level alone
  decides who may use `/unified`, whatever a permissions mod says. Typed
  administration and Shulker Access still ask the permissions mod.
- **Announcing the channel.** Forge announces its channels to Forge clients only.
  Unified Client speaks only after the announcement, so the adapter announces
  `unified:companion` to every other client when the player joins. The first real
  run showed this; the server game tests cannot.
- `displayTest = "IGNORE_SERVER_VERSION"`: a player without the mod sees a
  compatible server in the list.

### 27.3 Validation (2026-12-25, laptop)

Forge's own game-test server ran the shared server game-test classes beside the
unmodified production JAR, one server at a time:

| Minecraft | Forge | Server game tests | Server JAR SHA-256 |
| --- | --- | --- | --- |
| 26.4.1 | 68.0.2 | PASS, 52 of 52 | `6499a4ba8dd813ca256d28363bb6c78d42853e283aa6cfe1ae25fff7c20bcfa9` |
| 26.4 | 67.0.8 | PASS, 52 of 52 | `6c2163d312987651a2fb7bf1f19181f80a3d9d44e9d03bec1b1ccc78c738c2ab` |
| 26.3 | 66.1.13 | PASS, 52 of 52 | `7de83d9ce63c8d72dbd7d7b4fb7f0d9ca5e17e62d47be0c728b53e388fe48585` |
| 26.2 | 65.1.10 | PASS, 52 of 52 | `68abb28e3b18013fe64cc268f673de8c79fa04694b00c50548f904b0980cba49` |
| 26.1.2 | 64.1.8 | PASS, 52 of 52 | `ac6b730754aedcb23a2e059e5e69b98ff6453114f29d4ad71e2fbd37611d9639` |
| 26.1.1 | 63.0.2 | PASS, 52 of 52 | `6b904ee92c0d906ae534a38a43d61c3f49715ab38df3794a3be093c1286d3659` |
| 26.1 | 62.0.9 | PASS, 52 of 52 | `3f871b2dcb1f2f138105e1e51292e73b7d6175e59989ab68b4f6de9b54b8211a` |

`collectJars` and `verifyDist` pass on all seven versions; `verifyDistNegative`
passes on 26.3 (101 scenarios, F1–F14 for Forge).

**Real dedicated server, 26.3 (`AT3-FORGE-TCP`): PASS.** The scenario of
`AT3-FABRIC-TCP` on an official Forge 66.1.13 server, one Fabric client over
loopback TCP: providers, limits, live configuration, `/unified`, operator levels,
reconnection and a real restart. It first failed because of the announcement
above. Server JAR
`7de83d9ce63c8d72dbd7d7b4fb7f0d9ca5e17e62d47be0c728b53e388fe48585`.

NeoForge and Forge clients also negotiate with it over TCP
([record](../qa/r4-neoforge-client.md#4-neoforge-and-forge-clients-on-real-servers-2026-12-25)).

**Not covered:** a dedicated start on the other versions, a permissions mod and a
Shulker Access transfer on a dedicated server.
