# Unified configuration: persistence audit and portability contract

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-01. The audit (§2) records what the code does today
(**Verified** from source). The contract (§3) and the export format (§4) are
**[Proposed]**. **Import and export are not implemented**: no UI, command or
file format exists yet.

## 1. Scope

Three independently owned files, one per owner. They stay separate; no
module's settings move into a common file.

| File (under the game's `config/`) | Owner | Writer |
| --- | --- | --- |
| `qol_unified/config.json` | Unified: QoL | `ConfigurationService` (`mods/qol/.../core/config`) |
| `unified_optimizations/config.json` | Unified: Optimizations | `OptimizationsConfig` (`mods/optimizations/.../core`) |
| `unified_settings/config.json` | Unified Settings (library) | `WorkspacePreferences` (`libs/settings/.../config`) |

## 2. Audit (Verified 2026-12-01)

| | QoL | Optimizations | Unified Settings |
| --- | --- | --- | --- |
| Schema version | `schemaVersion` 1 (migration framework, `Migrations`) | `schemaVersion` 1 | `schemaVersion` 1 |
| Content | `features.<id>.enabled` and `features.<id>.settings.<key>` | `features.<id>.enabled` | `opening_behavior`, `last_module`, `last_feature`, `experimental_features_enabled` (since library 1.3.0) |
| Identifiers | Stable feature ids (`food_hud`, `inventory_tabs`, …) and setting keys | Stable feature ids (`fast_quit`, `fast_ip_ping`) | Module ids (Fabric mod ids) and feature ids |
| Defaults | Not stored. Only explicit choices and changed values are written | Not stored. Only switches the player changed are written | Missing key → default; `experimental_features_enabled` is true only for the JSON boolean `true` |
| Explicit OFF vs. unspecified | Different: an absent `enabled` follows the feature default and the conflict default (CMP-2); a stored `false` is kept | Different: absent → feature default (FastQuit ON since 2026-11-30); stored `false` kept | Not applicable (no per-feature values) |
| Unknown fields | Kept: the parsed document stays in memory and survives a save; invalid values stay until the player changes that setting | Kept | Kept |
| Atomic save | Temporary file in the same directory, then atomic move (plain move where atomic moves are unsupported) | Same | Same |
| Newer schema | Read where possible, never written (read-only, `NEWER_VERSION`) | Read, never written (`NEWER`) | Read, never written (`NEWER`) |
| Older schema | Migrated in memory after a timestamped `backups/` copy; written on next save; no backup → read-only | Not needed yet (one version) | Not needed yet (one version) |
| Corrupt file | Timestamped copy in `qol_unified/backups/`, defaults in use; no backup → read-only | Defaults in use; moved to `config.json.invalid` before the next save | Defaults in use; moved to `config.json.invalid` before the next write |
| Paths, secrets, world data | None: no absolute paths, account data, tokens, server addresses or world names | None | None (`last_module` / `last_feature` are ids, not paths) |
| Platform-specific values | None found. Key bindings live in Minecraft's own `options.txt`, not here | None | None |

Notes:

- Every file is UTF-8 JSON with stable ids, so all three are portable between
  Windows 11 and Linux/CachyOS as they are today.
- Nothing is written into world save directories (vanilla-world
  compatibility contract).
- The experimental gate (§23 of
  [unified-settings-integration.md](unified-settings-integration.md)) added
  one key to the library's file; no module schema changed, and no schema
  version moved.

## 3. Shared contract for module configuration [Proposed]

Each Unified module keeps its own file and service. A new module (e.g.
Unified: Graphics) follows the same rules, which the three existing files
already meet:

1. **Own file:** `config/<mod id>/config.json`, written only by its owner.
2. **`schemaVersion`** integer at the top level; a file from a newer schema is
   never written.
3. **Stable ids** for features, settings and values; translated text is never
   stored.
4. **Explicit choices only:** defaults are not written, so a later default
   change reaches players who never chose.
5. **Unknown fields kept** on every save.
6. **Atomic writes** in the same directory.
7. **No machine-specific data:** no absolute paths, user names, tokens,
   passwords, server addresses or world names. If a future setting needs a
   path, it stores one relative to the game directory and is marked
   non-portable.
8. **Never inside a world directory.**

No existing service is refactored to standardize its code (task brief
2026-12-01).

## 4. Future export bundle [Proposed]

**Recommendation: a ZIP archive with a manifest** (`.unified.zip`), holding the
owners' files byte for byte:

```text
manifest.json
qol_unified/config.json
unified_optimizations/config.json
unified_settings/config.json
```

```json
{
  "format": "unified-config-bundle",
  "formatVersion": 1,
  "created": "2026-12-01T12:00:00Z",
  "minecraft": "26.3",
  "modules": {
    "qol_unified": {"version": "26.3.0-alpha.1", "schemaVersion": 1, "file": "qol_unified/config.json"},
    "unified_optimizations": {"version": "26.3.0-alpha.1", "schemaVersion": 1, "file": "unified_optimizations/config.json"},
    "unified_settings": {"version": "1.3.0", "schemaVersion": 1, "file": "unified_settings/config.json"}
  }
}
```

Why ZIP and manifest: one file to move between profiles, launchers and
operating systems; the manifest lets import check every module before
touching anything; Java reads ZIPs without a new dependency. A plain directory
of JSON files is simpler but easy to copy partially and has nowhere to say
what it contains. A single merged JSON would mix owners.

Import rules (for the future implementation):

- Validate the whole bundle first (manifest, each file parses, each
  `schemaVersion`), then apply.
- Each module imports only its own file, through its own service.
- A module that is not installed is skipped and reported; its file is not
  written.
- A file with a newer `schemaVersion` than the installed module supports is
  refused for that module; the current file is never overwritten.
- An older schema goes through the module's normal migration.
- The current file is backed up before it is replaced.
- Unknown fields in the imported file are kept.
- Export never includes backups, `.invalid` files, logs, key bindings,
  accounts or world data.

## 5. Open questions

- **Q-CP1 [Open]:** ZIP with a manifest (recommended) or a plain folder?
- **Q-CP2 [Open]:** Should export include Minecraft key bindings for Unified
  keys (they live in `options.txt`, owned by Minecraft)?
- **Q-CP3 [Open]:** Where does import/export live: Unified Settings Home or a
  command?
