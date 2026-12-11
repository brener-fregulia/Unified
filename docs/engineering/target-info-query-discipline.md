# Target Info query discipline: asking the server only when it matters (SC8.1, TI-D2)

**Question.** How does Target Info keep the optional server companion
from becoming background traffic, and how should future providers keep
it that way?

**Answer.** A query leaves only for the target under the crosshair, only
while the overlay is drawn, only for a capability the session negotiated,
and only when the cached answer has expired. Ordinary blocks, entities and
idle spawners send nothing. A request the connection did not accept is
never recorded. Countdowns travel as one snapshot that the client counts
down itself, so there is no polling. Future providers follow the same
rules (TI-D2).

| Item | Value |
| --- | --- |
| Kind | **Functional test results** (query counts by scene) plus **theoretical analysis** (TI-D2 sizes and refresh policy). No timing was measured. |
| Source commits | `2cf5398` (SC8.1 fix and tests), TI-D2 discovery |
| Versions | Minecraft 26.3; Unified Client and companions `26.3.0-alpha.1-SNAPSHOT`; Protocol V1 |
| Method | `TargetInfoGameTest` counts the frames `CompanionLink` hands to Fabric's channel (development accessors), separating HELLO (control) from QUERY (data); `CompanionLinkTest` drives the link with a fake transport and clock |
| Environment | Client game test on the CachyOS desktop, one instance, 30 FPS cap; unit tests on JDK 25. Counts do not depend on hardware |
| Sample | One run per scene; each counting window is 60 ticks (3 s) |
| Original record | [Architecture §14.7](../architecture/unified-server-companion.md#147-sc81-bug-sc8-01-paper-never-answered-2026-12-11), [TI-D2 §6](../discovery/target-info-provider-discovery-ti-d2.md#6-network-efficiency) |

## What the tests show (Functional test result)

| Situation | QUERY frames |
| --- | --- |
| Stone, dirt, grass, oak log, chest, a pig, a trial spawner outside cooldown | 0 |
| Every scene without a companion | 0, and no HELLO |
| HUD hidden, a screen open, Target Info off, block details off | 0 |
| Cooling trial spawner, 3 s (TTL 10 s) | 1 |
| Filled Shulker Box, 3 s (TTL 1 s, revisioned) | 3 |
| Requests waiting for one target | at most 1 |
| No session, no grant, BUSY, rate limit, unsendable or failing channel | 0 (unit) |

Limitations: these counts cover the tested scenes on the integrated host
and in unit tests. A window of 3 s shows the TTL logic, not long-run rates.

**Manual result (PO, 2026-12-11):** Shulker Summary worked on a real
Paper server after SC8.1. The rest of
[SC8.1-01](../qa/pending-manual-tests.md#integrated-server-data-and-shulker-summary-sc8--high-priority)
remains pending, and the automated Paper runtime scenario is still blocked
on the EULA. The manual observation supplies no query counts.

## The bug that made this visible

On Paper the client never received WELCOME. It had sent HELLO before
registering its own channel, so Paper dropped the reply. The counters
added for the fix also exposed an older weakness. Before SC8.1, a query
that the transport skipped still counted as pending, so one Target Info
line could wait two seconds for an answer to a request that had never
left. Now a request counts as dispatched only when the channel took it.

## Rules for future providers (Theoretical analysis, [Proposed])

- **Static values** (an animal's owner): cache for the session and
  re-check on a long TTL with a revision. An unchanged re-check costs the
  frame only.
- **Countdowns** (cooking, growth, conversion): one `TimedSnapshot`
  (≤ 15 bytes); re-query on TTL, on `ELAPSED`, or when the client sees the
  state change; never per frame.
- **Counters** (bee occupants, comparator output): a short TTL plus a
  revision.
- **Batch per target:** one QUERY can carry up to 8 capabilities for the
  same target.
- **Client predicates first:** an untamed animal never asks for an owner,
  and an unlit furnace never asks for progress.
- **Client-synced data never goes through the companion.** Villager level,
  horse stats and armor are already on the client.

The estimated payloads are ≤ 35 bytes for the owner, ≤ 43 for block
progress and ≤ 81 for entity timers (layout arithmetic, not a codec run).
These are in the range where the SC8 measurement found revisions
worthwhile: an unchanged re-check took 84 bytes instead of 114 for a
36-byte payload ([SC8 note](sc8-revision-caching.md)). Whether that holds
for these schemas is an **unverified expectation** until codecs exist.
