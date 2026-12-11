# Cache invalidation on the client

Unified caches only what it can invalidate exactly. Each cache is keyed by
the identity of what it describes, bounded in size, held in memory only,
and dropped when its source may have changed. It is never written to disk
and never crosses a server or world boundary.

## Evidence

| Item | Value |
| --- | --- |
| Kind | **Functional test results** (game and unit tests) and design records; no performance measurement |
| Source commits | Target Info §17 (2026-11-27), SC2 §22 (2026-12-03), SP1.1 (2026-12-10), SC8 `9703b75` |
| Versions | Minecraft 26.3; Unified `26.3.0-alpha.1-SNAPSHOT` |
| Method | Development game tests with real items and blocks on the integrated server (30 FPS cap, one instance) |
| Original records | [Target Info §17, §22, §23](../qol/specifications/target-info-v1.md), [Shulker Preview §17.4](../qol/specifications/shulker-preview-v1.md), [US0 §12](../discovery/unified-search-item-discovery.md#12-indexing-threading-and-lifecycle) |

## Caches and their invalidation

| Cache | Key | Invalidated by | Bound | Test evidence |
| --- | --- | --- | --- | --- |
| Shulker Preview summary | the slot's item stack | not described in the record | — | The game test checks the build counter: drawing both slot bars decodes no extra container per frame (SP1.1) |
| Target Info last-seen box (`ShulkerSnapshots`) | dimension + position | any block change at the position (a Mixin on `ClientLevel.sendBlockUpdated`); every join and disconnect | 512 | A replaced box is unknown again; with Target Info off nothing is recorded |
| Server trial spawner cooldown (`ServerCooldowns`) | session, dimension, position, block, **generation** | the generation changes with the session, dimension, position or block state, or when the player looked away; 10 s TTL with a revision check, 2 s grace, 5 s retry | 256, LRU | A changed spawner never shows the old cooldown (runtime test) |
| Server Shulker summary (`ServerShulkerSummaries`, SC8) | as above | 1 s TTL with a revision check, 2 s grace; `DENIED` blocks the last-seen snapshot for that position and block until the session ends | 256, LRU | A change while targeted arrives; a box locked after being seen shows nothing (Target Info game test) |
| Search snapshots (US2) | host list identity, language generation, alias generation | resource reload (language change), the host list being rebuilt, the feature being switched off | one per host list | [Unified Search spec](../qol/specifications/unified-search-v1.md) |

## Principles

- **Generations instead of comparisons.** A target generation increments
  whenever the target might have changed, so a late network answer for an
  earlier target is recognised and discarded (`RequestTracker`, protocol
  §8). This is cheaper and safer than comparing contents.
- **Precedence of authority (SC8).** An authoritative answer always
  replaces a last-seen one. A denial removes the last-seen one too, so a
  cache can never show what the server withheld. "Unavailable" is not a
  denial: it falls back to the snapshot.
- **Labelled staleness.** Anything that can be out of date is labelled
  ("Contents as last seen"). Exact data is shown only while a fresh answer
  exists.

## Limitations

- A change that none of the generation triggers reveal, such as a
  replacement while a screen is open, is caught only by the next revision
  check: within 10 s for cooldowns and 1 s for summaries.
- The SC8 denial set grows with the denied boxes a player looks at during
  one session. It is cleared at the session's end and has no other bound,
  on purpose, because evicting a denial could briefly show the snapshot.
