# Changelog: Unified Server Fabric

All notable changes to Unified Server Fabric, the optional server companion
for Unified: QoL, are documented in this file. Tags, when released, use
`server-fabric/v<version>`.

The format is based on [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).
Versions follow the Minecraft-aligned, SemVer-compatible scheme described in
the [versioning policy](../../docs/development/versioning.md). No version has been
released yet.

## [Unreleased]

### Known limitations

- **Shulker Access on Fabric servers before Minecraft 26.1** refused every storage. The correction below is not tested on a dedicated
  server yet (BL-SA1).

### Added

- Unified Server for NeoForge dedicated servers, in the same `unified-server-<version>.jar`: the same configuration,
  commands, permissions, limits and providers. Tested on a real dedicated server on 26.3 only. In a client's own process it
  does nothing, because Unified Client already serves singleplayer and LAN worlds.
- Unified Server for Forge dedicated servers, in a separate file (`unified-server-<version>-forge.jar`): the same
  configuration, commands, permissions, limits and providers. Tested on a real dedicated server on 26.3 only. On Minecraft
  26.4 and 26.4.1 the operator level alone decides who may use `/unified`; Shulker Access still asks a permissions mod.
- Builds for Minecraft 1.21.11 to 1.21 (Java 21), one file per loader; none for Forge on 1.21.2, which Forge has no
  release for. Tested on real dedicated Fabric servers of 1.21.1, 1.21.4, 1.21.8, 1.21.10 and 1.21.11, not yet on NeoForge or
  Forge ones. Before 1.21.11 permissions follow the operator level only on Fabric.
- Builds for Minecraft 26.4.1, 26.2, 26.1.2, 26.1.1 and 26.1. Each build now starts only on the exact Minecraft version
  in its file name. Tested on real dedicated Fabric servers of 26.4.1, 26.2 and 26.1.2, not yet of 26.1.1 and 26.1. On 26.1 and 26.1.1 permissions follow the
  operator level only: their Fabric API has no permission module.
- `updates.check` (default `false`, live): the dedicated server checks at most once a day whether a newer Unified
  Server exists for its exact Minecraft release, and writes the result to its log and `/unified status`. Nothing is
  downloaded. Development builds cannot verify releases yet and say so (UPD2).
- Shulker Access has its own time budget per server tick, `limits.shulker_access_tick_micros` (default **1500 µs**,
  50–5000, live; PO decision 2026-12-20, SA4.1). About two typical Shulker Access requests fit in one tick, so two
  players' gestures no longer alternate ticks. `limits.max_tick_micros` (default 500 µs) now governs every other
  request (Target Info queries, administration) and no longer covers Shulker Access. An existing configuration file
  has no such key and gets 1500. An explicit value is kept. The per-tick request count and per-player limits are
  unchanged. Both budgets are checked before a request starts and never cut one short.

### Changed

- `/unified config` shows a long key's type and default on a second, indented line, so rows stay readable in chat.
- `/unified player <name>` reports whether Shulker Access is available now, with the first reason when it is not
  (provider, live permission, negotiation or a stopped session), in place of the negotiated grant alone (SA4.1).

### Fixed

- Shulker Access on installed Fabric servers before Minecraft 26.1 refused every storage (BL-SA1). Nothing was moved or lost.
- Forge: the game did not start with Unified Server and Unified Client both installed.
- NeoForge on Minecraft 1.21.x: the companion library inside the JAR was built with Fabric's internal names, so the
  packaged companion could not work. It now has NeoForge's, and the packaging check refuses such a library.
- On Fabric and Forge (Minecraft 1.21.9 and later) a companion request could be handled before a container click that
  arrived earlier, so Shulker Access could refuse it. Requests now keep the order in which they arrived.
- If a configuration change could not be applied and restoring the previous file then failed as well, the backup
  (`.bak`) was overwritten with the rejected content. The backup now keeps the previous configuration (TR1.1).
- The message shown when Shulker Access is enabled through `/unified config` no longer names Fabric, since the
  same key now also controls Unified Server Paper (SA4). Behaviour on Fabric is unchanged.
- Release per-session Shulker Access state when repeated malformed frames
  close a protocol session. This shared endpoint safeguard does not enable
  dedicated Shulker Access.

### Added

- Shulker Access single-item transfers (`unified:shulker_single_transfer`, Protocol V1 extension): a
  Unified client that declares it can move exactly one item between a Shulker Box's contents and the
  player's inventory (Mouse Tweaks' wheel). Same policy, permission, revisions, rate limits and
  conservation checks as every Shulker Access operation. Older clients never see it, and nothing
  changes for them.
- Shulker Access hotbar and offhand swaps (`unified:shulker_player_swap`) and the even left-drag split
  (`unified:shulker_spread`, Protocol V1 extensions): a Unified client that declares them can swap a
  box's cell with a hotbar slot or the offhand, and split its cursor over several cells and inventory
  slots in one atomic operation. Same policy, permission, revisions, rate limits and conservation
  checks as every Shulker Access operation; dropping from a box stays unavailable. Older clients never
  see them, and nothing changes for them.
- Dedicated Fabric Shulker Access is opt-in through `providers.shulker_access`
  and requires the independent `unified:shulker_access` permission. Undefined
  decisions fall back to operator level 2. Older peers and incompatible
  storage retain read-only behavior. See [qualification](../../docs/qa/sa3.md#controlled-publication).

- Universal Unified Server JAR (R4-S1): `unified-server-<version>.jar` carries this companion unchanged together with
  Unified Server Paper, so one file serves Fabric and Paper 26.3 (Fabric only on 26.4). This JAR
  (now distributed as `unified-server-<version>-fabric.jar`) stays available as a development fallback; install one of the two, not both. Same mod
  id, configuration file (`config/unified-server.json`) and Protocol V1: no migration.
- Protocol V1 extensions (SC9.2): `OFFER_CHANGED` tells declared sessions when the offered capabilities change live,
  so open clients renegotiate; `SCHEMAS` lets a client declare the extensions it uses; `ADMIN_REQUEST` /
  `ADMIN_RESULT` carry typed administration (version info for every Unified client; schema and diagnostics with
  `unified:admin`; `SET` and `RELOAD` with `unified:admin.config`), checked on every request and applied through the
  same validation, atomic write, rollback and audit as `/unified config set` (audit lines end `via protocol`).
  Revisions detect concurrent changes; repeated request ids replay their result; per-session rate limits apply. Never
  command text. Older clients see no difference. The integrated server answers version info only.
- Entity timers (TI-E1): `unified:entity_timers` answers growing up, breeding cooldown, love, zombie villager
  conversion (an upper bound), chicken egg, armadillo scute, villager restocks today and age lock for the mob a Unified
  client is looking at. Read-only. New live key `providers.entity_timers`, on by default. Also on the integrated server.
  A lit furnace that cannot smelt now sends its cooking progress as paused.
- Block progress (TI-B1): `unified:block_progress` answers furnace-family and brewing-stand progress and fuel,
  beehive occupants, comparator output and lectern page for the block a Unified client is looking at. Read-only, no
  items or book text. New live key `providers.block_progress`, on by default. Also on the integrated server.
- Entity owners (TI-O1): `unified:entity_owner` tells a Unified client who owns the tamed animal it is looking at (wolf,
  cat, parrot, nautilus, horse family). Names come only from players online on the server and its local user cache:
  never a web lookup, a player file or a chunk load. Two new live keys, both on by default:
  `providers.entity_owner` and `providers.entity_owner_names` (owner without a name). Also on the integrated server.
- Minecraft 26.4 development build (MV2.2) alongside 26.3, with the same Protocol V1, Trial Spawner Cooldown, Shulker
  Summary, `/unified` commands, configuration file, permissions and audit lines. The 26.3 build is unchanged.

- Live configuration (SC9.1): `/unified config` lists the eight keys with their revision, `/unified config get <key>`
  shows one, `/unified config set <key> <value>` changes one while the server runs and `/unified reload` applies a
  hand-edited `config/unified-server.json`. Values are validated strictly (nothing is clamped); the file is written
  atomically, the previous one kept as `unified-server.json.bak`, and unknown keys, order and number text are kept. A
  change that cannot be saved or applied is rolled back. Each applied change writes one audit line to the server log.
  Changing needs the new permission `unified:admin.config` (fallback: operator level 4); reading keeps `unified:admin`
  (level 3).
  - A provider turned off is answered "unsupported" from the next query; a newly enabled provider, and a companion
    enabled live, reach players who join (or reconnect) afterwards.
  - Turning `enabled` off ends every session and unregisters the channel, without a restart.
  - Lowered per-player limits apply to open sessions at once.
- `unified:shulker_summary` (SC8): a summary of a placed Shulker Box (item capacity, occupied slots, item count,
  first and predominant item; no inventory, components or NBT) for players within reach who may open the box by the
  server's own rules (its lock, spawn protection, world border). A box with pending loot is never read, so loot is
  never generated; boxes are never opened or modified. **Off by default:** set `providers.shulker_summary` to true in
  `config/unified-server.json`. Third-party protection mods are not checked: a start-up warning says so when it is on.
  On an integrated server the owner is always answered. `/unified status` and `/unified validate` report its state.

### Changed

- Remote administration (SC9.2 corrections): writing the configuration needs `unified:admin.config` together with `unified:admin` (the
  configuration permission alone grants nothing); a repeated request id is authorized again, so a revoked permission
  is refused instead of replaying remembered values (never applied twice); a live change of the advertised per-player
  limits now also tells declared clients to renegotiate.

- Grouped `/unified config` by section and shortened `config get`, `config set` and `reload` output for chat and
  console (SC9.1.1).

- The companion core (`unified_server_common`) is shared with Unified Client, which now answers its own integrated
  server; with both installed, Fabric Loader keeps one copy and Unified Server Fabric serves the world.
- No Mixin any more: the trial spawner cooldown is read through public Minecraft code. `/unified validate` reports
  "Companion core" instead of the former accessor check.

### Known issues

- Not yet validated over a real network connection: the dedicated-server
  runtime test and the manual cases SC2-01 to SC2-08 and SC3-01 to SC3-03
  are pending (the real-network ones need a person to accept the Minecraft
  EULA in the test directory). Tested on a headless game-test server and
  over the in-memory singleplayer connection.

### Added

- First version of the optional server companion for Fabric dedicated
  servers and singleplayer (install it in the same profile; it is not
  bundled into QoL). Players without Unified: QoL are never contacted.
- Answers one question for Unified: QoL's Target Info: the exact remaining
  cooldown of a Trial Spawner the player is looking at, within reach, in a
  loaded chunk. Read-only; no world data is written or stored.
- `config/unified-server.json`: turn the companion or the provider off, and
  tune per-player rate (default 4/s, burst 8), global per-tick limit (64)
  and time budget (0.5 ms per tick). Invalid values fall back to safe
  defaults with a warning.
- Manual QA is pending (SC2-01 to SC2-08).
- The server JAR is collected in `dist/server/` by the root build, apart
  from the client mods.
- Read-only administration commands, usable from the console:
  `/unified help`, `status` (version, platform, protocol, channel,
  capabilities, sessions, limits), `validate` (local PASS/WARN/FAIL checks;
  never claims a client connection works), `stats` (existing counters) and
  `player <name>` (whether that player has a negotiated session). They need
  the permission `unified:admin`, or operator level 3 without a permission
  mod. `/unified_server:unified` works when another mod owns `/unified`.
  Available even when the companion is disabled. Manual QA pending (SC7-03).
- One start-up log line with the version, enabled state, protocol, channel
  and capabilities.

### Changed

- Now declares Fabric API's command and permission modules as
  dependencies (both are part of Fabric API, already required).
- Floods of requests or malformed messages are cheaper: a client that
  sends too much gets one "busy" or "malformed" reply and its further
  messages are ignored, unread, until the time it was told to wait (a
  quarter of a second after a malformed one). Messages from players who
  never connected to the companion are ignored from their first byte, and
  repeated handshakes are answered once per second. Normal players are not
  affected and no one is disconnected.
- Decoding and replying now count towards the 0.5 ms per-tick budget, not
  only answering.
- The companion's protocol handling and configuration checks now live in
  the shared protocol library, so Unified Server Paper behaves the same;
  no change in behavior, limits or the `config/unified-server.json` keys.

### Fixed

- A message handled after a player disconnected could leave a session in
  memory until the server stopped; such messages are now ignored.
- With `diagnostics.log_rejections` on, a client could make the server log
  one line per rejected request; at most one line per second is written now.
- Replies allocated a 4 KiB buffer each; the buffer now grows from 64 bytes
  as needed (wire bytes unchanged).
