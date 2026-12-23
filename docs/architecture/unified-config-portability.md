# Unified configuration: persistence audit and compatibility contract

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Written 2026-12-01; audit refreshed and compatibility contract written
2026-12-12 (MV1). The audit (§2) records what the code does
(**Verified** from source). The compatibility contract (§3) restates the
**MV1 addendum [Approved 2026-12-12]** ([roadmap](../../ROADMAP.md)) as
testable rules; rules the addendum does not state are marked
**[Proposed]**. **Import and export** are implemented since 2026-12-23:
[configuration bundle V1](../specifications/unified-config-bundle-v1.md)
replaces the proposal in §4.

## 1. Scope

Three client files, one per owner, all written by the one Unified Client
JAR since R1. They stay separate; no owner's settings move into a common
file. The directory names predate R1 and are kept, because changing a path
would lose every player's settings.

| File (under the game's `config/`) | Owner | Writer (source, MV1) | Shared across loaders |
| --- | --- | --- | --- |
| `qol_unified/config.json` | QoL component | `ConfigurationService` (`libs/core`, `unified.qol.core.config`) | Yes: plain Java at the Java 21 floor |
| `unified_optimizations/config.json` | Optimizations component | `OptimizationsConfig` (`libs/core`, `unified.optimizations.core`) | Yes: plain Java at the Java 21 floor |
| `unified_settings/config.json` | Unified Settings | `WorkspacePreferences` (`client/common`, `unified.settings.config`) | Yes: compiled into the Fabric and NeoForge clients |

The server companions own their own files (§2.2); client and server
configuration never share a file or a writer.

## 2. Audit (Verified 2026-12-12)

| | QoL | Optimizations | Unified Settings |
| --- | --- | --- | --- |
| Schema version | `schemaVersion` 1 (migration framework, `Migrations`) | `schemaVersion` 1 | `schemaVersion` 1 |
| Content | `features.<id>.enabled` and `features.<id>.settings.<key>` (map settings such as Sound Control's `event_rules`, keyed by sound event id) | `features.<id>.enabled` | `opening_behavior`, `last_module`, `last_feature`, `experimental_features_enabled`, sidebar expansion by module and category id |
| Identifiers | Stable feature ids and setting keys; Minecraft registry ids as map keys | Stable feature ids (`fast_quit`, `fast_ip_ping`, …) | Module, category and feature ids |
| Defaults | Not stored; only explicit choices and changed values are written | Not stored | Missing key → default; the first write also stores `opening_behavior` (current value) when it is missing |
| Explicit OFF vs. unspecified | Different: an absent `enabled` follows the feature and conflict defaults; a stored `false` is kept | Different | Not applicable |
| Unknown fields | Kept: the parsed document stays in memory and survives a save, including features this build does not register, unknown settings, unknown fields of map entries and invalid values until the player changes that setting | Kept | Kept |
| Atomic save | Temporary file in the same directory, then atomic move (plain move where atomic moves are unsupported) | Same | Same |
| No-op save | Not written (`NO_CHANGE`), byte for byte | Written only on a change | Written only on a change |
| Newer schema | Read where possible, never written (`NEWER_VERSION`, read-only) | Read, never written (`NEWER`) | Read, never written (`NEWER`) |
| Older schema | Migrated in memory after a timestamped `backups/` copy; written on next save; no backup → read-only | Not needed yet (one version) | Not needed yet (one version) |
| Corrupt file | Timestamped copy in `qol_unified/backups/`, defaults in use; no backup → read-only | Defaults in use; moved aside before the next save to `config.json.invalid`, or `.invalid.2`, `.3`, … since MV1 | Same as Optimizations |
| Paths, secrets, world data | None | None | None (`last_module` / `last_feature` are ids) |
| Minecraft-, loader- or profile-specific values | None | None | None |

**MV1 change:** before MV1 a second unreadable Optimizations or Settings
file replaced the earlier `config.json.invalid`; it now gets the next free
number, so no set-aside copy is ever lost (tests
`earlierUnreadableCopiesAreNeverReplaced`).

### 2.1 Other client data (Verified 2026-12-12)

| Data | Location | Owner | Unified writes it? |
| --- | --- | --- | --- |
| Key bindings: `key.unified_settings.open`, `key.qol_unified.open_keyboard_map`, `qol_unified.key.zoom` (categories `key.category.unified_settings.unified`, `key.category.qol_unified.main`) | `options.txt` (`key_<name>:<key>`) | Minecraft | No. Minecraft saves them; Unified only registers names. `LegacyKeyMigration` reads the retired `key.qol_unified.open_settings` line once and rebinds through Minecraft's API |
| QoL backups | `config/qol_unified/backups/config-<UTC>-<reason>.json` | QoL | Yes, never deleted automatically |
| Set-aside unreadable files | `config/unified_optimizations/config.json.invalid[.N]`, `config/unified_settings/config.json.invalid[.N]` | Optimizations, Settings | Yes, never deleted automatically |
| Logs and diagnostics | The game's log | Minecraft / SLF4J | Through logging only |
| Search aliases, item and sound catalogs | Inside the client JAR (`assets/qol_unified/search/…`) | Unified | No: read-only resources |
| World data | None (vanilla world compatibility contract) | n/a | Never |

### 2.2 Server companion configuration (Verified 2026-12-12)

| Product | File | Writer |
| --- | --- | --- |
| Unified Server Fabric (and the integrated host's policy) | `config/unified-server.json` | `CompanionConfig` (`libs/protocol`): created atomically with defaults when missing; live changes through `ConfigFile` (forced temporary file, previous copy kept as `.bak`, atomic move) |
| Unified Server Paper | `plugins/UnifiedServer/config.json` | Same `CompanionConfig` |

Server configuration is owned by the server operator, has its own schema
and is out of scope for client export.

## 3. Compatibility contract

### 3.1 Rules [Approved 2026-12-12, MV1 addendum]

Each rule lists where it is enforced. "Shared" means one implementation
compiled into every loader adapter and Minecraft target.

| # | Rule | Enforced by |
| --- | --- | --- |
| C1 | **Independent schemas:** `schemaVersion` belongs to the file, never to a Minecraft version, loader or product version | Shared services; versioning policy |
| C2 | **Shared logic:** parsing, validation, migration and persistence are one implementation for every loader adapter and target | `libs/core` (Java 21 floor), `client/common`; `ComponentBoundariesTest` forbids Minecraft and loader imports in `libs/core` |
| C3 | **Stable locations and ids:** paths, feature ids, setting keys and stored values never change; removed features' entries are left in place | §1 paths; review |
| C4 | **User overrides kept:** only explicit choices are stored; a narrower build saving its own change keeps every other override | `ConfigurationCompatibilityTest.aNarrowerBuildKeepsSettingsOfFeaturesItDoesNotHave` |
| C5 | **Unknown data kept:** unknown top-level fields, unknown features (unavailable on this target, loader or profile), unknown settings, unknown fields of map entries and Minecraft registry ids this release does not have | `ConfigurationCompatibilityTest.unknownFieldsAndRegistryIdsAbsentFromAReleaseSurvive`; Optimizations and Settings tests |
| C6 | **Downgrades safe:** a newer schema is read where possible and never written, backed up, renamed or deleted | `ConfigurationCompatibilityTest.anOlderBuildNeverWritesANewerSchema`; Optimizations and Settings tests |
| C7 | **Additive evolution:** new fields and features are added with defaults; a change that cannot be additive raises `schemaVersion` with a migration | Review; `Migrations` |
| C8 | **Upgrades backed up:** a migration runs only after a timestamped backup; no backup → read-only | `ConfigurationService`; `ConfigurationServiceTest` |
| C9 | **Atomic persistence and recovery:** same-directory temporary file and atomic move; an unreadable file is kept (backup or set-aside copy) before defaults are written; no earlier copy is replaced | All three services; `earlierUnreadableCopiesAreNeverReplaced` |
| C10 | **Profiles and loaders:** Development, Preview and Production builds and every loader read and write the same files with the same rules; a profile or loader never adds its own file or format | C4–C6 tests (a narrower registry stands for a narrower profile, target or loader); packaged anchor proofs (§3.3) |
| C11 | **Ownership separated:** client and server files are separate, each with one writer | §2.2 |
| C12 | **Instance-local:** files live in the game instance's `config/` directory; nothing is shared between instances automatically, synchronized or sent anywhere | Loader adapters (`ClientPlatform.configDir()`) |

### 3.2 Rules the addendum does not state [Proposed 2026-12-12, MV1]

- **P1:** a no-op save does not rewrite the file (QoL already does this;
  `savingWithoutAChangeNeverRewritesTheFile`), so a profile that only opens
  the settings never changes another profile's formatting.
- **P2:** backups and set-aside copies are never deleted automatically. A
  bounded cleanup would need a PO decision.
- **P3:** key bindings stay owned by Minecraft's `options.txt`. Unified
  never writes that file, and binding names never change (a renamed
  binding needs a migration like `LegacyKeyMigration`).
- **P4:** the Optimizations and Settings services should adopt QoL's
  timestamped pre-migration backup before their first schema migration.
  Neither has one yet, because neither has needed a migration.

### 3.3 Cross-version, cross-loader and cross-profile evidence (MV1)

- **Unit (Quick):** `ConfigurationCompatibilityTest` (`libs/core`), compiled
  at `--release 21` so the same code serves 1.21.11 and 26.x;
  `OptimizationsConfigTest`; `WorkspacePreferencesTest`.
- **Packaged runtime:** the MV1 anchor proofs write and read
  `config/qol_unified/config.json` through the shared `ConfigurationService`
  on each anchor loader and Minecraft release. Results are in the
  [multi-version architecture](multi-version-client.md#mv1-results-2026-12-12).
- **Later (AT4):** an autonomous scenario carries one instance's `config/`
  directory between targets and loaders and compares the files.

## 4. Future export bundle [Proposed; superseded 2026-12-23]

> The approved format is in
> [configuration bundle V1](../specifications/unified-config-bundle-v1.md).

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

## 5. Import and export investigation (MV1, 2026-12-12)

Feasible without a new dependency. `java.util.zip` and Gson are already
available, and §4's bundle needs only the owners' files and a manifest. The
contract makes import safe across versions:

- Each owner validates its own file with its normal load path (C5, C6).
- A newer schema is refused per owner (C6).
- An older schema migrates after a backup (C8).
- The current file is backed up before it is replaced (C9).

Writing an imported file must go through the owner's atomic write. The
manifest records the Minecraft release and product version only for
display: compatibility comes from `schemaVersion`, never from version
numbers (versioning policy). The user-facing import and export UI in
Unified Settings is **[Deferred]** by the MV1 brief. Q-CP1 to Q-CP3 stay
open.

## 6. Open questions

Closed by the PO on 2026-12-23
([bundle specification](../specifications/unified-config-bundle-v1.md)):

- **Q-CP1 [Approved 2026-12-23]:** a ZIP with a manifest.
- **Q-CP2 [Approved 2026-12-23]:** only Unified's own key bindings, by their
  exact names.
- **Q-CP3 [Approved 2026-12-23]:** Unified Settings Home.
