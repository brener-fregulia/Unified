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

- `unified:shulker_summary` (SC8), **off by default:** set `providers.shulker_summary` to true in
  `plugins/UnifiedServer/config.json`. Read-only through the Paper API; a locked box, a box inside the main world's
  spawn protection (for non-operators), outside the world border or with pending loot is withheld; loot is never
  generated and boxes are never opened. Protection plugins (claims, regions) are not consulted: a start-up warning says
  so when it is on. `/unified status` and `/unified validate` report its state.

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
