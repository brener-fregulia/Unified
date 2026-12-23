# Discovery: server administration, protocol evolution and update discovery (SC9-D)

Status labels follow [AGENTS.md](../../AGENTS.md#decision-status-labels).
Discovery of 2026-12-11 (brief "SC9-D — Unified Server Administration,
Protocol Evolution & Update Discovery"). Every recommendation was
**[Proposed]** when written. The implementation-ready contract is the
[specification](../specifications/unified-server-administration-v1.md).

**Decisions and revisions (2026-12-11, after this discovery):**
- The PO decided Q-SC14–Q-SC23 and the update-discovery direction (§15).
- **Protocol V1 until REL1.** All protocol work before the first public
  release stays under Protocol V1; no Protocol V2 is introduced to keep
  compatibility with unpublished development builds. After REL1,
  backward-compatible extensions may stay within V1 and only a breaking
  change needs a new version. Wherever §1, §4, §5 and §7 below say
  "Protocol V2" or "V2 frames", read "an additive V1 extension, negotiated
  per session" (spec §5–§6). The analysis itself is kept as written.
- **SC9.1 is implemented** (live configuration, Fabric and Paper); Q-SC21
  was investigated: Paper enables live for players who join afterwards (§4.1,
  [architecture §15](../architecture/unified-server-companion.md#15-sc91-live-server-configuration-2026-12-11)).

Evidence labels: **Verified** (read in code, bytecode or official
documentation, or run in an experiment), **Inferred** (reasoned from
verified facts, not run), **Proposed**, **Open**.

*(The feature freeze was revoked on 2026-12-11; scheduling now follows the
pre-release development policy in the roadmap.)* The feature freeze applied: every SC9 implementation milestone below is a
new feature and is **after the first release** unless the PO decides
otherwise (§12). Benchmark campaigns stay suspended; no timing was measured.

## Contents

1. [Summary](#1-summary)
2. [Method and experiments](#2-method-and-experiments)
3. [Current architecture audit](#3-current-architecture-audit)
4. [Live server configuration](#4-live-server-configuration)
5. [Unified Server Settings module](#5-unified-server-settings-module)
6. [Commands and permissions](#6-commands-and-permissions)
7. [Protocol evolution and compatibility](#7-protocol-evolution-and-compatibility)
8. [Threat model](#8-threat-model)
9. [Update distribution alternatives](#9-update-distribution-alternatives)
10. [Recommended secure update design](#10-recommended-secure-update-design)
11. [Privacy and networking](#11-privacy-and-networking)
12. [First-release scope versus deferred scope](#12-first-release-scope-versus-deferred-scope)
13. [Functional test strategy](#13-functional-test-strategy)
14. [Implementation milestones](#14-implementation-milestones)
15. [Decisions requiring the PO](#15-decisions-requiring-the-po)

## 1. Summary

- **Live configuration needs no wire change.** All eight current keys can
  change while the server runs. Six are trivial: two providers, two global
  budgets, the rejection log and, on Fabric, `enabled`. The two per-player
  limits apply to new sessions; existing sessions keep pacing by the
  limits their `WELCOME` advertised. The server enforces a lowered limit at
  once with `BUSY`. The work is server-side: an immutable configuration
  snapshot swapped on the server thread, strict validation, a file writer
  that keeps unknown keys, and rollback (§4).
- **Remote administration does need a new protocol version.** A V1 `QUERY`
  can only ask about a block or entity through a negotiated grant and
  carries no request data besides a revision (§3.1, F4). No capability can
  express "set this key". Protocol V2 adds frames; V1 frames stay
  byte-identical, and V1 clients and servers keep working (§7).
- **Capability changes during a session also need V2.** V1 has no
  server-to-client push and the client re-negotiates only on join (F5).
  In V1, a disabled provider is enforced at once by answering its grant
  `UNSUPPORTED`. A newly enabled provider reaches existing sessions only
  after reconnecting. Clients without a session pick up a live-enabled
  channel without reconnecting on Fabric (Verified, F7).
- **The V1 negotiation already picks the highest common protocol and
  degrades gracefully** (E1, E3, E5). Two gaps limit independent
  evolution:
  - a `WELCOME` cannot offer one capability in two schemas (E2);
  - `HELLO` carries no product version.

  V2 closes the first with an optional schema exchange. Product versions
  stay out of public frames (fingerprinting) and go only to administrators.
- **Paper cannot express "operator level 4"** (Verified: the API exposes
  only a yes/no operator flag). `unified.admin.config` should default to
  `false`, granted explicitly through the console or a permission plugin.
- **Updates:** notify first; download, staging and installation later or
  never. Authenticity comes from an Ed25519-signed manifest (JDK only, E6)
  whose public keys ship in the JARs. The manifest has an expiry date and
  a sequence number. Modrinth exposes SHA-1 and SHA-512 but no signatures.
  CurseForge needs an API key for every request, so it is unusable from
  distributed software. A Minecraft server never chooses a client's update
  source.

## 2. Method and experiments

Read: protocol specification and `libs/protocol` (negotiation, codec,
endpoint, admission, configuration, SC7 commands), `server/common`, both
adapters, `CompanionClient`, the Settings API (`client/common`), versioning
and release documents. Checked in bytecode: Fabric networking API 6.4.1
(`GlobalReceiverRegistry`, `ServerPlayNetworkAddon`), Paper API 26.3 build
273 (`ServerOperator`, `PermissionDefault`), Minecraft 26.3
`PermissionLevel`. Checked in official documentation (2026-12-11):
Modrinth API v2, CurseForge Core API, GitHub REST releases, rate limits,
artifact attestations and immutable releases, Paper `plugin.yml`.

Experiments: [`spikes/sc9d-protocol-updates/`](../../spikes/sc9d-protocol-updates/README.md),
run against the current protocol JAR (built from `6263c86`, the last
protocol change), JDK only, **correctness only**:

| Id | Question | Result (Verified) |
| --- | --- | --- |
| E1 | Does V1 negotiation pick the highest common version? | [1,2]×[1,1] → 1; [1,2]×[1,2] → 2; [2,3]×[1,1] → 0 (mismatch); [1,1]×[1,3] → 1 |
| E2 | Can a `WELCOME` offer one capability in two schemas? | No: rejected as `DUPLICATE` on construction and on decoding |
| E3 | What does a schema-1 client do with a schema-2 grant? | Keeps the session and the other capabilities; drops only that one. `WELCOME` 73 bytes |
| E4 | What does a V1 decoder do with future frame codes (0x20, 0x30, 0x31)? | Rejects `UNKNOWN_TYPE`; `CompanionClient` logs at debug and ignores the frame |
| E5 | Does a V2-capable `HELLO` still work with a V1 server? | `HELLO(1,2)` is 3 bytes, the same frame; a V1 server answers `WELCOME` with protocol 1 |
| E6 | Can the JDK alone sign and verify a manifest? | Ed25519: 64-byte signature, 44-byte encoded public key; tampered data and a foreign key fail |
| E7 | Is SHA-256 available without a dependency? | Yes (`MessageDigest`) |

## 3. Current architecture audit

### 3.1 Findings

| # | Area | Finding | Evidence |
| --- | --- | --- | --- |
| F1 | Negotiation | `Negotiation.chooseProtocol` picks the highest version in both ranges; both sides offer [1,1] today (`ProtocolLimits.PROTOCOL_VERSION`). A mismatch keeps the client client-only and gameplay unaffected | Verified, E1 |
| F2 | Version information | `HELLO` carries only a protocol range: no product, Minecraft or loader version. `WELCOME` carries the protocol, grants and limits | Verified, spec §3 |
| F3 | Capability schemas | One grant per capability id (duplicates rejected). The client keeps a grant only when it reads exactly that schema (`ClientSession`). So a server can offer one schema per capability, and an incompatible schema change silently drops the capability for older clients | Verified, E2, E3 |
| F4 | Request model | `QUERY` = request id, dimension, block or entity target, ≤ 8 grant items, each with only a known revision; serverbound frames ≤ 256 bytes. No field can carry a key or value. Administration cannot be a V1 capability | Verified, spec §3 |
| F5 | Server push | None in V1: `INVALIDATE` (0x20) is reserved and rejected. The client sends `HELLO` only from `IDLE` (join, or a late channel announcement). `BYE` or `NOT_NEGOTIATED` leaves it client-only until the next join | Verified, `ClientHandshake`, `CompanionClient` |
| F6 | Configuration lifetime | `CompanionConfig` is read once. `CompanionEndpoint` copies it into a final `ServerOffer` and fixed budgets. `ServerSession` builds its token bucket from the `WELCOME` limits. `CompanionServer` hands the same config to `VanillaTargetChecks`. No code path replaces any of them | Verified |
| F7 | Enabled flag | `enabled: false` registers no receiver, so the channel is never announced. Fabric: a receiver registered or unregistered later sends `minecraft:register` or `unregister` to every connected play connection, and the client starts its handshake when the channel appears while it is `IDLE`. Paper: not verified (no server JAR inspected) | Verified (Fabric networking 6.4.1 bytecode; `CompanionClient` line 110); Paper **Open** |
| F8 | Configuration file | Lenient on load: invalid values fall back or are clamped with a warning; unknown keys are warned about and ignored. Written only when missing (`toJson`, atomic move), so a rewrite today would drop unknown keys and formatting | Verified, `CompanionConfig` |
| F9 | SC7 commands | Shared, read-only `AdminCommand` (help, status, validate, stats, player). Registered even when disabled. Permission `unified.admin` (Paper `default: op`); Fabric `unified:admin` with fallback level 3 (Q-SC14 open). English output (Q-SC15 open) | Verified, architecture §13 |
| F10 | Paper permissions | `PermissionDefault` is `TRUE`, `FALSE`, `OP`, `NOT_OP`; the operator is only `isOp()`. There is no API for the operator level in `ops.json` | Verified (paper-api 26.3.build.273; Paper `plugin.yml` docs) |
| F11 | Fabric permissions | `PermissionPredicates.require(id, PermissionLevel)`. Minecraft 26.3 has `OWNERS` (level 4) | Verified |
| F12 | Integrated host | `IntegratedHost` uses `CompanionConfig.defaults()` without a file; the owner is always answered. Nothing to administer remotely: LAN guests get no channel | Verified, architecture §14.2 |
| F13 | Settings | Components register an `UnifiedSettingsProvider` at bootstrap. The registry closes when the workspace first opens. Each screen session creates a `SettingsWorkspace` with `features()`, a panel per feature, save-failure Retry and Undo, and search. A third module fits without changing the framework | Verified, `client/common` |
| F14 | Versions and releases | One version per product (`MC.MINOR.REVISION[-pre]`). Tags are namespaced; published versions are immutable. No machine-readable release metadata, update check or download code exists. Distribution channels besides GitHub are open (Q-REL3); R4 plans universal client and server JARs (artifact *profile* matters to updates) | Verified, versioning, release plan |

### 3.2 Reuse, extension, revision

| Reuse unchanged | Extend | Previous decisions to revisit (PO) |
| --- | --- | --- |
| Codec primitives, limits, admission before decoding, per-session buckets, HELLO throttle, `RequestTracker`, `AdminCommand` read-only subcommands, `CompanionDiagnostics`, the Settings workspace, the translation infrastructure, the packaging guard | `CompanionConfig`: key registry, strict mode, tree-preserving writer. `CompanionEndpoint`: replaceable snapshot, admin frames. `ClientHandshake`: re-negotiation on `OFFER_CHANGED`. Protocol: V2 frames. `AdminCommand`: `config` and `reload` | Q-SC11 "read once, never rewritten" (§4). The INVALIDATE deferral, partly covered by `OFFER_CHANGED` (§7). SC7 "no write command". Q-SC14 (fallback level) and Q-SC15 (language) become more pressing with write access |

## 4. Live server configuration

### 4.1 Per-key analysis

| Key | Live? | Effect when changed (Proposed) |
| --- | --- | --- |
| `enabled` | Fabric: yes. Paper: **restart required until verified** (Q-SC21). *Investigated 2026-12-11: live on Paper too; Paper announces the channel at join only, so connected players reconnect* | `true→false`: unregister the receiver (clients' `canSend` becomes false), drop every session; diagnostics stay. `false→true`: register the receiver; Fabric announces the channel and `IDLE` clients negotiate without reconnecting |
| `providers.trial_spawner_cooldown`, `providers.shulker_summary` | Yes | Off: the grant is answered `UNSUPPORTED` from the next query (session grants are only an index table; authority is the live snapshot). On: offered to new `WELCOME`s; V2 sessions receive `OFFER_CHANGED`; V1 sessions after reconnecting. Turning Shulker on remotely logs the SC8 security notice again |
| `limits.requests_per_second`, `limits.burst` | Yes | New sessions advertise and use the new values. Existing sessions: buckets are rebuilt with the new values (a lowered limit is enforced at once with `BUSY`, which V1 clients already honour); V2 sessions are told through `OFFER_CHANGED` |
| `limits.requests_per_tick`, `limits.max_tick_micros` | Yes | Global budgets replaced at the start of the next tick |
| `diagnostics.log_rejections` | Yes | `RateLimitedLog` switch replaced |

A provider disabled live is never reachable through an old grant: the
query path reads the current snapshot, not the session's copy. **Choice
for the status [Proposed]:** `UNSUPPORTED`, not `DENIED`. Both make the
client stop asking for that target this session (Verified,
`ServerCooldowns`, `ServerShulkerSummaries`). `DENIED` also makes the SC8
client hide its last-seen snapshot of that box, which is wrong for "the
administrator turned the feature off". This extends V1's `UNSUPPORTED`
from "index not negotiated" to "no longer offered". It is a specification
change, not a wire change (Q-SC18).

### 4.2 Lifecycle (Proposed)

One code path for `config set`, `reload` and a remote `SET`:

1. **Parse and validate strictly.** Unlike start-up, a live change rejects
   unknown keys, wrong types, fractions and out-of-range values with a
   reason. Nothing is clamped.
2. **Build the candidate** snapshot (immutable record) and a new revision.
3. **Persist atomically.** Edit the parsed JSON tree, preserving unknown
   keys and other sections. Write `config.json.tmp` and force it to disk,
   keep the previous file as `config.json.bak`, then atomically move the
   temporary file into place. On failure nothing changed: report and stop.
4. **Apply on the server thread** at the next tick boundary: swap the
   snapshot reference, then run side effects (channel registration,
   bucket rebuild, `OFFER_CHANGED`, notices).
5. **Roll back** if step 4 throws: restore the previous snapshot and
   `config.json.bak`, report `FAILED`, log a warning.
6. **Audit**: one log line per applied change (§6.4).

`/unified reload` re-reads the file with the same strict rules. An invalid
file keeps the running configuration and lists every problem. Start-up
keeps its lenient behaviour, so a bad edit never stops a server. No file
watcher: an external edit applies only on `reload`.

### 4.3 Capability updates without reconnecting

- **V1 clients:** only removal is immediate (`UNSUPPORTED`). Additions
  need a reconnect. A client that had no session (companion disabled at
  join) negotiates as soon as Fabric announces the channel.
- **V2 clients:** `OFFER_CHANGED` (no fields) asks the client to send a
  fresh `HELLO`. The existing HELLO throttle (1 per second) bounds the
  cost. The server sends it at most once per second per session.

### 4.4 Diagnostics while disabled

Already true for SC7 commands (F9). Remote diagnostics need a session, and
a disabled companion has no channel, so **remote** Overview and Diagnostics
are unavailable while disabled. Console and in-game commands keep working.
Re-enabling remotely is therefore impossible by design. The server
administrator re-enables it with `/unified config set enabled true`.

## 5. Unified Server Settings module

### 5.1 Structure

A third `UnifiedSettingsProvider`, `unified_server`, registered by the
client bootstrap after QoL and Optimizations. It provides a
`SettingsWorkspace` whose features are pages, built from the current
connection state at `opened()`. No new Settings framework: pages use the
existing panel, rows, footer messages and Retry/Undo.

| Proposed page | Content |
| --- | --- |
| Overview | Connection state, negotiated protocol, usable capabilities; for administrators the companion product, platform and Minecraft version |
| Providers | One switch per provider key from the server's schema |
| Limits | Numeric rows from the schema |
| Diagnostics | `status`, `validate` and `stats` lines (administrators) |
| Updates | Client update status; the server's own update status for administrators (§10) |

**First SC9 version, simplified [Proposed]:** three pages:
- **Overview** (Overview plus the read-only Diagnostics summary);
- **Configuration** (Providers and Limits generated from the schema, grouped by its categories);
- **Updates** (only once UPD2 exists).

### 5.2 Behaviour by situation

| Situation | Module shows | Editable |
| --- | --- | --- |
| Disconnected (title screen) | "Not connected to a server" and the client's protocol range | No |
| Singleplayer | "Integrated server": the host answers the owner (SC8); providers follow the client's own Target Info settings | No server settings (nothing to administer) |
| LAN host | Same as singleplayer; guests are not served by the host | No |
| LAN guest | As a remote server, by what the host runs (usually "no companion") | No |
| Remote server without companion | "No Unified Server companion"; client-only features work | No |
| Compatible companion | Protocol, capabilities in use | Configuration only with permission |
| Partially compatible | Usable capabilities, plus the companion's other capabilities listed as "not supported by this client version" (V2 schema exchange; V1: not knowable) | As above |
| Incompatible protocol | "Companion speaks protocol a–b; this client speaks c–d"; gameplay unaffected | No |
| Read-only player | Overview only; no values beyond the public `WELCOME` content | No |
| Authorized administrator | All pages; controls from the schema; writes confirmed by the server | Yes, server-checked per request |

Disabled controls are presentation only. The server authorizes every
read and write (§6).

### 5.3 Server-driven schema

A small, versioned schema in an admin result (spec §5.4). Each entry
carries:
- a stable key;
- a type (`BOOL`, `INT`, `ENUM`) and its effective value;
- the range or up to 8 choice ids;
- a category id;
- flags: writable for this player, applies live or needs a restart, administrator-only.

**No free text, markup, URLs or code** cross the wire. The client labels a
key with its own translation (`unified_client.server.config.<key>`) when it
knows the key. Otherwise it shows the raw key, with generic controls by
type. So a newer server's keys work in an older client without being
hardcoded, and a server can never inject UI text.

## 6. Commands and permissions

### 6.1 Commands (Proposed)

| Command | Permission | Notes |
| --- | --- | --- |
| `/unified config` | `admin` | Every key, value, source (file/default), live or restart |
| `/unified config get <key>` | `admin` | One key |
| `/unified config set <key> <value>` | `admin.config` | Lifecycle §4.2; completions from the key registry |
| `/unified reload` | `admin.config` | Strict reload |
| Existing `help`, `status`, `validate`, `stats`, `player` | `admin` | Unchanged; `status` gains the configuration revision |

### 6.2 Permission model

| Tier | Fabric | Paper |
| --- | --- | --- |
| Public | none: the `WELCOME` content (protocol, capabilities, player limits) | same |
| Diagnostics and configuration read | `unified:admin`, fallback level 3 (Q-SC14 unchanged) | `unified.admin`, `default: op` (unchanged) |
| Configuration write and reload | `unified:admin.config`, fallback level 4 (`PermissionLevel.OWNERS`) | `unified.admin.config`, **`default: false`** [Proposed]: Bukkit has no level 4 (F10), and `op` would grant every operator. Granted to the console implicitly, otherwise through LuckPerms or any permission plugin |

Permissions are checked **per request, at the time of the request**, on
the server thread, through the platform's own check. A grant or revocation
during a session applies to the next request; the client's view is only a
hint refreshed with each schema fetch.

### 6.3 Abuse handling

- **Unauthorized:** `DENIED`, no values. A non-administrator's
  configuration request costs one permission check.
- **Malformed:** the existing `MALFORMED` path and session closing after
  repeated failures.
- **Rate:** a separate per-session admin bucket (2/s, burst 4) and at most
  1 write per second. Admin frames are charged to the time budget. Admission
  before decoding still applies (first byte).
- **Duplicates and replays:** admin request ids increase per session. The
  server keeps the last 16 ids with their results and answers a duplicate
  from that memory without applying it again. Frames are bound to the
  player's authenticated connection and the session dies with it, so
  there is nothing to replay across sessions.
- **Concurrent administrators:** `SET` carries the revision it was based
  on; a stale revision gets `CONFLICT` and the current revision. Console and
  commands bump the revision too.
- **Disconnect:** the session and its pending admin state are dropped. A
  write already applied stays applied; the reconnecting administrator sees
  the new revision.

### 6.4 Audit

One `INFO` line per applied change, for example:

```text
Unified Server configuration revision 7: providers.shulker_summary false -> true by Steve (uuid) via settings
```

The source is `console`, `command` or `settings`. Refusals are logged as
`WARN`, rate-limited. There is no separate audit file (Q-SC20).

## 7. Protocol evolution and compatibility

### 7.1 Terms

| Term | Where it lives |
| --- | --- |
| Minecraft version | The connection itself (vanilla, or a translation proxy) |
| Unified product version | Each JAR's metadata; not on the wire in V1; V2: admin-only `INFO` |
| Supported protocol versions | `HELLO` and the server's offer range |
| Negotiated protocol | `WELCOME.protocol` |
| Capability id | `grant.id` |
| Capability schema | `grant.schema`; V2 adds an optional exchange of supported schemas |

### 7.2 Does V1 satisfy the requirements?

**Mostly, by design.** It picks the highest common protocol (E1). A
mismatch or timeout leaves gameplay untouched, and unknown capabilities and
schemas are ignored per capability (E3). New frame types are harmless to
V1 peers (E4). What V1 cannot do: offer two schemas of one capability (E2),
push changes (F5), carry administration (F4).

### 7.3 Proposal: Protocol V2, additive only (superseded 2026-12-11: additive V1 extensions)

*Revised:* the rules below still apply, but to V1 extensions gated by
per-session negotiation (extension capabilities in `WELCOME`, spec §5.1)
instead of a protocol number 2. Rule 3 becomes "a peer uses an extension
only in a session that negotiated it"; rule 4 applies when a breaking
change after REL1 introduces a new version.

Rules (Proposed; the spec §6 states them as commitments):

1. A frame defined in an earlier version never changes shape. `HELLO`,
   `WELCOME`, `VERSION_MISMATCH`, `QUERY`, `RESULT`, `BUSY`, `FAILURE` and
   `BYE` stay byte-identical in V2.
2. A version only **adds** frame codes, status and failure codes, and admin
   operations. Codes are never reused.
3. A peer sends a frame only if the negotiated protocol defines it. A V2
   server never sends V2 frames to a V1 session; a V2 client never sends
   them after `WELCOME(1)`.
4. Both sides support **the current and the previous protocol** while the
   Minecraft release line stays the same. Support for a version is
   dropped only with a new Minecraft line, announced in the changelog.
5. A capability's schema is incremented on any incompatible change.
   Servers keep answering the previous schema for one product release line
   (V2 schema exchange).

New in V2:
- `OFFER_CHANGED` (0x21);
- `SCHEMAS` (0x22, client→server, optional; the schemas the client reads per capability), answered by a fresh `WELCOME` that picks the best common schema per capability;
- `ADMIN_REQUEST` (0x30) and `ADMIN_RESULT` (0x31), with the operations `INFO`, `SCHEMA`, `GET`, `SET`, `RELOAD` and `DIAGNOSTICS`.

Byte layouts are in spec §5.

**Same channel, not a new one [Proposed].** Reusing `unified:companion`
keeps one negotiation, admission before decoding, the HELLO throttle and
the budgets. A second channel would duplicate them and be announced to
every player anyway (Fabric global receivers).

### 7.4 Compatibility matrix

| Client | Server | Result |
| --- | --- | --- |
| V1 (today) | V1 | As today |
| V1 | V2 | `WELCOME(1)`; queries work. No admin, no `OFFER_CHANGED` (reconnect to pick up new providers). Schema-2-only capabilities are dropped for that client unless the server still offers schema 1 |
| V2 | V1 | `HELLO(1,2)` → `WELCOME(1)` (E5); the Settings module shows the companion as "administration not supported by this server version" |
| V2 | V2 | Everything |
| V3 later | V2 | `WELCOME(2)` while V3 still supports 2 (rule 4) |
| Any | No companion or mismatch | Client-only; gameplay unaffected |
| Unknown capability or schema | any | Dropped per capability; the session continues |
| Admin request to an older server | V1 | Never sent (rule 3); UI explains |

### 7.5 Migration

*Revised 2026-12-11:* read "V2" below as "V1 extensions" and "offer
[1,2]" as "offer 1 with extension capabilities"; V1 is not removed
(spec §6).

1. SC9.1: live configuration on the server, no wire change (implemented).
2. SC9.2: V2 frames in `libs/protocol` with V1 interoperability vectors
   kept; both sides offer [1,2].
3. SC9.3: administration and the Settings module over V2.
4. Remove V1 only with a later Minecraft line (rule 4), with its own
   decision.

## 8. Threat model

| Threat | Mitigation (Proposed) |
| --- | --- |
| Ordinary player reads or changes configuration | Per-request server permission check; `DENIED` without values; nothing beyond the `WELCOME` content for the public tier |
| Permission revoked mid-session | Checked per request; no cached authorization |
| Disabled provider still reachable | The query path reads the live snapshot; the grant is answered `UNSUPPORTED` |
| Admin spam or a write storm | Separate bucket, 1 write per second, admission before decoding, time budget |
| Duplicate or replayed request | Per-session id memory (16) and connection-bound sessions |
| Lost update between two admins | Expected revision and `CONFLICT` |
| Corrupt config after a crash mid-write | Temporary file, force to disk, atomic move, `.bak`; lenient start-up as before |
| Invalid value applied | Strict validation; rollback on apply failure |
| Server injects UI text, markup, links or code | Schema without free text; labels are client translations; no URLs from servers |
| Server pushes an "update" or chooses the client's update source | Not possible: the update source is compiled into the client; no frame carries URLs or binaries |
| Version fingerprinting of servers | The product version only goes to administrators (`INFO`) |
| Compromised download host or mirror | Signed manifest; a checksum from the same host is not trusted alone |
| Rollback or freeze attack (old valid manifest) | Monotonic sequence remembered locally; expiry date |
| Signing-key compromise | Offline key; two trusted keys per release for rotation; expiry limits exposure; revocation by a client release |
| Malicious artifact name or path | File names from the manifest are validated (`[A-Za-z0-9._+-]`, `.jar`, no separators); staging directory fixed by the client |
| Oversized or interrupted download | Size from the manifest is enforced while streaming; `.part` file, SHA-256 checked before use; deleted on mismatch |

## 9. Update distribution alternatives

| Source | Facts (Verified 2026-12-11, official docs) | Fit |
| --- | --- | --- |
| GitHub Releases | `/releases/latest` returns the newest non-draft, non-prerelease. Assets have a `digest` field. Unauthenticated REST limit: 60 requests per hour per IP. Immutable releases protect assets and the tag and create a release attestation. Artifact attestations are verified with `gh attestation verify` | The canonical source. The REST limit and per-IP accounting argue against querying the API from every game; static files avoid it |
| Modrinth | Version list filterable by `loaders`, `game_versions` and `featured`; `version_type` is `release`, `beta` or `alpha`. File hashes are SHA-1 and SHA-512 only. No token for public reads; a unique `User-Agent` is required; 300 requests per minute per IP. No file signing documented | A possible channel (Q-REL3). Its hashes come from the same host, so not authenticity; the Modrinth App updates its users itself |
| CurseForge | Every Core API operation requires an `x-api-key`. Hashes: SHA-1 and MD5. Keys for non-game-developers by application | Unusable for checks from distributed software: a key would be embedded (AGENTS diagnostics rule). Players using the CurseForge app are updated by it |
| Own static manifest | Signed JSON on GitHub Pages (RM1 site) and attached to each release | Recommended: no API limits, one small cached file, signature independent of the host |

## 10. Recommended secure update design

### 10.1 Stages

| Stage | Proposal |
| --- | --- |
| 1. Availability notification | **UPD2**, after the first release: client and (opt-in) server companion check a signed manifest; Settings "Updates" page and an administrator log line |
| 2. User-authorized download | **Deferred (UPD3)**: verified download into a staging folder, never into `mods/` or `plugins/` |
| 3. Staged installation | **Deferred (UPD3)**: applied by the person (or the launcher) at the next restart; previous JAR kept |
| 4. Automatic installation | **Not recommended**: conflicts with launchers and package managers, and Windows locks loaded JARs |

### 10.2 Compatibility selection

A release candidate is offered only if **every** field matches the running
installation: product, artifact role, distribution profile, Minecraft
version, platform and loader, Java version, release channel and protocol
compatibility with the server it is used with (server updates only). The
channel must be the user's channel or a more stable one. The ordering is
the versioning policy's own, and a higher version that does not match is
never offered (no "newest number wins").

### 10.3 Authenticity

- **Manifest per product and channel**, signed with Ed25519 (JDK, no
  dependency, E6), detached signature file.
- **Trusted keys:** two public keys compiled into each JAR (current and
  next). The private key is offline, held by the PO (Q-UPD4).
- **Freshness:** the manifest carries `sequence` (monotonic) and `expires`.
  The client remembers the highest sequence seen and rejects lower ones
  (rollback). An expired manifest yields "update status unknown", never an
  offer.
- **Artifacts:** size and SHA-256 come from the signed manifest. GitHub's
  `digest`, Modrinth's SHA-512 and attestations are supplementary checks
  for people and CI.
- **Rotation:** a release that adds the next key and later drops the old
  one. A compromised key is removed by a client release; expiry bounds how
  long older clients can be misled.

### 10.4 Installation analysis (for UPD3, not now)

- **Windows:** a JVM keeps its mod JARs open, so they cannot be replaced
  or deleted while the game or server runs (Inferred; to verify on Windows).
  Replacement needs the next start, handled by the person or the launcher.
  No helper process is spawned.
- **Launchers:** Prism Launcher, the Modrinth App and the CurseForge app
  manage the `mods/` folder. Unified must not write there. Detection of a
  managed instance (Q-UPD6) would only change the wording ("update through
  your launcher").
- **Servers:** package-managed or containerized servers are common. The
  companion never replaces its own JAR or restarts the server. A staged
  server download, if ever approved, needs `unified.admin.update` (Paper
  `default: false`), is requested from the console or by an authorized
  administrator, and is never triggered by a client command alone.
- **No lockstep upgrades:** clients and servers update independently
  within the protocol support window (§7.3 rule 4).

## 11. Privacy and networking

| Item | Proposal |
| --- | --- |
| Endpoints | `https://<website host>/updates/v1/<product>-<channel>.json` and `.sig` (host decided in RM1, Q-REL7); fallback to the same files attached to the latest GitHub Release |
| Frequency | At most once per game start and per 24 hours, cached on disk (manifest and signature); server companions once per 24 hours |
| Timeouts | 5 s connect, 10 s total, 64 KiB maximum manifest; a background thread; never blocks start-up or gameplay |
| Failure | Silent except a debug log line; status "unknown"; retry at the next start |
| Data sent | A plain HTTPS GET with `User-Agent: Unified/<version>`. No identifiers, settings, world, server or player data. The host sees the IP address and the version |
| Controls | Client: "Check for updates" switch and a "Check now" button on the Updates page. Server: `updates.check` key. **Default: Q-UPD1** (recommended off for servers; the client default is the PO's choice) |
| Offline | Gameplay never depends on it |

No telemetry, no analytics, no player information, no remote Minecraft
server involvement.

## 12. First-release scope versus deferred scope

| Item | Recommendation |
| --- | --- |
| SC9.1–SC9.3 (live configuration, V2, remote administration) | **After the first release** (feature freeze). SC9.1 is the most valuable and smallest. *Decided 2026-12-11: SC9.1 is an approved operational exception and ships in the first release; SC9.2 and SC9.3 after it*  *Superseded 2026-12-14: SC9.2 (2026-12-13) and SC9.3 (2026-12-14) were approved before REL1 under the pre-release development policy, under Protocol V1.* |
| Protocol commitments (§7.3 rules) | Approve now as documentation, so the first release's protocol has a stated support policy |
| Release metadata (UPD1): immutable GitHub releases, SHA-256 in release notes, artifact attestations, the signed manifest's format and offline key | Release infrastructure, allowed under the freeze; PO decision whether it is in REL1 (Q-UPD2). *Decided: before the first release* |
| Update notification (UPD2) | After the first release (a new feature) |
| Download and staging (UPD3) | Deferred |
| Automatic installation (UPD4) | Not planned |
| NeoForge adapter | With R4 |

## 13. Functional test strategy

- **`libs/protocol` unit tests:**
  - key registry;
  - strict versus lenient parsing;
  - tree-preserving writer (unknown keys, order);
  - atomic write with injected failures (temporary write, move, apply);
  - rollback and `.bak` restore;
  - revisions and `CONFLICT`;
  - duplicate admin request ids;
  - per-request permission through a fake `Platform`;
  - `UNSUPPORTED` after a live provider disable;
  - admin rate limits.
- **Codec and interoperability:** V2 frame vectors; size limits; V1 vectors
  unchanged; V1 client × V2 server and V2 client × V1 server through
  `ClientHandshake` and `Negotiation` (as E1–E5).
- **Fabric headless game tests** (no graphics): `config`, `set`, `reload`
  and permission levels 3 and 4; live enable and disable with fake players;
  provider off mid-session.
- **Paper unit tests** with the existing mocks; live channel registration
  only once verified (Q-SC21).
- **Client unit tests:** the schema-driven controls (unknown keys,
  read-only flags), the state table §5.2, the manifest verifier
  (signature, expiry, sequence, compatibility selection, file names, size).
- **Manual QA:** real-network administration stays blocked on the EULA
  rule (BL-SC1).
- **No benchmarks.**

## 14. Implementation milestones

| Milestone | Scope | Depends on |
| --- | --- | --- |
| SC9.1 | Live configuration on Fabric and Paper: key registry, strict validation, atomic persistence, rollback, `config`/`get`/`set`/`reload`, `unified.admin.config`, audit, `UNSUPPORTED` for disabled providers. **Implemented 2026-12-11** | Q-SC16–Q-SC21 |
| SC9.2 | Protocol V1 extensions (revised 2026-12-11): `OFFER_CHANGED`, `SCHEMAS`, admin frames in `libs/protocol`, each gated by an extension capability; client re-negotiation. After the first release | SC9.1; Q-SC17 |
| SC9.3 | Remote administration and the Unified Server Settings module (Overview, Configuration) | SC9.2 |
| SC9.4 | NeoForge server adapter for the above | R4 |
| UPD1 | Release metadata: immutable releases, attestations, manifest format, offline key and signing procedure | Q-UPD2, Q-UPD4 |
| UPD2 | Update notification (client, opt-in server) and the Updates page | UPD1, RM1 host |
| UPD3 | User-authorized download and staging | UPD2, separate approval |

## 15. Decisions requiring the PO

**Decided 2026-12-11** (PO brief SC9.1, which listed them "for
ratification" and authorized the SC9.1 implementation on that basis; and
the PO decision on protocol versioning). The original recommendation is
kept in the third column.

| Id | Question | Recommendation (SC9-D) | Decision (2026-12-11) |
| --- | --- | --- | --- |
| Q-SC14 | Fabric fallback level for diagnostics | Keep level 3 | **[Approved]** level 3 (`PermissionLevel.ADMINS`) |
| Q-SC15 | Command output language | Keep English | **[Approved]** commands stay English |
| Q-SC16 | Live configuration replaces Q-SC11's "read once, written only when missing" | Approve, with lenient start-up kept | **[Approved]**; implemented in SC9.1 |
| Q-SC17 | Protocol V2 as additive frames on the same channel, with the support policy §7.3 | Approve | **[Approved, revised]** additive evolution with multi-version and independent schema negotiation; **no V2 before REL1**; after REL1 compatible extensions stay in V1 and breaking changes need a new version (spec §6) |
| Q-SC18 | A provider disabled live answers `UNSUPPORTED` (spec wording change, no wire change) | Approve | **[Approved]**; explicit denial stays `DENIED`; authoritative cached data must not be confused with locally observed data. Implemented |
| Q-SC19 | Paper `unified.admin.config` `default: false`; Fabric fallback level 4 | Approve | **[Approved]**; implemented |
| Q-SC20 | Audit to the server log only (no separate file) | Approve | **[Approved]**; implemented |
| Q-SC21 | Paper live `enabled` toggling: restart required until verified on a real Paper server | Approve | **[Approved as an investigation]**: investigate live activation before accepting a restart. Result: live, reaching players who join afterwards (architecture §15) |
| Q-SC22 | Settings module simplified to Overview, Configuration and later Updates | Approve | **[Approved]** three pages (SC9.3; placed before REL1 on 2026-12-14, Updates with UPD2) |
| Q-SC23 | Product version visible only to administrators | Approve | **[Approved, changed]** the product version is exposed to connected Unified clients; sensitive diagnostics stay restricted to administrators |
| Q-UPD1 | Update-check defaults (client and server) | Server off; client: PO's choice (opt-in is the privacy-preserving default) | **[Approved]** client checks opt-in; server checks off by default |
| Q-UPD2 | UPD1 release metadata in the first release | Yes, as release infrastructure | **[Approved]** UPD1 before the first release |
| Q-UPD3 | Manifest host (GitHub Pages site and release assets) | Approve; depends on Q-REL7 | **[Approved]** manifests hosted on the official GitHub |
| Q-UPD4 | Who holds the offline signing key and where signing runs (local, not CI) | PO | **[Approved]** offline private keys controlled by the maintainer; explicit key rotation and revocation. No production key generated yet |
| Q-UPD5 | Download and staging (UPD3) ever, and for which products | Defer | **[Deferred]** download and installation |
| Q-UPD6 | Detect launcher-managed instances only to adjust wording | Approve for UPD2 | [Open] (UPD2, after the release) |
| Q-UPD7–Q-UPD10 | Manifest format details, validity, key creation date, GitHub immutable releases (2026-12-22) | [Release metadata §8](../development/release-metadata.md#8-decisions) | **[Approved 2026-12-23]** |

Related open questions unchanged: Q-REL3, Q-REL5, Q-REL7. SC9.4 (NeoForge)
belongs to R4. The next milestone after SC9.1 is LA1, pending explicit
authorization.
