# Changelog: Unified Server Paper

All notable changes to Unified Server Paper, the optional Paper plugin that
lets Unified: QoL show server-backed information, are documented in this
file. Tags, when released, use `server-paper/v<version>`.

The format is based on [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).
Versions follow the Minecraft-aligned, SemVer-compatible scheme described in
the [versioning policy](../../docs/development/versioning.md). No version has been
released yet.

## [Unreleased]

### Added

- A build for Minecraft 1.21.11 (Java 21), for Paper build 133.
  Shulker Access is refused there. 1.21.11 has no universal JAR: use the `-paper` one.
- A build for Minecraft 1.21.10 (Java 21), for Paper build 130. Tested on a real server.
  Shulker Access is refused there.
- Builds for Minecraft 1.21.8, 1.21.7 and 1.21.6 (Java 21), for Paper builds 60, 32 and 48. The same limits
  apply. 1.21.8 is tested on a real server; 1.21.7 and 1.21.6 are not yet. There is none for 1.21.9, which has only ALPHA builds of Paper.
- A build for Minecraft 1.21.4 (Java 21), for Paper build 232. Tested on a real server. The same limits apply. There is none for 1.21.5,
  which has only ALPHA builds of Paper.
- Builds for Minecraft 1.21.3, 1.21.1 and 1.21 (Java 21), for Paper builds 83, 133 and 130. The same limits
  apply. 1.21.1 is tested on a real server; 1.21.3 and 1.21 are not yet. Paper's API has no trial spawner timer there, so the companion does not offer that information,
  the start-up line does not name it, `/unified validate` says so, and clients show what they show without a companion. Everything else is offered; on 1.21 a brewing
  stand's total time is unknown. There is none for 1.21.2, which has no stable Paper build.
- Builds for Minecraft 26.2 and 26.1.2, each with its own version. The universal JAR also loads on both.
  Shulker Access stays refused on both.
- `updates.check` (default `false`, live): the server checks at most once a day whether a newer Unified Server exists
  for its exact Minecraft release, and writes the result to its log and `/unified status`. Nothing is downloaded.
  Development builds cannot verify releases yet and say so (UPD2).
- Shulker Access is also qualified for Paper 26.3 build **278**
  ([qualification](../../docs/qa/sa4.md#build-278-qualification-2026-12-28)).
- Shulker Access is also qualified for Paper 26.3 build **277**, the recommended build; build 273 stays qualified.
  Every other build, 276 included, is still refused
  ([qualification](../../docs/qa/sa4.md#build-277-qualification-2026-12-22)).
- Shulker Access has its own time budget per server tick, `limits.shulker_access_tick_micros` (default **1500 µs**,
  50–5000, live; PO decision 2026-12-20, SA4.1). About two typical Shulker Access requests fit in one tick, so two
  players' gestures no longer alternate ticks. `limits.max_tick_micros` (default 500 µs) now governs every other
  request (Target Info queries, administration) and no longer covers Shulker Access. An existing configuration file
  has no such key and gets 1500. An explicit value is kept. The per-tick request count and per-player limits are
  unchanged. Both budgets are checked before a request starts and never cut one short.
- Shulker Access (SA4), **off by default**, on Paper 26.3 build 273 (and 277 and 278, above) only.
  - With `providers.shulker_access` on and the new permission `unified.shulker_access` (default `false`; operator status does not grant it), Unified Client players can move items into and out of Shulker Boxes in their own inventory and in chests, trapped chests, double chests, barrels and Ender Chests they opened themselves. This is the same engine, protocol (schema 2) and operations as Unified Server Fabric.
  - It uses an NMS adapter limited to Shulker Access (approved by the PO) and attaches only on the exact qualified build. On any other build or fork, it stays off with the reason in the log and in `/unified validate`, while every other provider keeps working.
  - Menus opened by plugins and plugin-owned inventories are refused.
  - The operations fire the new cancellable `UnifiedShulkerAccessEvent`, never `InventoryClickEvent` or `InventoryDragEvent`. A warning says so when the provider is turned on.
  - Installation and rollback: [SA4](../../docs/qa/sa4.md#installation-for-the-po).
  - `/unified player <name>` shows whether Shulker Access is available now, and if not, why: the provider, the
    runtime (an unqualified build is named), the live permission, the negotiated grant or a stopped session (SA4.1).
- Universal Unified Server JAR (R4-S1): `unified-server-<version>.jar` also runs as this plugin on Paper 26.3. Its
  library loader verifies the nested protocol library against an embedded SHA-256 and length manifest, caches it in
  `plugins/UnifiedServer/libraries/` (reused when intact, replaced atomically when corrupt) and refuses to load on any
  integrity problem or on a Paper release the artifact was not validated on. This JAR
  (now distributed as `unified-server-<version>-paper.jar`) stays available as a development fallback; install one of the two, not both. Same
  plugin name, configuration (`plugins/UnifiedServer/config.json`), permissions and Protocol V1: no migration.
- Protocol V1 extensions (SC9.2): live `OFFER_CHANGED`, `SCHEMAS` and typed administration (`ADMIN_REQUEST` /
  `ADMIN_RESULT`) with the `unified.admin` and `unified.admin.config` permissions checked on every request, through the
  same live configuration, audit and limits as the Fabric companion. Older clients see no difference.
- Entity timers (TI-E1): `unified:entity_timers` through the Paper API only; no armadillo scute timer. New live key
  `providers.entity_timers`, on by default; `/unified config` now lists twelve keys.
- Block progress (TI-B1): `unified:block_progress` through the Paper API only. Paper has no furnace total burn time
  (sent as unknown) and no comparator output (answered as unavailable since TI-E1; earlier as denied). New live key `providers.block_progress`, on by
  default; `/unified config` now lists eleven keys.
- Entity owners (TI-O1): `unified:entity_owner` through the Paper API only (`getOwnerUniqueId`, names from online
  players and `PlayerProfile.completeFromCache`; no profile request, no player file, no NMS). New live keys
  `providers.entity_owner` and `providers.entity_owner_names`, both on by default; `/unified config` now lists ten keys.
- Live configuration (SC9.1): `/unified config` lists the eight keys with their revision, `/unified config get <key>`
  shows one, `/unified config set <key> <value>` changes one while the server runs and `/unified reload` applies a
  hand-edited `plugins/UnifiedServer/config.json`. Values are validated strictly (nothing is clamped); the file is written
  atomically, the previous one kept as `config.json.bak`, and unknown keys, order and number text are kept. A
  change that cannot be saved or applied is rolled back. Each applied change writes one audit line to the server log.
  Changing needs the new permission `unified.admin.config`, which **no one has by default** (not even operators); grant
  it with a permission plugin. The console always may. Reading keeps `unified.admin` (`op`).
  - A provider turned off is answered "unsupported" from the next query; a newly enabled provider, and a companion
    enabled live, reach players who join (or reconnect) afterwards.
  - Turning `enabled` off ends every session and unregisters the plugin channels, without a restart. Paper announces
    channels to a player only on join, so after turning it on, players already connected reconnect.
  - Lowered per-player limits apply to open sessions at once.
- `unified:shulker_summary` (SC8), **off by default:** set `providers.shulker_summary` to true in
  `plugins/UnifiedServer/config.json`. Read-only through the Paper API; a locked box, a box inside the main world's
  spawn protection (for non-operators), outside the world border or with pending loot is withheld; loot is never
  generated and boxes are never opened. Protection plugins (claims, regions) are not consulted: a start-up warning says
  so when it is on. `/unified status` and `/unified validate` report its state.

### Changed

- `/unified config` shows a long key's type and default on a second, indented line, so rows stay readable in chat.
- Remote administration (SC9.2 corrections): writing the configuration needs `unified.admin.config` together with `unified.admin` (the
  configuration permission alone grants nothing); a repeated request id is authorized again, so a revoked permission
  is refused instead of replaying remembered values (never applied twice); a live change of the advertised per-player
  limits now also tells declared clients to renegotiate.

- Grouped `/unified config` by section and shortened `config get`, `config set` and `reload` output for chat and
  console (SC9.1.1).

### Fixed

- If a configuration change could not be applied and restoring the previous file then failed as well, the backup
  (`.bak`) was overwritten with the rejected content. The backup now keeps the previous configuration (TR1.1).
- A baby zombie villager being cured no longer gets a false "Grows up in" timer beside its cure time: Bukkit calls zombies
  ageable, vanilla does not. Fabric was never affected (REV-009).
- The server console could not use `/unified config set` or `/unified reload` on a real server, although the console
  always may: Bukkit denies a `default: false` permission (`unified.admin.config`) to the console too. The console is
  now recognized directly. Found by the AT3.1 dedicated acceptance run.
- **Answers to clients that register the channel late** (SC8.1, BUG-SC8-01). A reply to a player who had not yet
  registered `unified:companion` was silently dropped by Paper, so such a player had a session but never received
  WELCOME and no query ever arrived. The reply is now held (one per player) and sent when Paper reports the player's
  channel registration.

### Known issues

- Not yet validated with a real Fabric client over a real network: the
  `Paper` and `PaperNoQol` runtime scenarios, the in-server benchmark and
  the manual cases SC4-01 to SC4-06 are pending (blocked until a person
  accepts the Minecraft EULA in the isolated test directory). Unit-tested,
  verified against Paper's bytecode and benchmarked offline only.

### Added

- First version of the optional server companion for Paper 26.3 servers:
  an ordinary Paper plugin (`plugins/` folder), no Fabric needed on the
  server. Players without Unified: QoL are never contacted and play as
  usual.
- Answers the same question as Unified Server Fabric, with the same
  protocol: the exact remaining cooldown of a Trial Spawner (normal or
  ominous) the player is looking at, within reach, in a loaded chunk.
  Read-only; no world or player data is written or stored.
- `plugins/UnifiedServer/config.json`, with the same keys and limits as
  Unified Server Fabric: turn the companion or the provider off, tune the
  per-player rate (default 4/s, burst 8), the global per-tick limit (64)
  and the time budget (0.5 ms per tick). Invalid values fall back to safe
  defaults with a warning.
- Same flood protection as Unified Server Fabric: one "busy" or
  "malformed" reply, then the player's messages are ignored unread until
  the time they were told to wait; handshakes at most once per second.
- Manual QA and the real-network test are pending (SC4-01 to SC4-05).
- Read-only administration commands, usable from the console:
  `/unified help`, `status` (version, platform, protocol, channel,
  capabilities, sessions, limits), `validate` (local PASS/WARN/FAIL checks;
  never claims a client connection works), `stats` (existing counters) and
  `player <name>` (whether that player has a negotiated session). They need
  the permission `unified.admin` (operators by default).
  `/unifiedserver:unified` works when another plugin owns `/unified`.
  Available even when the plugin's companion is disabled. Manual QA pending
  (SC7-01, SC7-02, SC7-04).
- One start-up log line with the version, enabled state, protocol, channel
  and capabilities, and one with the registered command labels.
