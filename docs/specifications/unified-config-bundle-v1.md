# Unified configuration bundle V1: import and export

Saves the settings of Unified Client to one file and applies such a file in
another instance, Minecraft version or loader.

- **Status:** scope [Approved 2026-12-23, PO]; implemented 2026-12-23.
  Points marked **(default)** are engineering choices made under that
  brief's §10; the PO may change them.
- **Contract:** [configuration portability](../architecture/unified-config-portability.md)
  (rules C1–C12). This page closes its questions Q-CP1 to Q-CP3.
- **Not included:** server configuration, vanilla and third-party options,
  sharing, synchronization or any network use.

1. [Bundle](#1-bundle)
2. [Export](#2-export)
3. [Import](#3-import)
4. [Key bindings](#4-key-bindings)
5. [Safety limits](#5-safety-limits)
6. [Acceptance criteria](#6-acceptance-criteria)

## 1. Bundle

A ZIP file named `*.unified.zip`. Entries, in this order, each at most once:

| Entry | Content | Required |
| --- | --- | --- |
| `manifest.json` | Below | Yes, first |
| `qol_unified/config.json` | QoL's file, byte for byte | No |
| `unified_optimizations/config.json` | Optimizations' file, byte for byte | No |
| `unified_settings/config.json` | Unified Settings' file, byte for byte | No |
| `keybindings.json` | `{"schemaVersion": 1, "bindings": {"<name>": "<key>"}}` | No |

```json
{
  "format": "unified-config-bundle",
  "formatVersion": 1,
  "created": "2026-12-23T12:00:00Z",
  "client": "26.3.0-alpha.1",
  "minecraft": "26.3",
  "loader": "fabric",
  "files": {
    "qol_unified/config.json": {"schemaVersion": 2, "size": 812, "sha256": "…"}
  }
}
```

- `client`, `minecraft` and `loader` are shown to the player and decide
  nothing: compatibility comes from each file's own `schemaVersion` (C1).
- `files` names every other entry with its exact size and SHA-256. The hash
  finds damaged files; it is not a signature.
- A new optional manifest key is ignored by older readers. A change they
  could misread raises `formatVersion`, which they refuse.

## 2. Export

Unified Settings Home → "Import and export" → "Export". The file goes to
`config/unified_settings/bundles/` (default), named
`unified-config-<minecraft>-<UTC time>.unified.zip`. It never replaces a file.

- Files are read as they are on disk, so unknown keys, unknown features and
  newer schemas are kept.
- A file that does not exist (nothing was ever changed) is exported as an
  empty document of the current schema, so importing it restores the
  defaults. A file that is not valid JSON is left out and named on the
  screen.
- Never exported: backups, set-aside copies, the update cache, logs,
  accounts, worlds, server configuration, folder paths.

## 3. Import

1. **Choose.** The screen lists the bundles in that folder; a file dropped on
   the window is opened where it is.
2. **Preview.** Nothing has changed yet. The preview shows where the file
   comes from and, for each part, how many values differ, for which
   features, and any warning:

   | Case | Result |
   | --- | --- |
   | Part not in the bundle | Listed as "not in this file"; the current one stays |
   | `schemaVersion` newer than this client supports | That part cannot be imported |
   | Older `schemaVersion` | Imported; the owner migrates it when it loads, with its own backup |
   | Features this client does not know | Kept in the file, and counted |
   | A file whose owner this build lacks (NeoForge has only Unified Settings today) | Ignored |
   | Turns on experimental features | Named as a warning |
   | A key already used by another action | Named as a warning |

   Each part can be left out.
3. **Confirm.** The chosen parts are stored in
   `config/unified_settings/pending-import/`. They apply **the next time the
   game starts** (default), before any component reads its file. A running
   component keeps its configuration in memory and would otherwise write it
   back over the imported one. Until then the import can be cancelled.
4. **Apply**, at the start:
   1. The current settings are saved as an ordinary bundle,
      `before-import-<UTC time>.unified.zip`, in the bundles folder.
      Importing it undoes the import. A current file that is not valid JSON
      is copied beside it. Without this backup nothing is applied.
   2. Each part replaces its owner's file: a temporary file in the same
      folder, then an atomic move. If one fails, the ones already replaced
      are put back.
   3. Each owner loads its file with its normal checks and migrations.

   An interrupted start continues at the next one, with the backup it
   already made. The screen shows the result.

An imported part replaces the current file as a whole, so the result is the
exported configuration and not a mixture. Two values are never imported: the
update-check switch and its channel stay as they are, because a file must
not turn on network access.

## 4. Key bindings

Only the actions Unified itself registers, by their exact names; Minecraft
owns `options.txt` and Unified never writes it. Export reads the bindings
from the game. Import sets them through Minecraft's own API after the client
has started, and Minecraft saves its options.

- A name this client does not register, or a key this Minecraft does not
  know, is skipped and counted in the preview.
- Keys stored as raw scan codes depend on the keyboard and are never
  exported or imported.
- An imported key that another action already uses is applied, as vanilla
  allows, and named in the preview.

## 5. Safety limits

| Risk | Rule |
| --- | --- |
| Path traversal, absolute names, links | An entry name is only compared with the five names of §1 and never becomes a path. Any other name refuses the bundle. The bundle must be a regular file |
| Duplicate entries | Refused |
| Oversized archive | At most 2 MiB; at most 1 MiB per entry, counted while decompressing and not from the header |
| Malformed content | Manifest and files must be strict JSON objects with the declared size and hash; otherwise the whole bundle is refused |
| Damage while saving | Temporary file and atomic move, for bundles, the pending import and every replaced file |

A bundle is refused as a whole before anything is stored.

## 6. Acceptance criteria

| Id | Criterion |
| --- | --- |
| CB-AC-1 | Export, then import into an empty instance, gives byte-identical files |
| CB-AC-2 | Unknown keys and features, and files of a newer schema, are exported unchanged; importing a newer schema is refused for that part only |
| CB-AC-3 | An older schema is imported and migrated by its owner |
| CB-AC-4 | Nothing changes before the restart; cancelling leaves no trace |
| CB-AC-5 | The backup made before applying restores the earlier settings |
| CB-AC-6 | Every malformed, oversized, duplicated or traversing bundle is refused and changes nothing |
| CB-AC-7 | A failure while applying restores every file; an interrupted start is completed |
| CB-AC-8 | Only Unified's own key bindings are exported and changed |
| CB-AC-9 | The update-check switch is never turned on by an import |
| CB-AC-10 | A bundle from another Minecraft version or loader imports with the same rules |

**Result (2026-12-23).** Unit tests cover CB-AC-1 to CB-AC-7, CB-AC-9 and
CB-AC-10. AT2-SETTINGS covers the screen, cancelling, a real restart, the
backup and the key bindings on 26.3 and 26.4, in both languages. Not run: an
import on a running NeoForge client, which has only Unified Settings today.
