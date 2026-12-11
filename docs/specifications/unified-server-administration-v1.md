# Specification: Unified Server administration, protocol V2 and update discovery

Status: **[Proposed]** in full. Written by SC9-D (2026-12-11); nothing here
is approved or implemented. Rationale, evidence and alternatives:
[SC9-D discovery](../discovery/unified-server-administration-and-updates.md)
(cited as D§n). PO decisions: D§15. Protocol V1
([specification](unified-server-protocol-v1.md)) stays
**[Approved 2026-12-03]** and byte-identical. Every frame defined here is
additive.

The feature freeze applies: SC9.1–SC9.3 and UPD2 are scheduled after the
first release unless the PO decides otherwise (D§12).

## Contents

1. [Configuration keys](#1-configuration-keys)
2. [Live configuration lifecycle (SC9.1)](#2-live-configuration-lifecycle-sc91)
3. [Commands](#3-commands)
4. [Permissions](#4-permissions)
5. [Protocol V2 (SC9.2)](#5-protocol-v2-sc92)
6. [Compatibility commitments](#6-compatibility-commitments)
7. [Unified Server Settings module (SC9.3)](#7-unified-server-settings-module-sc93)
8. [Update discovery (UPD1, UPD2)](#8-update-discovery-upd1-upd2)
9. [Acceptance criteria](#9-acceptance-criteria)

## 1. Configuration keys

A key registry in `libs/protocol` (`unified.protocol.server`) is the single
source for parsing, validation, commands, the schema and diagnostics. The
file format is unchanged (Fabric `config/unified-server.json`, Paper
`plugins/UnifiedServer/config.json`).

| Key | Type | Default | Range or choices | Category | Live |
| --- | --- | --- | --- | --- | --- |
| `enabled` | BOOL | `true` | — | `unified:general` | Fabric yes; Paper restart (Q-SC21) |
| `providers.trial_spawner_cooldown` | BOOL | `true` | — | `unified:providers` | yes |
| `providers.shulker_summary` | BOOL | `false` | — | `unified:providers` | yes; flag `SENSITIVE` |
| `limits.requests_per_second` | INT | 4 | 1–20 | `unified:limits` | yes |
| `limits.burst` | INT | 8 | 1–64 | `unified:limits` | yes |
| `limits.requests_per_tick` | INT | 64 | 1–256 | `unified:limits` | yes |
| `limits.max_tick_micros` | INT | 500 | 50–5,000 | `unified:limits` | yes |
| `diagnostics.log_rejections` | BOOL | `false` | — | `unified:diagnostics` | yes |

Key syntax: `[a-z0-9_]+(\.[a-z0-9_]+)*`, at most 64 bytes. A new key is added
to the registry with its translation entries (`en_us`, `pt_br`) in the
client in the same milestone; older clients show the raw key (§7.3).

## 2. Live configuration lifecycle (SC9.1)

### 2.1 Snapshot

The running configuration is one immutable `CompanionConfig` with a
`long revision` (starts at 1 on load and increases on every applied change),
held in a single reference read on the server thread. The following read
the **current** snapshot on every use, never a copy taken at session
start:
- the query path's provider check;
- `VanillaTargetChecks` and Paper's checks;
- admission budgets;
- `RateLimitedLog`.

### 2.2 Change procedure

For `config set`, `reload` and a remote `SET` or `RELOAD`:

1. **Validate strictly:**
   - Unknown key → `UNKNOWN_KEY`.
   - Wrong type, fraction or out-of-range value, or a choice not listed → `INVALID` with a detail (§5.5).
   - Nothing is clamped.
   - `reload` validates the whole file and lists every problem.
2. **Check the base revision** (remote requests): if it differs from the
   current revision → `CONFLICT`. Commands apply to the current revision.
3. **Unchanged value:** `OK`, no write, no new revision.
4. **Persist:**
   - Edit the parsed JSON tree, keeping unknown keys, other sections and key order.
   - Write `<file>.tmp`, then `FileChannel.force(true)`.
   - Copy the current file to `<file>.bak`.
   - Move `<file>.tmp` onto `<file>` with `ATOMIC_MOVE`, falling back to `REPLACE_EXISTING` as today.
   - On any failure: delete the temporary file and return `FAILED`; the running configuration is unchanged.
5. **Apply** on the server thread, before the next tick's frames:
   - Swap the snapshot.
   - Rebuild per-session token buckets with the new player limits.
   - Register or unregister the channel for `enabled` on Fabric.
   - Send `OFFER_CHANGED` to V2 sessions when grants or limits changed.
   - Log the SC8 notice when `providers.shulker_summary` became `true` on a dedicated server.
6. **Roll back** if step 5 throws: restore the previous snapshot and the
   `.bak` file, return `FAILED`, and log a warning naming the key.
7. **Audit** (§4.3).

A key whose live application is not supported on the platform is persisted
and answered `RESTART_REQUIRED`: the running value is unchanged, and
`config get` shows both values.

Start-up loading stays lenient (fallback and clamp with warnings) and never
writes an existing file.

### 2.3 Enforcement

- A provider that is off answers its grant `UNSUPPORTED` from the next
  query, whatever the session negotiated. The V1 spec wording for
  `UNSUPPORTED` becomes "not negotiated, or no longer offered" (Q-SC18).
- `enabled: false` (live): unregister the receiver, drop every session
  and HELLO entry, keep the commands.
- Lowered player limits apply immediately through the rebuilt buckets
  (`BUSY` with a retry hint, which V1 clients honour).

## 3. Commands

Shared in `AdminCommand`; platform registration as in SC7. Output stays
English (Q-SC15).

| Command | Permission | Success output |
| --- | --- | --- |
| `/unified config` | admin | One line per key: `key = value (default d; live|restart)`, then `revision N` |
| `/unified config get <key>` | admin | `key = value`; if a restart is pending also `(file: v, restart to apply)` |
| `/unified config set <key> <value>` | admin.config | `key: old -> new (revision N)` or the refusal reason |
| `/unified reload` | admin.config | `Reloaded: K changes (revision N)` or every validation problem |

`<value>`: `true`/`false` for BOOL, a decimal integer for INT, a choice id
for ENUM. Completion offers keys, and values for BOOL and ENUM keys.

## 4. Permissions

### 4.1 Nodes

| Tier | Fabric | Paper |
| --- | --- | --- |
| Diagnostics and configuration read | `unified:admin`, fallback `PermissionLevel.ADMINS` (unchanged, Q-SC14) | `unified.admin`, `default: op` (unchanged) |
| Configuration write and reload | `unified:admin.config`, fallback `PermissionLevel.OWNERS` (level 4) | `unified.admin.config`, `default: false`; the console always passes |

`paper-plugin.yml` declares `unified.admin.config` with `default: false`.
Fabric uses `PermissionPredicates.require` for commands and the
`fabric-permission-api-v1` check for players' remote requests.

### 4.2 Checks

- Every remote admin request is authorized on the server thread when it is
  handled, using the platform check for the sending player's own
  connection. Nothing is cached between requests.
- Commands use the platform's command-source check.
- A client-side disabled control is never an authorization.

### 4.3 Audit

One `INFO` line per applied change:
`Unified Server configuration revision N: <key> <old> -> <new> by <name> (<uuid>) via <console|command|settings>`.

Refused writes produce one `WARN` line, rate-limited like rejections:
`... refused for <name>: <status>`. Nothing else is persisted.

## 5. Protocol V2 (SC9.2)

### 5.1 Negotiation

- Clients and servers that implement V2 offer `[1, 2]`. `HELLO`, `WELCOME`
  and `VERSION_MISMATCH` are unchanged.
- In a protocol 1 session, nothing below is ever sent.
- For protocol 1 sessions, a server advertises each capability in the
  **oldest** schema it still supports. For protocol 2 sessions it
  advertises the **newest**, and `SCHEMAS` can lower it.

### 5.2 New frames

| Frame | Code | Direction | Fields |
| --- | --- | --- | --- |
| `OFFER_CHANGED` | `0x21` | S→C | none |
| `SCHEMAS` | `0x22` | C→S | `list<schemaSet>(32)`; `schemaSet` = `varint grantIndex` (< 32), `list<varint>(4) schemas` (each ≥ 1, unique) |
| `ADMIN_REQUEST` | `0x30` | C→S | `varint requestId` (≥ 1), `u8 op`, op fields (§5.3) |
| `ADMIN_RESULT` | `0x31` | S→C | `varint requestId` (≥ 1), `u8 op`, `u8 status`, `i64 revision`; if status `OK`, op fields (§5.4) |

`0x20` stays reserved for INVALIDATE ([Deferred] in V1). Limits are V1's
(256 bytes serverbound, 4096 clientbound), checked by the codec.

**`OFFER_CHANGED`:** the client sends a new `HELLO` (subject to the
1-per-second HELLO throttle). The server sends it at most once per second
per session.

**`SCHEMAS`:** sent by the client at most once after each `WELCOME`, and
only for grants whose schema it cannot read. The server answers with a
`WELCOME` for the same session, with the same session id and the highest
schema both sides read for each listed grant. A grant with no common
schema is omitted.

### 5.3 Admin operations

| Op | Code | Request fields | Permission |
| --- | --- | --- | --- |
| `INFO` | 1 | none | admin |
| `SCHEMA` | 2 | `varint page` | admin |
| `SET` | 3 | `i64 baseRevision`, `key`, `value` | admin.config |
| `RELOAD` | 4 | `i64 baseRevision` | admin.config |
| `DIAGNOSTICS` | 5 | `u8 kind` (1 checks, 2 counters) | admin |

`key` = `string(64)` with the key syntax of §1. `value` = `u8 type`
(1 BOOL, 2 INT, 3 ENUM), then `bool`, `i32` or `id`.

### 5.4 Result fields (status `OK`)

| Op | Fields |
| --- | --- |
| `INFO` | `ascii(32) productVersion`, `id platform` (e.g. `unified:fabric`, `unified:paper`), `ascii(16) minecraftVersion`, `varint protocolMin`, `varint protocolMax` |
| `SCHEMA` | `varint page`, `varint pageCount`, `list<entry>(16)` |
| `SET`, `RELOAD` | none (the header's revision is the new one) |
| `DIAGNOSTICS` | kind 1: `list<check>(32)`, `check` = `id checkId`, `u8 result` (0 PASS, 1 WARN, 2 FAIL). Kind 2: `list<counter>(32)`, `counter` = `id counterId`, `i64 value` |

`ascii(n)` = `string(n)` restricted to `[0-9A-Za-z.+_-]`.

`entry`:
- `key`, `id category`, `u8 type`, `u8 flags`, `value`;
- then for INT: `i32 min`, `i32 max`;
- for ENUM: `list<id>(8) choices`.

Flags:

| Bit | Name |
| --- | --- |
| 0 | `WRITABLE` (for this player, now) |
| 1 | `LIVE` |
| 2 | `RESTART_PENDING` |
| 3 | `SENSITIVE` (the client shows its own security warning) |

No free text, markup or URL appears in any field. Check, counter and
category ids are translated by the client; unknown ids are shown raw.

### 5.5 Statuses

| Status | Code | Meaning |
| --- | --- | --- |
| `OK` | 0 | Done |
| `DENIED` | 1 | No permission (no values follow) |
| `INVALID` | 2 | Followed by `u8 detail`: 1 type, 2 range, 3 choice, 4 file (reload) |
| `CONFLICT` | 3 | Base revision is stale; the header carries the current one |
| `BUSY` | 4 | Admin rate limit; retry later |
| `UNKNOWN_KEY` | 5 | Key not in the registry |
| `UNSUPPORTED_OPERATION` | 6 | Op unknown to this server |
| `RESTART_REQUIRED` | 7 | Persisted; applies at the next start |
| `FAILED` | 8 | Nothing changed (write failed, or apply rolled back) |

### 5.6 Admin limits

- Per session: a bucket of 2 requests per second, burst 4; at most 1
  `SET` or `RELOAD` per second. Over the limit → `BUSY`.
- Admin frames pass the same admission before decoding and are charged to
  the time budget.
- The server remembers the last 16 admin request ids per session with
  their results. A repeated id gets the remembered result and is not
  applied again. Ids must increase; a lower, unremembered id is `INVALID`.

## 6. Compatibility commitments

1. Frames of an earlier version never change shape; codes are never
   reused.
2. Versions add frames, operations and status codes only.
3. A frame is sent only in sessions whose protocol defines it.
4. Each product supports the current and previous protocol version for the
   whole Minecraft release line. A version is dropped only with a new
   line, recorded in the changelog.
5. An incompatible capability change increments its schema. Servers keep
   the previous schema for at least one product release line.
6. A mismatch, timeout or unknown capability never affects vanilla
   gameplay or client-only features.
7. Lockstep client and server upgrades are never required within the
   window of rule 4.

## 7. Unified Server Settings module (SC9.3)

### 7.1 Placement

- Provider id `unified_server`, name key `unified_client.server.module`,
  order after Optimizations.
- Registered by the client bootstrap with QoL and Optimizations.
- Workspace pages:
  - **Overview** (state, protocol, capabilities; for administrators `INFO` and the `DIAGNOSTICS` checks);
  - **Configuration** (from `SCHEMA`, grouped by category);
  - **Updates** (only with UPD2).
- Pages are rebuilt at `opened()` from the live connection state.

### 7.2 States

The module follows the state table in D§5.2. Configuration controls are
created only when the schema entry has `WRITABLE`. A save:
- sends `SET` with the schema's revision;
- on `OK`, refreshes the schema;
- on `CONFLICT`, refreshes and shows "Changed by someone else";
- on `DENIED`, `INVALID`, `FAILED` or `BUSY`, uses the footer error with Retry and Undo (existing workspace behaviour).

### 7.3 Labels

`unified_client.server.config.<key>`, `.category.<id>`, `.check.<id>` and
`.counter.<id>` in `en_us` and `pt_br`. An unknown key or id is shown as
the raw key text. A `SENSITIVE` entry shows the client's own warning text.

## 8. Update discovery (UPD1, UPD2)

### 8.1 Manifest (UPD1)

One file per product and channel: `<product>-<channel>.json`, plus a
detached `.sig`. Products are `unified-client`, `unified-server-fabric`
and `unified-server-paper`. Channels are `stable`, `beta` and `alpha`.
The files are published on the website host and attached to each release.

```json
{
  "format": 1,
  "product": "unified-client",
  "channel": "stable",
  "sequence": 12,
  "issued": "2027-01-10T12:00:00Z",
  "expires": "2027-02-09T12:00:00Z",
  "releases": [
    {
      "version": "26.3.1",
      "channel": "stable",
      "minecraft": ["26.3"],
      "java": 25,
      "notes": "https://github.com/<owner>/Unified/releases/tag/client/v26.3.1",
      "protocol": { "min": 1, "max": 2 },
      "artifacts": [
        {
          "role": "client",
          "profile": "fabric",
          "platforms": ["fabric"],
          "file": "unified-client-26.3.1.jar",
          "url": "https://github.com/<owner>/Unified/releases/download/client/v26.3.1/unified-client-26.3.1.jar",
          "size": 834677,
          "sha256": "<64 hex>"
        }
      ]
    }
  ]
}
```

The signature is Ed25519 over the exact bytes of the JSON file. Trusted
public keys (two) are compiled into each product. `url` and `notes` must
start with the project's own `https://github.com/<owner>/Unified/` prefix,
compiled in; anything else is rejected.

### 8.2 Client check (UPD2)

1. Only if the user enabled checks (Q-UPD1), at most once per start and
   per 24 h, on a background thread.
2. GET the manifest and signature: HTTPS only, 5 s connect timeout, 10 s
   total, 64 KiB maximum each, `User-Agent: Unified/<version>`, no other
   data.
3. Verify the signature against a trusted key. Then:
   - `format` must be 1;
   - `product` and `channel` must be the requested ones;
   - `expires` must be in the future;
   - `sequence` must be ≥ the stored highest.

   On any failure: status "unknown", debug log line only.
4. Store the highest sequence and the cached files in the client's
   configuration directory.
5. Offer only a release that matches every field: product, role, profile,
   platform, Minecraft version, Java ≤ the running one, the channel the
   user chose or a more stable one, and a version greater than the
   installed one in the versioning order. Server companions also need a
   protocol range that overlaps the running client range they serve.
6. Show it on the Updates page with a button that opens the `notes` URL
   only after the person clicks it. No download in UPD2.

Server companions run the same check only with the key `updates.check`
(BOOL, default `false`), added with UPD2. The result is reported by a log
line and in `/unified status`. Nothing from a Minecraft server ever
reaches a client's update logic.

### 8.3 Deferred (UPD3, not specified)

User-authorized download: size-bounded streaming to `.part`, a SHA-256
check, a validated file name, a fixed staging folder outside `mods/` and
`plugins/`, and manual or launcher-driven replacement at the next start.
The previous JAR is kept. It needs its own approval (Q-UPD5).

## 9. Acceptance criteria

| Id | Criterion |
| --- | --- |
| AC-SC9-1 | Each key in §1 changes with `config set` without a restart, or answers `RESTART_REQUIRED` where §1 says so |
| AC-SC9-2 | Invalid input is refused with a reason; nothing is clamped live; the file and the running configuration are unchanged |
| AC-SC9-3 | Unknown keys and other content of the file survive a `set` |
| AC-SC9-4 | An injected write failure or apply failure leaves the previous file and configuration in place |
| AC-SC9-5 | A provider turned off is answered `UNSUPPORTED` on the next query of an existing session |
| AC-SC9-6 | A write without `admin.config` is refused on both platforms, including after a permission is revoked mid-session |
| AC-SC9-7 | Every applied change produces exactly one audit line |
| AC-SC9-8 | V1 interoperability vectors are byte-identical; V1×V2 and V2×V1 sessions negotiate as §6 |
| AC-SC9-9 | Stale `SET` gets `CONFLICT`; a duplicate request id is not applied twice |
| AC-SC9-10 | No server field is rendered as anything but client-translated or raw literal text |
| AC-UPD-1 | A tampered manifest, a foreign key, an expired manifest or a lower sequence never produces an offer |
| AC-UPD-2 | An incompatible release (Minecraft, profile, role, Java, channel) is never offered, even when newer |
| AC-UPD-3 | With checks off, no network request is made |
