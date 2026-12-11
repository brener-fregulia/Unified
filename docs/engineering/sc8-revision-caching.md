# Revision caching for the Shulker summary (SC8)

**Question.** Target Info re-checks a targeted Shulker Box every second.
Is it worth sending a revision so the server can answer "not modified"
instead of the whole summary, given that the summary is small?

**Answer.** Yes, modestly. An unchanged re-check costs 84 bytes instead of
114, and a changed one costs 16 bytes more. Revisions win when more than
roughly 16–40 % of re-checks are unchanged, depending on the length of the
item ids. The mechanism already existed in protocol V1, so keeping it cost
no wire change.

## Evidence

| Item | Value |
| --- | --- |
| Kind | **Serialization measurement** (exact byte counts) plus **theoretical analysis** (break-even). No timing was measured. |
| Source commit | `6263c86` (test `ShulkerBoxSummaryTest.serializedSizes`); recorded in `55bdc8e` |
| Versions | Minecraft 26.3; Unified Protocol 0.1.0-SNAPSHOT; protocol V1 |
| Method | The production codec encodes real QUERY and RESULT frames: one block target `(-1234, 64, 5678)` named `minecraft:light_blue_shulker_box` in `minecraft:overworld`, one capability item, request id 42 |
| Environment | Deterministic: byte counts do not depend on hardware. Run with the Gradle unit tests on the CachyOS desktop, JDK 25 toolchain |
| Sample | 3 summaries: typical (36 data bytes), short ids (30), long ids (90) |
| Baseline | The same frames without a revision |
| Original record | [Architecture §14.4](../architecture/unified-server-companion.md#144-revisions-and-payload-size-byte-counts-no-timing) |

## Byte counts (Serialization measurement)

| Frame | Bytes |
| --- | --- |
| QUERY, no revision | 71 |
| QUERY, cached revision | 79 (the `i64` adds exactly 8) |
| RESULT `NOT_MODIFIED` | 5 |
| RESULT OK, typical summary, no revision / with revision | 43 / 51 |
| RESULT OK, short ids / long ids, with revision | 45 / 105 |

| Round trip | No revisions | With revisions, unchanged | With revisions, changed |
| --- | --- | --- | --- |
| Typical summary | 114 B | 84 B (−30) | 130 B (+16) |
| Short ids | 108 B | 84 B (−24) | 124 B (+16) |
| Long ids | 168 B | 84 B (−84) | 184 B (+16) |

Ten re-checks of an unchanged typical box: 878 bytes with revisions, 1,140
without.

## Break-even (Theoretical analysis)

If a fraction *u* of re-checks find the box unchanged, revisions save
*u* × saving and cost (1 − *u*) × 16 bytes. They pay off when
*u* > 16 / (16 + saving): **34.8 %** for the typical summary, **40.0 %**
for short ids and **16.0 %** for long ids.

Minecraft's custom-payload framing adds bytes to every packet (about 21 per
packet, estimated in [SC3 §9.2](../architecture/unified-server-companion.md#92-method)),
and TCP/IP adds more. Both scenarios send the same number of packets, so
those bytes do not move the break-even.

## The revision itself

A 64-bit FNV-1a fingerprint of the encoded summary. It is deterministic on
every platform, cheap, and covers exactly the fields that are shown. It is
not cryptographic and is compared for equality only, after authorization,
so a denied query never answers "not modified".
`ShulkerBoxSummaryTest` pins the hash of an empty input and of "a" to the
standard FNV-1a values, and checks that changing any shown field changes
the revision.

## Limitations

- **Not measured:** how often a targeted box actually stays unchanged in
  play, and any time or CPU effect. The claim is about bytes only.
- The test sample is three summaries, not a distribution of real boxes.
- Identical contents in a replaced box give the same revision. That is
  correct for display, and the client also drops its cache on block
  changes.
- **Simpler alternative considered:** always sending the full summary.
  It was not chosen, because the V1 mechanism already existed and needs no
  new code on the wire.
