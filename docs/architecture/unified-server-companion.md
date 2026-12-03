# Architecture: optional Unified server companion

Status (2026-12-03): the direction is **[Approved 2026-12-03]** by the PO's
decisions Q-SC1 to Q-SC12
([discovery §18](../discovery/unified-server-companion.md#18-open-product-owner-decisions)):
optional server components, a shared plain-Java protocol library, separate
Fabric and Paper adapters (Fabric first), no bundling into QoL, JSON server
configuration. **SC1 is implemented:** `:libs:protocol` exists and the wire
contract is [protocol V1](../specifications/unified-server-protocol-v1.md).
**SC2 is implemented (2026-12-03):** `:mods:server` (Unified Server Fabric)
and QoL's client half, with one provider, the exact trial spawner cooldown
([§8](#8-sc2-implementation-fabric-2026-12-03)). The Paper plugin and later
providers remain **[Proposed]** detail for SC3–SC6. Evidence and
alternatives: [discovery](../discovery/unified-server-companion.md).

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

## 2. Module layout (`libs/protocol`, `mods/server` implemented; Paper [Proposed])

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
| `:plugins:paper` | `:libs:protocol` (shaded/relocated), `paper-api` 26.3 (`compileOnly`) | Fabric, Minecraft internals (unless a provider proves NMS necessary and the PO approves it) |
| `:mods:qol` | adds `:libs:protocol` (nested) | `:mods:server`, Paper |

Notes:

- There is no "server core" module. Logic that is genuinely identical
  across platforms (validation order, rate limiter, limits, revision
  comparison, provider ids, request identity, timed snapshots) lives in
  `:libs:protocol` as plain classes over primitives; live-world checks are
  the adapter's `TargetChecks`. Data extraction is per platform: Fabric reads Minecraft
  fields, Paper reads the Bukkit API. A wrapper layer over both would add
  abstraction without removing code.
- `:plugins:paper` uses the Paper Maven repository and `paper-api` as a
  `compileOnly` dependency, never bundled in the plugin (Q-SC12, approved).
  It is a plain Java project: no Loom, no paperweight unless NMS is approved.
- The protocol library is the approved second shared library besides
  `unified_settings` (Q-SC2). It is a plain JAR, not a mod: Loom nests it
  into QoL and the Fabric companion (Fabric Loader loads nested plain
  libraries), and the Paper plugin shades it. It is never installed on its
  own and is not in `dist/`.

## 3. Runtime boundaries

| Environment | Client | Server side |
| --- | --- | --- |
| Singleplayer | QoL + protocol client | `:mods:server` loaded in the same process only if the player installed it (not bundled, Q-SC4); talks over the normal integrated `Connection`; same budgets as dedicated servers (Q-SC10) |
| LAN host | Same as singleplayer | Same; LAN guests are ordinary remote players |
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

### Paper plugin lifecycle

- `onEnable`: register incoming and outgoing channel `unified:companion`
  with the `Messenger`, register a `PlayerQuitEvent` listener.
- `onDisable` (shutdown or reload): unregister channels, drop all sessions.
  Clients see no `WELCOME`/`RESULT` any more and time out to client-only.
- `onPluginMessageReceived`: if not on the main thread (Unverified, SC4),
  hop with the scheduler before touching the world.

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

- `libs/settings` is client-only today (`environment: "client"`, depends on
  `fabric-screen-api-v1` and imports `net.minecraft.client.*`), so a
  dedicated server must not load it.
- JSON on both platforms (Q-SC11): Fabric `config/unified-server.json`,
  Paper `plugins/<plugin>/config.json` [Proposed paths]. Read once at start,
  rewritten only to add missing defaults. The JSON parser is part of SC2's
  design (Minecraft's bundled Gson on Fabric and Paper; no new library).
- Keys and defaults (conservative):

| Key | Default | Meaning |
| --- | --- | --- |
| `enabled` | `true` | SC2. `false`: the companion registers nothing |
| `providers.trial_spawner_cooldown` | `true` | Public state (SC2) |
| `providers.tame_owner` | `true` (Q-SC6) | Identity |
| `providers.owner_name` | `true` (Q-SC6) | Identity; server-local profile cache only |
| `providers.timers.*` | `false` | Later providers |
| `providers.containers.*` | absent | Not implemented (Q-SC7) |
| `limits.requests_per_second` | `4` | Per player (1–20), burst 8 (1–64) |
| `limits.requests_per_tick` | `64` | Global |
| `limits.max_tick_micros` | `500` | Companion time budget per tick |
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
- `dist/`: unchanged by SC1 and SC2. `collectJars` still collects only QoL
  and Optimizations; Unified Server Fabric's JAR is built in
  `mods/server/build/libs/` and uploaded by CI. Adding it to `dist/` (for
  example in a separate `dist/server/` folder, so client and server JARs are
  not mixed) is a future change that needs PO approval.
- CI: `protocol.yml` since SC1; `server.yml` since SC2 (build, unit tests and
  headless server game tests); `qol.yml` also watches `libs/protocol/**`.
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
| Paper plugin disable or reload | Channels unregistered; clients time out to client-only; on re-enable, clients `HELLO` again only on the next join |
| Overload | `BUSY` with retry hint, or silent drop; never extra tick time |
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
  `ServerConfig`, `CompanionServer` (sessions, HELLO throttle, counters),
  `FabricTargetChecks` (live-world checks), `TrialSpawnerProvider`,
  `RateLimitedLog`, and the accessor Mixin.
- Validation per query (protocol §6, order fixed by `QueryPipeline`):
  negotiated session and capability → per-player token bucket → global
  per-tick request and time budgets (else `BUSY`) → dimension equals the
  player's → chunk already loaded (`getChunkNow`, never loads) → within the
  player's block interaction range + 1 block → the block at the position
  is the claimed `minecraft:trial_spawner` → provider enabled → read →
  bounded encode → reply. No scans, watchers or writes.

### 8.2 Singleplayer and the shared library

- Not bundled into QoL (Q-SC4): a player who wants exact cooldowns in
  singleplayer installs Unified Server Fabric in the same profile. Both mods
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
