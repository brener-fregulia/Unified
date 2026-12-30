# Specification: Unified Server administration, protocol evolution and update discovery

Status, by section:
- §1–§4 (SC9.1, live configuration): **[Approved 2026-12-11]** (PO brief
  SC9.1, ratifying Q-SC14–Q-SC16 and Q-SC18–Q-SC21) and **implemented**
  on Fabric and Paper; the text describes the implementation.
- §5–§6 (protocol evolution): revised on 2026-12-11 for the PO decision
  "Protocol V1 until REL1" (Q-SC17, [Approved 2026-12-11]); the policy in
  §6 is approved. SC9.2 (PO brief 2026-12-13) **implemented** §5 on the
  Fabric server, Paper, the integrated host and Unified Client. The
  details SC9.2 decided (§5.7, SC9.2-D1–D15) are **[Approved 2026-12-14]**
  by the PO brief SC9.3, with corrections to D6, D7 and D12 (implemented
  the same day).
- §7 (Settings module): **[Approved 2026-12-14]** by the PO brief SC9.3
  and its navigation addendum, and implemented (Overview and
  Configuration; updates are on Unified Settings Home since UPD2).
- §8 (updates): **[Proposed]**; the update-discovery direction
  (Q-UPD1–Q-UPD5, D§15) is approved, the details are not.

Written by SC9-D (2026-12-11). Rationale, evidence and alternatives:
[SC9-D discovery](../discovery/unified-server-administration-and-updates.md)
(cited as D§n). PO decisions: D§15. Protocol V1
([specification](unified-server-protocol-v1.md)) stays
**[Approved 2026-12-03]**; every frame drafted here is an additive V1
extension (§6).

Release scope: SC9.1 was approved as an operational exception to the
feature freeze, which the pre-release development policy replaced later on
2026-12-11. Under that policy the PO approved SC9.2 (2026-12-13) and SC9.3
(2026-12-14) **before REL1**; all three are pre-release scope and ship in
the first release, under Protocol V1 (§6). UPD1 is release infrastructure;
UPD3 still needs its own PO brief. (D§12's original placement
"after the first release" is superseded.)

## Contents

1. [Configuration keys](#1-configuration-keys)
2. [Live configuration lifecycle (SC9.1)](#2-live-configuration-lifecycle-sc91)
3. [Commands](#3-commands)
4. [Permissions](#4-permissions)
5. [Protocol extensions (SC9.2)](#5-protocol-extensions-sc92)
6. [Protocol versioning and compatibility](#6-protocol-versioning-and-compatibility)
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
| `enabled` | BOOL | `true` | — | `unified:general` | yes (§2.3: reach differs by platform) |
| `providers.trial_spawner_cooldown` | BOOL | `true` | — | `unified:providers` | yes |
| `providers.shulker_summary` | BOOL | `false` | — | `unified:providers` | yes; flag `SENSITIVE` |
| `providers.entity_owner` | BOOL | `true` | — | `unified:providers` | yes (TI-O1, [Approved 2026-12-13, D3]) |
| `providers.entity_owner_names` | BOOL | `true` | — | `unified:providers` | yes; applies from the next query (TI-O1, D3) |
| `providers.block_progress` | BOOL | `true` | — | `unified:providers` | yes (TI-B1, 2026-12-13) |
| `providers.entity_timers` | BOOL | `true` | — | `unified:providers` | yes (TI-E1, 2026-12-13) |
| `limits.requests_per_second` | INT | 4 | 1–20 | `unified:limits` | yes |
| `limits.burst` | INT | 8 | 1–64 | `unified:limits` | yes |
| `limits.requests_per_tick` | INT | 64 | 1–256 | `unified:limits` | yes |
| `limits.max_tick_micros` | INT | 500 | 50–5,000 | `unified:limits` | yes; every frame but Shulker Access (SA4.1) |
| `limits.shulker_access_tick_micros` | INT | 1500 | 50–5,000 | `unified:limits` | yes; Shulker Access frames only ([Approved 2026-12-20, PO, SA4.1]) |
| `diagnostics.log_rejections` | BOOL | `false` | — | `unified:diagnostics` | yes |
| `updates.check` | BOOL | `false` | — | `unified:updates` | yes; §8.2 (UPD2, 2026-12-23) |

Key syntax: `[a-z0-9_]+(\.[a-z0-9_]+)*`, at most 64 bytes. A new key is added
to the registry with its translation entries (`en_us`, `pt_br`) in the
client in the same milestone; older clients show the raw key (§7.3).

Implemented as `ConfigKey` (SC9.1). Command sections follow the configuration file
structure (SC9.1.1). The schema categories and the `SENSITIVE` flag reach
clients through `SCHEMA` (SC9.2-D14) and the Settings module (§7).

## 2. Live configuration lifecycle (SC9.1)

Implemented in `libs/protocol` (`ConfigKey`, `ConfigFile`, `LiveConfig`)
and applied by each platform (`UnifiedServerFabric`, `PaperRuntime`).

### 2.1 Snapshot

The running configuration is one immutable `CompanionConfig` held by
`LiveConfig`, with a `long revision` that starts at 1 on load and
increases by one for every applied `set` or `reload`. Every change runs on
the server thread (commands run there), so the following always see the
current configuration, never a copy taken at session start:
- the provider check of the query path (the endpoint's current offer);
- the platform target checks (`VanillaTargetChecks`, Paper's checks);
- admission budgets and per-session token buckets;
- `RateLimitedLog`.

### 2.2 Change procedure

For `config set` and `reload`, and a remote `SET` or `RELOAD` (§5.3):

1. **Validate strictly:**
   - Unknown key → `UNKNOWN_KEY`.
   - Wrong type, fraction, exponent or out-of-range value → `INVALID` with a
     one-line reason. Nothing is clamped.
   - `reload` validates the whole file and lists every problem; unknown
     keys are kept and reported ("not used by this version"), not refused.
2. **Check the base revision** (remote requests only, SC9.2): if it
   differs from the current revision → `CONFLICT`.
3. **Unchanged value:** `UNCHANGED` (a success), no write, no new revision.
4. **Persist** (`set` only; `reload` never writes the file):
   - Edit the parsed JSON tree, keeping unknown keys, other sections, key
     order and the text of numbers (Gson `LAZILY_PARSED_NUMBER`). A missing
     file is recreated from the running configuration.
   - Write `<file>.tmp`, then `FileChannel.force(true)`.
   - Copy the current file to `<file>.bak`.
   - Move `<file>.tmp` onto `<file>` with `ATOMIC_MOVE`, falling back to
     `REPLACE_EXISTING`.
   - On any failure: delete the temporary file, log a warning and return
     `FAILED`; the running configuration is unchanged. A file that cannot
     be edited (invalid JSON, a section that is not an object) is refused
     the same way: fix it by hand, then `reload`.
5. **Apply** on the server thread (§2.3), before the next frame is handled.
6. **Roll back** if step 5 throws: apply the previous configuration again,
   restore the previous file text, log a warning and return `FAILED`. The
   rejected file is never copied over `<file>.bak`, so the backup still holds
   the previous text if restoring fails too (TR1.1, 2026-12-23).
7. **Audit** (§4.3) and increase the revision.

No key needs a restart on either platform, so `RESTART_REQUIRED` is not
used (Q-SC21, §2.3).

Start-up loading stays lenient (fallback and clamp with warnings) and never
writes an existing file.

### 2.3 Enforcement

- **Providers turned off:** the grant is answered `UNSUPPORTED` from the
  next query of every session, whatever the session negotiated (the V1
  wording "not negotiated, or no longer offered", Q-SC18). A policy denial
  (for example the integrated host's) stays `DENIED`. New sessions are not
  offered the grant.
- **Providers turned on:** offered to new sessions. Since SC9.2, a
  session that declared `unified:offer_changed` (current Unified Client)
  gets `OFFER_CHANGED` and renegotiates at once; a plain V1 session keeps
  its `WELCOME` grants until the player reconnects.
- **Limits:** new `WELCOME`s advertise the new values. Every open
  session's token bucket is rebuilt with the new per-player limits at
  once. Since SC9.2 (D12, corrected 2026-12-14) a change of the
  advertised per-player limits also sends `OFFER_CHANGED`, so declared
  sessions renegotiate and pace by the new values; plain V1 clients keep
  pacing by the limits they negotiated and receive `BUSY` (with a retry
  hint, which V1 clients honour) when they exceed the new ones. Per-tick
  limits and `diagnostics.log_rejections` apply from the next frame (they
  are not in the `WELCOME`, so they send nothing).
- **`enabled: false`:** a `BYE` is sent to every open session (V1 clients
  then stay client-only until they reconnect); then every session and
  HELLO entry is dropped and the channel is withdrawn (Fabric: the global
  receiver is unregistered; Paper: both plugin channels and the listener
  are unregistered). The commands and diagnostics stay available.
- **`enabled: true`:** a new companion starts on the running server.
  - Fabric registers the global receiver; Fabric API announces it to
    players already connected. Whether an already connected client then
    negotiates is **not validated** end to end, so the command tells those
    players to reconnect.
  - Paper registers the plugin channels. Paper announces channels to a
    player only when the player joins (verified in Paper 26.3 build 273),
    so players already connected reconnect to use the companion (Q-SC21,
    investigated 2026-12-11).
  - Rejected alternative (Q-SC21): keeping the Paper channel registered
    while disabled and answering nothing. It announces the channel from a
    server whose administrator turned the companion off, makes every
    client wait for a negotiation timeout, and still does not help V1
    clients already connected, which never send a second `HELLO` on their
    own.

## 3. Commands

Shared in `AdminCommand`; platform registration as in SC7. Output stays
English (Q-SC15). `/unifiedserver:unified` (Paper) and
`/unified_server:unified` (Fabric) are the namespaced forms.

**[Approved 2026-12-11, SC9.1.1]** Fabric and Paper share the same text
and order. In-game headings stand out, and every line makes sense in plain
text. This refinement changes command presentation only.

| Command | Permission | Output |
| --- | --- | --- |
| `/unified config` | admin | Revision, then General, Providers, Limits and Diagnostics in registry order. Each row shows the key within its section, current value, type and default. |
| `/unified config get <key>` | admin | Full key, current value, type, default and accepted range or choices on short lines. Include a schema explanation when available. |
| `/unified config set <key> <value>` | admin.config | Success and revision followed by the full key and old and new values. Show applicable effect notes, including reconnect guidance. |
| `/unified reload` | admin.config | Success and revision once, followed by any changes and relevant notes. Identify a reload failure and show its reasons. |

`<value>`: `true`/`false` (any case) for BOOL, a decimal integer without
sign, fraction or exponent for INT. Completion offers keys and, for
`set`, the values (`true`/`false`; for INT the default, minimum and
maximum). `set` and `reload` are not offered without the configuration
permission.

`status` adds `Configuration: revision N (<file>; changed live with
/unified config set or reload)`.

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
  connection. No authorization is cached between requests; a replayed
  request id is authorized again (SC9.2-D7).
- **Tiers [Approved 2026-12-14, SC9.2-D6 correction]:** the write tier is
  `admin.config` **and** `admin`. Configuration write and reload need
  both permissions; holding `admin.config` alone grants nothing (not even
  reading). This matches the commands, whose `config set` and `reload`
  sit under the `admin`-gated `/unified` root, and it is refused rather
  than repaired: no permission is ever granted implicitly. Fabric's
  fallback levels (3 and 4) already nest. A permission plugin that grants
  only `admin.config` produces a player who is refused everywhere, which
  the Settings module shows as read-only guest access.
- Commands use the platform's command-source check.
- A client-side disabled control is never an authorization.

### 4.3 Audit

One `INFO` line per applied change:
`Unified Server configuration revision N: <key> <old> -> <new> by <name> (<uuid>) via <console|command|settings>`.

Implemented: `<via>` is `console`, `command` or `protocol` (a remote
`SET` or `RELOAD`, SC9.2-D11, including those sent by the Settings module
of §7); the UUID is omitted for the console. Writes that fail to save or
apply, and refused reloads, produce one `WARN` line naming the actor.
Invalid values, unknown keys and missing permissions are answered to the
sender only and are not logged (on Fabric a command without permission is
not even visible). There is no separate audit file (Q-SC20).

## 5. Protocol extensions (SC9.2)

Implemented by SC9.2 (PO brief, 2026-12-13); details decided then are in
§5.7, **[Proposed]**. Revised 2026-12-11: these frames are additive
extensions **of Protocol V1**, not a Protocol V2 (§6, Q-SC17).

### 5.1 Negotiation

- `HELLO`, `WELCOME` and `VERSION_MISMATCH` are unchanged; both sides keep
  offering protocol 1 only.
- Each extension is announced by the server as an **extension capability**
  in the `WELCOME` grants, with its own id and schema, negotiated
  independently like any provider (unknown ids are ignored by older
  clients, V1 E3). Proposed ids: `unified:offer_changed`,
  `unified:schemas`, `unified:admin`.
- A client sends an extension's serverbound frames only in a session whose
  `WELCOME` granted that extension. A server sends an extension's
  clientbound frames only to sessions that declared support for it (the
  way a client declares support is an open detail of SC9.2; sending
  unknown clientbound frames is harmless, V1 E4, but not done).
- A server advertises each provider capability in the **oldest** schema
  it still supports unless the session negotiated `unified:schemas`, which
  can raise it.
- Open detail for SC9.2: how an extension capability is answered if a
  client queries it like a provider (proposed: `UNSUPPORTED`).

### 5.2 New frames

| Frame | Code | Direction | Fields |
| --- | --- | --- | --- |
| `OFFER_CHANGED` | `0x21` | S→C | none |
| `SCHEMAS` | `0x22` | C→S | `list<schemaSet>(32)`; `schemaSet` = `varint grantIndex` (< 32), `list<varint>(4) schemas` (each ≥ 1, unique) |
| `ADMIN_REQUEST` | `0x30` | C→S | `varint requestId` (≥ 1), `u8 op`, op fields (§5.3) |
| `ADMIN_RESULT` | `0x31` | S→C | `varint requestId` (≥ 1), `u8 op`, `u8 status`, `i64 revision`; if status `OK`, op fields (§5.4) |

Codes are V1 frame codes, reserved now and never reused. `0x20` stays
reserved for INVALIDATE ([Deferred] in V1). Limits are V1's (256 bytes
serverbound, 4096 clientbound), checked by the codec.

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

Q-SC23 (approved 2026-12-11) changed the SC9-D proposal: the product
version is exposed to every connected Unified client, while diagnostics
(`DIAGNOSTICS`, configuration) stay restricted to administrators. How the
version reaches non-administrators (an `INFO` without permission, or an
extension capability) is an open detail of SC9.2.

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
| `INVALID` | 2 | Followed by `u8 detail`: 1 type, 2 range, 3 choice, 4 file (reload), 5 request id (SC9.2-D7) |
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

### 5.7 SC9.2 implementation details

**[Approved 2026-12-14]** (PO brief SC9.3, stage 1), decided during SC9.2
(2026-12-13) where §5 left a detail open or was ambiguous. D6, D7 and D12
were approved with corrections, which the table states and which were
implemented and tested on 2026-12-14 (`AdminEndpointTest`
`writeNeedsReadAndTheConfigPermissionAloneGrantsNothing`,
`aReplayIsReauthorizedAndNeverReapplied`,
`liveChangesArePacedToOnePerSecondPerSession`). Vectors:
`libs/protocol/src/test/resources/unified/protocol/vectors-v1.txt` (SC9.2
section, from an independent encoder).

| # | Detail | Implemented |
| --- | --- | --- |
| SC9.2-D1 | Extension grant kind | `unified:offer_changed`, `unified:schemas` and `unified:admin` are granted with schema 1 and target kind `BLOCK`. V1 clients decode the kind strictly, so a new kind code would make them reject the whole `WELCOME`; the kind of an extension grant means nothing. |
| SC9.2-D2 | How a client declares support (§5.1 open detail) | `SCHEMAS` doubles as the declaration: listing an extension grant (with a schema the server reads) declares that the client uses it. Unified Client lists `unified:offer_changed` and, when granted, `unified:admin`. §5.2 said `SCHEMAS` lists only unreadable grants; this widens it. |
| SC9.2-D3 | Querying an extension like a provider (§5.1 open detail) | `UNSUPPORTED`, as proposed. |
| SC9.2-D4 | Extension frames without the grant | A `SCHEMAS` or `ADMIN_REQUEST` from a session that was not granted it is malformed (`FAILURE MALFORMED`, the session ends), like any frame a session may not send. Without a session it is ignored. |
| SC9.2-D5 | How the version reaches non-administrators (Q-SC23 open detail) | `INFO` is open to every session that negotiated `unified:admin`. `SCHEMA` and `DIAGNOSTICS` need `admin`; `SET` and `RELOAD` need `admin.config`. |
| SC9.2-D6 | Revision for players without `admin`; read and write tiers | `0` in every result (the revision is configuration state). **Corrected 2026-12-14:** `SET`, `RELOAD` and the `WRITABLE` flag need `admin.config` **and** `admin` (§4.2). A player with `admin.config` alone is refused every gated op, so no write-only state exists, and no permission is granted implicitly. |
| SC9.2-D7 | Request order | Remembered id → its result, **re-authorized (corrected 2026-12-14)**: never applied again, but if the op's permission is gone now (`SCHEMA`/`DIAGNOSTICS`: `admin`; `SET`/`RELOAD`: both tiers) the answer is `DENIED` with revision 0 and no values, and a player without `admin` gets revision 0; `INFO` stays public; lower unremembered id → `INVALID` with new detail **5 `REQUEST_ID`**; request bucket or write slot → `BUSY` (not remembered: the same id may be retried); then no live configuration → `UNSUPPORTED_OPERATION`, permission → `DENIED`, key → `UNKNOWN_KEY`, type and range → `INVALID`, base revision → `CONFLICT`, apply. |
| SC9.2-D8 | Write slot | Only a `SET` or `RELOAD` that reached the live configuration (`OK` or `FAILED`) spends the one-per-second write slot; refusals spend only a request token. |
| SC9.2-D9 | `DIAGNOSTICS` result | Starts with `u8 kind` (the request's), then the list, so a result decodes without the request. |
| SC9.2-D10 | Global budgets | An `ADMIN_REQUEST` passes the endpoint's per-tick request and time budgets before decoding; over them it is decoded (≤ 256 bytes) only to echo its id in `BUSY`. |
| SC9.2-D11 | Writes and audit | `SET` and `RELOAD` go through the same `LiveConfig` as `/unified config set` and `/unified reload` (validation, atomic write, rollback); the audit line names the player and ends `via protocol`. |
| SC9.2-D12 | `OFFER_CHANGED` | Sent when the granted list changes (providers, or `unified:admin` attached or removed) **or, corrected 2026-12-14, when the limits the `WELCOME` advertises change** (`requests_per_second`, `burst`); server-only budgets (`requests_per_tick`, `max_tick_micros`) send nothing. At most once per second per session; a later change is flushed by a once-per-tick check that returns at once when nothing is pending. Sending it lets the invited `HELLO` through the tick-based HELLO throttle, so a renegotiation the server asked for is never dropped. |
| SC9.2-D13 | Integrated host | Offers `unified:admin` with `INFO` only (platform `unified:integrated`); every other op is `UNSUPPORTED_OPERATION`, since the host has no file to administer. |
| SC9.2-D14 | Schema entries | `SCHEMA` lists every key in registry order, 16 per page, with category `unified:general` or `unified:<section>`, `LIVE` on every key, `WRITABLE` only for `admin.config`, and `SENSITIVE` on `providers.shulker_summary`. Values carry the key's type and INT range; no ENUM key exists yet. |
| SC9.2-D15 | Checks and counters | Check ids are the `/unified validate` check names in lowercase id form (`unified:companion_endpoint`, …); counters are endpoint totals (`unified:sessions`, `unified:queries`, …), never per-player data. |

## 6. Protocol versioning and compatibility

**[Approved 2026-12-11]** (PO decision on protocol versioning, revising
Q-SC17):

1. **Before REL1** (the first public release), all protocol development
   stays under Protocol V1. No Protocol V2 is introduced to stay
   compatible with unpublished development builds. Compatibility with
   earlier development builds is desirable but not a release requirement.
2. **REL1 fixes the official V1 contract:** the frames, codes, statuses,
   limits and capability schemas shipped in that release.
3. **After REL1:**
   - backward-compatible extensions may stay within V1 (new frame codes,
     status or failure codes, capabilities and extension capabilities,
     each gated by negotiation as in §5.1);
   - a breaking change requires a new protocol version;
   - multi-version negotiation (highest common version) and independent
     capability schema negotiation stay.
4. Frames of the official contract never change shape; codes are never
   reused.
5. A frame or extension is used only in sessions that negotiated it.
6. An incompatible capability change increments its schema; servers keep
   the previous schema for at least one product release line.
7. A mismatch, timeout or unknown capability never affects vanilla
   gameplay or client-only features; lockstep client and server upgrades
   are never required for a backward-compatible change.

**[Proposed]** when a new protocol version is introduced, each product
supports the current and previous versions for the whole Minecraft release
line, and drops a version only with a new line, recorded in the changelog.

## 7. Unified Server Settings module (SC9.3)

Approved by the PO brief SC9.3 and its navigation addendum (2026-12-14)
and implemented in Unified Client (`unified.serversettings`). The seven
details the implementation had to decide were approved by the PO brief
SC9.3.1 (2026-12-14), the remote-disable rule with the correction in
§7.3; they are marked **[Approved 2026-12-14, SC9.3.1]**.

### 7.1 Placement

- Provider id `unified_server`, name key `unified_client.server.module`,
  `ModuleOrder.SERVER` (after QoL and Optimizations). Registered by the
  Fabric client bootstrap next to QoL and Optimizations; it reuses the
  shared workspace, components, footer and localization.
- Workspace pages, in one category (`server`): **Overview** and
  **Configuration**. **Updates** stays deferred to UPD2: no HTTP, download
  or manifest code exists.
- Opening the module negotiates the companion even when no Target Info
  feature wants it **[Approved 2026-12-14, SC9.3.1]**; closing the game, leaving the world or
  the end of the screen session ends that interest, as with Target Info.
- The module navigation (one module at a time, a contextual sidebar) is in
  [Settings integration §31](../architecture/unified-settings-integration.md).

### 7.2 Overview

States, all localized, from the client's own link state (§5.1):

| State | When |
| --- | --- |
| Not connected | No world |
| No companion | The server announced no Unified channel (a vanilla server, or Unified Client alone) |
| Negotiating | HELLO sent, no answer yet |
| No answer | The companion did not answer the handshake |
| Protocol mismatch | `VERSION_MISMATCH`: shows the server's range and this client's version |
| Session ended | The server ended the session (BYE) |
| Connected / Connected to the integrated host | A session |

For a session the page shows the negotiated protocol, request limits and
capabilities. Version information (`INFO`: product, platform, Minecraft,
protocol range) is public. An older companion that grants no `unified:admin`
says that version information and administration need a newer Unified
Server, and shows its session details only. Administrators also see the `DIAGNOSTICS` checks (pass, warn, fail)
and counters; a guest never does. A Refresh button re-reads everything.

### 7.3 Configuration

- Built from the typed `SCHEMA` pages, grouped into General, Providers,
  Limits and Diagnostics (category order from the schema). Booleans are
  On/Off buttons, enums cycle their choices, integers are text boxes.
- Access, from the server's answers only: guest (`SCHEMA` denied: no
  values), read (values, no controls), write (controls on entries with
  `WRITABLE`), nothing to administer (integrated host). The client never
  infers a permission; a control is not an authorization.
- Validation before submitting: digits only, within the schema range, an
  enum choice the schema lists. Invalid text blocks Apply and is named.
- A `SENSITIVE` entry shows the client's own warning. Today the registry
  marks exactly `providers.shulker_summary` (`ConfigKey.sensitive()`, §1);
  `AdminDesk` sends the flag in `SCHEMA` and the page shows the warning on
  that row. Verified end to end in SC9.3.1, over real TCP by
  `ServerSettingsUiScenario` (the SC9.3 report wrongly said no setting was
  sensitive; the code was already consistent). Turning `enabled`
  off shows the client's own warning that every session will end.
- **Apply** sends one `SET` per edited key, **in sequence** **[Approved 2026-12-14, SC9.3.1]**:
  each carries the revision the last confirmed write produced, the next
  waits for the answer and the one-write-per-second spacing. It is never
  presented as atomic. The report names the saved keys, the key that
  stopped it with its status (`CONFLICT`, `DENIED`, `INVALID`, `BUSY`,
  `FAILED`, `UNKNOWN_KEY`, `RESTART_REQUIRED`) and the keys never sent;
  outcomes are Saved, Partly saved, Not saved, Unknown (no answer within
  5 s).
- `BUSY` is retried once after 1.5 s **[Approved 2026-12-14, SC9.3.1]**, then reported.
  Apply and Reload reported it at once until 2026-12-30, when a real 1.21.11 server showed the difference; they now follow this
  rule. A refused write was never applied, so asking again cannot repeat a change.
- **Undo** discards unsaved edits only; saved values stay saved.
- **Reload** sends `RELOAD` and shows its result.
- After a write the schema is read again; a schema refresh never moves
  the revision a batch uses, so a concurrent change is a `CONFLICT`, never
  silently overwritten **[Approved 2026-12-14, SC9.3.1]**.
- While open the page follows permission changes: no frame announces a
  permission change, so the page learns it from its next answer (Apply,
  Reload, Refresh, or the schema reads after a write); it does not poll
  **[Approved 2026-12-14, SC9.3.1]**. A refused write is `DENIED`; revocation removes the
  values and keeps drafts unsent. It also follows provider and limit changes
  (`OFFER_CHANGED` renegotiation: a batch waits and continues), session
  replacement, and disconnects (drafts are kept, nothing is sent).
- **Disabling the companion remotely** **[Approved 2026-12-14, SC9.3.1]**, with the SC9.3.1
  correction: the server ends every session when `enabled` becomes false.
  - **Confirmed** only by an `OK` for this client's `SET enabled=false`,
    whether it arrives before the session ends or later as an answer
    correlated by request id. The page then says the server confirmed the
    companion is off and this session ended, and does not list `enabled`
    under "Saved" (its label would read backwards).
  - **Unknown** when the session ends while that `SET` is unanswered: a
    pending request followed by the end is not proof. The page says the
    session ended before the server answered and the companion may or may
    not be off. A late correlated `OK` then confirms it.
  - **Ended by the server:** an end with no such `SET` pending or
    confirmed (an administrator, the console, a restart) is shown as the
    "Session ended" state only, never as this client's change, even when
    another write of this client was pending.
  - Regression tests: `ServerSettingsModelTest`
    (`turningTheCompanionOffIsConfirmedOnlyWithEvidence`,
    `turningTheCompanionOffWithAResultIsConfirmed`,
    `aSessionEndedByTheServerIsNotThisClientsDisable`,
    `anUnrelatedPendingWriteWhenTheServerEndsTheSessionIsNotADisable`).

### 7.4 Labels and remote data

`unified_client.server.config.<key>`, `.category.<id>`, `.check.<ns>.<path>`,
`.counter.<ns>.<path>`, `.capability.<ns>.<path>` and
`.platform.<ns>.<path>` (the `:` of an id becomes `.`) in `en_us` and
`pt_br`. An unknown key or id is shown as its literal text. Every remote
value is bounded typed data or literal text: no markup, commands, links or
executable instructions from the server.

## 8. Update discovery (UPD1, UPD2)

### 8.1 Manifest (UPD1)

Implemented 2026-12-22 in [`libs/release`](../../libs/release) as release
infrastructure (PO brief "Pre-release Technical Preparation"); the details
below revise the 2026-12-11 draft and are **[Approved 2026-12-23, PO]**
(Q-UPD7).
Procedure, keys, evidence and the list of changes:
[release metadata](../development/release-metadata.md).

One file per product and channel, `<product>-<channel>.json`, plus a detached
`.sig`. Products are `unified-client` and `unified-server` (the universal
JAR, R4-S1). Channels are `stable`, `beta` and `alpha`; a manifest lists
its own channel and every more stable one. The files are hosted on the
project's official GitHub (approved direction, 2026-12-11) and attached to
each release, with one immutable `<product>-<version>.release.json` per
release (the same release object, on its own).

```json
{
  "format": 1,
  "product": "unified-server",
  "channel": "beta",
  "sequence": 12,
  "issued": "2027-01-10T12:00:00Z",
  "expires": "2027-07-09T12:00:00Z",
  "releases": [
    {
      "version": "26.3.1",
      "commit": "0123456789abcdef0123456789abcdef01234567",
      "java": 25,
      "protocol": {
        "min": 1,
        "max": 1
      },
      "notes": "https://github.com/brener-fregulia/Unified/releases/tag/server/v26.3.1",
      "artifacts": [
        {
          "file": "unified-server-26.3.1.jar",
          "url": "https://github.com/brener-fregulia/Unified/releases/download/server/v26.3.1/unified-server-26.3.1.jar",
          "size": 834677,
          "sha256": "96f9230db4be4cdd5e01b2bc7c485253385c8483dcb6936ab0e707bd65f13543",
          "platforms": {
            "fabric": [
              "26.3"
            ],
            "paper": [
              "26.3"
            ]
          }
        }
      ]
    },
    {
      "version": "26.4.0-beta.2",
      "commit": "0123456789abcdef0123456789abcdef01234567",
      "java": 25,
      "protocol": {
        "min": 1,
        "max": 1
      },
      "notes": "https://github.com/brener-fregulia/Unified/releases/tag/server/v26.4.0-beta.2",
      "artifacts": [
        {
          "file": "unified-server-26.4.0-beta.2.jar",
          "url": "https://github.com/brener-fregulia/Unified/releases/download/server/v26.4.0-beta.2/unified-server-26.4.0-beta.2.jar",
          "size": 834677,
          "sha256": "2486ed577590c2ee26ec3fa51c92749aafaac432c584d0674d3f265be39eabc4",
          "platforms": {
            "fabric": [
              "26.4",
              "26.4.1"
            ]
          }
        }
      ]
    }
  ]
}
```

(The committed test fixture; the hashes are not of real files.)

- `platforms` maps each platform of a file to the exact Minecraft releases
  validated there, build target first. The universal 26.4 server JAR lists
  Fabric only.
- The document has exactly one valid byte sequence. Unknown, missing,
  duplicate or reordered keys are rejected; a new key needs `format` 2.
- `url` and `notes` are derived from the compiled-in repository, product,
  version and file name; anything else is rejected.
- `expires` is at most 366 days after `issued`.
- The signature is Ed25519 over the exact bytes of the JSON file. At most two
  trusted public keys are compiled into each product. The private keys are
  kept offline and controlled by the maintainer; key rotation and revocation
  are explicit, published steps (approved direction, 2026-12-11). No
  production signing key exists.

### 8.2 The check (UPD2)

**[Approved 2026-12-23, PO]**, implemented the same day in
[`libs/updates`](../../libs/updates), one library for the client and both
server companions. Points marked **(default)** are engineering choices the
PO may change.

1. **Off until asked.** Automatic checks run only when the player turned
   them on (Q-UPD1): at most one per start and one per 24 h, counted over
   all channels, a failed one included. "Check now" is one explicit check,
   also while automatic checks are off. All work is on one background
   thread, created for the check.
2. **Request.** GET the manifest, then its signature: HTTPS only, no
   redirect, 5 s to connect, 10 s for both files together, 64 KiB maximum
   each, `User-Agent: Unified/<version>`, no other data. As with any
   request, GitHub sees the sender's IP address.
3. **Address (default).** `updates/<product>-<channel>.json` on the `main`
   branch of the project's repository, read from
   `raw.githubusercontent.com`; compiled in. A release asset cannot be this
   address: published releases become immutable (Q-UPD10), and a manifest is
   renewed without a release (Q-UPD8).
4. **Verify** the signature against a compiled-in trusted key. Then:
   - `format` must be 1;
   - `product` and `channel` must be the requested ones;
   - `expires` must be in the future;
   - `sequence` must be ≥ the stored highest;
   - the document must be in the canonical form of §8.1.

   On any failure: status "unknown", a debug log line, and no offer, not
   even an earlier one.
5. **Store** the highest sequence, the time and result of the last check and
   the last accepted files, in `config/unified_settings/updates/` (client),
   `config/unified-server-updates/` (Fabric) or the plugin's `updates/`
   folder (Paper). Stored files are verified again whenever they are read.
   They are a cache: never part of a configuration export.
6. **Offer** only a release that matches every field: product, build target
   equal to the installed version's (versions of different Minecraft targets
   have no order), platform, the running Minecraft release in that
   platform's list, Java ≤ the running one, the chosen channel or a more
   stable one, and a version greater than the installed one. Server
   companions also need a protocol range that includes the one they speak.
   Without a choice, the channel is the installed version's own (default).
7. **Client display.** Unified Settings Home has an "Updates" section: the
   installed version, the status, the latest applicable version, the time of
   the last check, "Check now", the automatic switch and the channel. While
   a newer version is known, the Home row in the sidebar carries a short
   mark; nothing is shown during play. The release page (`notes`) opens only
   through vanilla's link confirmation.
8. **Servers.** The key `updates.check` (BOOL, default `false`) runs the same
   check when a dedicated server starts, or when the key is turned on. The
   result is one log line and the `Updates:` line of `/unified status`, for
   administrators only. There is no command that starts a check (default). A
   client's integrated server never checks: the client has its own.
9. **A build without a trusted key**, as today, reports that it cannot
   verify releases and never makes a request.

Nothing from a Minecraft server ever reaches a client's update logic. No
file is downloaded, installed or replaced.

### 8.3 Deferred (UPD3, not specified)

User-authorized download: size-bounded streaming to `.part`, a SHA-256
check, a validated file name, a fixed staging folder outside `mods/` and
`plugins/`, and manual or launcher-driven replacement at the next start.
The previous JAR is kept. It needs its own approval (Q-UPD5).

## 9. Acceptance criteria

| Id | Criterion |
| --- | --- |
| AC-SC9-1 | Each key in §1 changes with `config set` without a restart, with the reach stated in §2.3 |
| AC-SC9-2 | Invalid input is refused with a reason; nothing is clamped live; the file and the running configuration are unchanged |
| AC-SC9-3 | Unknown keys and other content of the file survive a `set` |
| AC-SC9-4 | An injected write failure or apply failure leaves the previous file and configuration in place |
| AC-SC9-5 | A provider turned off is answered `UNSUPPORTED` on the next query of an existing session |
| AC-SC9-6 | A write without `admin.config` is refused on both platforms, including after a permission is revoked mid-session |
| AC-SC9-7 | Every applied change produces exactly one audit line |
| AC-SC9-8 | V1 interoperability vectors stay byte-identical; an extension (§5) is used only in sessions that negotiated it, and sessions without it behave exactly as plain V1 |
| AC-SC9-9 | Stale `SET` gets `CONFLICT`; a duplicate request id is not applied twice |
| AC-SC9-10 | No server field is rendered as anything but client-translated or raw literal text |
| AC-UPD-1 | A tampered manifest, a foreign key, an expired manifest or a lower sequence never produces an offer |
| AC-UPD-2 | An incompatible release (Minecraft, platform, product, Java, channel) is never offered, even when newer |
| AC-UPD-3 | With checks off, no network request is made; opening the settings makes none either |
| AC-UPD-4 | A slow, oversized, redirected or missing answer fails within the limits of §8.2 and offers nothing |
| AC-UPD-5 | No product JAR contains signing code or a private key |

**Result (2026-12-23).** Unit tests cover signatures, expiry, sequence and
rollback, targets, channels, sizes and redirects. In the game, with
disposable keys: the settings screen on 26.3 and 26.4 (AT2-SETTINGS), the
server switch over TCP on Fabric (both versions) and Paper 26.3
(AT3-FABRIC-TCP, AT3-PAPER-TCP-277), and the universal JAR on Fabric and
Paper (R4S1). Not tested: a real manifest on GitHub, which needs the
production key and a release.

AC-SC9-1 to AC-SC9-7 belong to SC9.1; their results are in
[architecture §15](../architecture/unified-server-companion.md#15-sc91-live-server-configuration-2026-12-11).
AC-SC9-6's "revoked mid-session" holds because every command checks the
permission when it runs; it is not tested on a real permission plugin
(manual QA).
