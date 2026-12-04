# Unified Server Paper — SC4.1 benchmark and validation (2026-12-04)

Brief: "SC4.1: Paper Real-Network Validation & Performance Benchmark".
Starting commit `e1e97e3`. Architecture context:
[unified-server-companion.md §11–§12](../architecture/unified-server-companion.md).

**Status in one line:** the real-network tests and the in-server Paper
benchmark are **BLOCKED** (no `eula=true` in the isolated
`tests/server-runtime/build/run-paper/`; nothing here accepts the EULA).
What was measured is the Paper adapter **offline** (Paper API's real
`StandardMessenger` and the production adapter classes, with a fake world)
and a fresh Fabric baseline on the same machine and day. **No number in
this document was measured on a running Paper server or over a network.**

## 1. Objective

Measure the server-side cost of Unified Server Paper, compare it with the
Fabric companion and check it against the provisional budgets (4 req/s,
burst 8, 64 accepted queries per tick, 0.5 ms/tick target, 256-byte
client frames, 4 KiB replies), without inventing transport or world-access
numbers that need a running server.

## 2. Environment

| Item | Value |
| --- | --- |
| CPU | AMD Ryzen 7 5700X, 8 cores / 16 threads |
| RAM | 32 GB |
| OS | Windows 11 Pro 10.0.26200 (amd64) |
| JVM | Eclipse Temurin OpenJDK 25.0.5.1+2-LTS, `-Xms2G -Xmx2G`, default GC (G1) |
| Paper | API `26.3.build.273-stable` (offline benchmark). Server JAR Paper 26.3 build 273 (SHA-256 `2279e4e0…1364`), downloaded and checked, **not started** |
| Fabric | Minecraft 26.3, the versions pinned in `gradle.properties`; headless game-test server |
| Commit | `e1e97e3` plus the SC4.1 changes (benchmark code only; production behavior unchanged) |

## 3. Benchmarks and what each one measures

| Benchmark | Command | Real | Simulated | Status |
| --- | --- | --- | --- | --- |
| **A. Paper offline adapter** | `./gradlew :plugins:paper:runAdapterBenchmark` | Paper API `StandardMessenger` dispatch; production `PaperCompanion`, `CompanionEndpoint`, `PaperTargetChecks`, `TrialSpawnerReader`, codec | Players (JDK proxies, never connected), world, chunks, blocks and trial spawner state (proxies), ticks (clock advanced 50 ms per tick, no sleeping), Bukkit's attribute registry (a stand-in) | **Run**, 2 × 5 passes |
| **B. Paper in-server** | `./gradlew :tests:server-runtime:runPaperBenchmark` | A real Paper 26.3 server, real world and trial spawners, Paper's `Messenger`, real tick timing, TPS/MSPT, GC | Players (proxies) and their traffic; the send is counted, not written to a socket | **BLOCKED** (EULA) |
| **C. Fabric baseline** | `./gradlew :mods:server:runBenchmarkServer` | A real headless Fabric game-test server and world | Fake players; frames enter `CompanionServer.receive` | **Run**, 1 run |
| **D. Real network** | `./gradlew :tests:server-runtime:runGameTestPaper :tests:server-runtime:runGameTestPaperNoQol` | A Paper process, a Fabric client over TCP, the real plugin and QoL JARs | Nothing | **BLOCKED** (EULA) |

Never measured anywhere: Netty reads, Minecraft packet decoding, Paper's
per-packet main-thread task and 32 KiB payload copy, the real
`sendPluginMessage` write, and TCP/IP overhead.

## 4. Warm-up and measurement

- **A:** 3 complete passes of all phases (about 1.2 s) are discarded,
  then 5 measured passes are pooled; percentiles are over all 5 passes and
  the per-pass means are reported as a range. Per-stage costs: 200,000
  warm-up operations, then 5 × 200,000 measured (median and min–max).
  The JVM was idle otherwise (the Fabric benchmark ran before, not in
  parallel). Two complete runs were made; run 2 is tabulated, run 1 is
  quoted where it differs.
- **C:** method of [§9.2](../architecture/unified-server-companion.md#92-method):
  paced 20 TPS, 300-tick phases (lag phase 200), a 10-tick warm-up, one
  cold phase reported separately, JFR recording on.
- Timed region, both platforms: only the call that hands one frame to the
  companion (A: `Messenger.dispatchIncomingMessage`; C:
  `CompanionServer.receive`), summed per tick. Frame building by the
  harness is excluded (an earlier draft of A included it; corrected before
  any result was kept). Allocation: the thread's allocated bytes around
  that call.

## 5. Load generation

Participants send one `QUERY` every fifth tick (4 req/s), staggered, for a
trial spawner within reach. Stress: 100 sessions × 8 queries per tick;
100 negotiated × 10 random frames (1–300 bytes) per tick; 100 × `HELLO`
per tick; 100 non-negotiated × 10 random frames per tick; 100 × `HELLO` +
disconnect per tick. The recovery phase reuses the sessions that flooded.
Bytes are estimated as frame + 21 bytes of custom-payload framing.

## 6. Results — A. Paper offline adapter (run 2; 1,500 ticks per phase)

| Phase | Query µs mean / p50 / p95 / p99 / max | Adapter µs per tick mean / p99 / max (per-pass means) | Alloc B/frame | Outcome (5 passes) |
| --- | --- | --- | ---: | --- |
| Channel not registered (Paper without the plugin; Messenger only) | 0.04 / 0.00 / 0.10 / 0.10 / 2.3 | 0.2 / 0.6 / 2.4 | 0 | nothing delivered |
| Plugin enabled, zero participants | — | 0.0 / 0.0 / 0.0 | — | no work, no state |
| 1 participating | 1.21 / 1.00 / 1.40 / 10.1 / 12.2 | 0.2 / 1.4 / 12.2 | 2,608 | 300 OK |
| 10 participating | 1.04 / 1.00 / 1.20 / 3.30 / 35.8 | 2.1 / 4.4 / 36.8 (1.9–2.3) | 2,608 | 3,000 OK |
| 30 participating | 1.14 / 1.00 / 2.00 / 2.80 / 9.4 | 6.9 / 13.2 / 19.7 (5.8–10.0) | 2,608 | 9,000 OK |
| 100 sessions, 10 participating | 1.15 / 1.00 / 1.80 / 3.30 / 11.1 | 2.3 / 4.5 / 12.9 | 2,608 | 3,000 OK |
| 30, switching normal / ominous / idle spawners | 1.13 / 1.00 / 1.80 / 2.60 / 8.0 | 6.8 / 11.2 / 16.7 | 2,562 | 9,000 OK |
| 30, known revision | 1.11 / 0.90 / 1.70 / 3.00 / 8.0 | 6.7 / 11.3 / 25.3 | 2,560 | 9,000 `NOT_MODIFIED` |
| 30, targets in unloaded chunks | 0.78 / 0.70 / 1.20 / 1.70 / 12.6 | 4.7 / 8.2 / 17.8 | 2,064 | 9,000 `UNAVAILABLE`, no chunk read |
| Heavy: 100 participating | 1.06 / 1.00 / 1.70 / 2.50 / 30.1 | 21.2 / 37.4 / 66.2 (19.3–25.1) | 2,608 | 30,000 OK |
| **Overload: 100 × 8 per tick** | 0.13 / 0.10 / 0.20 / 0.90 / 22.0 | **106.6 / 179.6 / 304.6** (102–112) | 130 | 20,995 OK, 42,290 `BUSY`, 1,136,715 dropped unread |
| Recovery: the same 100 at 4 req/s | 1.27 / 1.00 / 1.10 / 2.40 / 8,217 | 25.4 / 30.0 / 8,239 (19.1–47.2) | 2,608 | 30,000 OK; first OK on the first tick in every pass |
| Malformed: 100 negotiated × 10 random frames | — | 102.5 / 146.7 / 196.3 | 84 | 16,000 `FAILURE`, 759,495 dropped, 724,501 ignored |
| Repeated `HELLO`: 100 every tick | — | 11.4 / 31.2 / 36.6 | 115 | 7,500 `WELCOME` (one per player per second) |
| Invalid: 100 non-negotiated × 10 random frames | — | 100.9 / 253.3 / 306.7 | 80 | all ignored, no state |
| Reconnect storm: 100 × `HELLO` + disconnect | — | 28.4 / 35.1 / 51.7 | 848 | 150,000 `WELCOME`, 0 sessions left |

Run 1 agrees within the per-pass ranges (for example heavy 21.3 / 40.0 /
60.2, overload 116.2 / 194.2 / 302.5, invalid 102.5 / 256.4 / 403.0). The
recovery phase's single 8.2 ms query in run 2 did not occur in run 1
(max 23 µs) and is not attributed; the offline harness does not record
GC, and a synthetic-tick loop cannot tell pauses from work.

**Stages** (warm, per operation):

| Stage | ns, median (min–max) | Bytes |
| --- | ---: | ---: |
| 1. Plugin message reception (`StandardMessenger` dispatch to a no-op listener) | 36 (34–51) | 64 |
| 2. Early admission, no session (dropped on the first byte) | 34 (8–42) | 0 |
| 3. Decoding one `QUERY` | 248 (242–280) | 1,224 |
| 4. Security validation, `PaperTargetChecks` steps 4–8 (fake world) | 153 (149–189) | 400 |
| 5. Trial Spawner lookup, `TrialSpawnerReader.read` (fake block) | 79 (79–82) | 184 |
| 6. Encoding one `RESULT` | 51 (50–51) | 184 |
| 7. Sending (`Player.sendPluginMessage`) | Not measured: needs a connection | — |

Stages 4 and 5 call JDK proxies, not Paper's `CraftWorld` / `CraftBlock`;
they show the adapter's own overhead, not the cost of the world reads.
Stage 1 is Paper API's own dispatcher (in the API JAR) and is real.

**Memory:** 10,000 negotiated sessions: +2.03 MB, about **202 bytes per
session**; after disconnecting all: 0 sessions, +0.19 MB residual
(approximate: used heap after `System.gc()`).

**Network (estimated, per participant at 4 req/s):** about 340 B/s up
(85 bytes per query packet) and 200 B/s down (50 bytes per `OK` reply);
about 112 B/s down when replies are `NOT_MODIFIED` or `UNAVAILABLE`
(28 bytes each). Same frames and sizes as Fabric (C: 332 B/s up,
200 B/s down for one participant). One packet per query and per reply; nothing to non-participants.
Under the overload phase about 1.36 MB/s offered by 100 clients was
answered with about 30 KB/s.

## 7. Results — C. Fabric baseline, same machine, 2026-12-04

Full table: `mods/server/build/benchmark/sc3-benchmark.md` (not
committed). Selected rows (one run, warm):

| Phase | Query µs p50 / p99 | Companion µs per tick mean / p99 / max | Server tick ms mean / p99 | Alloc B/frame | Outcome per 300 ticks |
| --- | --- | --- | --- | ---: | --- |
| 1 participating | 14.5 / 32.8 | 3.3 / 22.5 / 32.8 | 0.62 / 0.93 | 2,232 | 60 OK |
| 30 participating | 2.0 / 22.5 | 26.3 / 66.1 / 84.7 | 0.61 / 0.83 | 2,232 | 1,800 OK |
| Heavy: 100 | 1.7 / 19.0 | 51.1 / 97.3 / 121.2 | 0.56 / 0.70 | 2,239 | 6,000 OK |
| Overload: 100 × 8 per tick | 0.1 / 1.4 | 103.7 / 305.6 / 696.6 | 0.69 / 1.11 | 69 | 5,120 OK, 10,337 `BUSY`, 224,543 dropped |
| Recovery | 1.6 / 15.2 | 47.4 / 83.4 / 99.4 | 0.55 / 0.69 | 2,232 | 6,000 OK |
| Malformed | — | 101.2 / 520.4 / 3,147 | 0.79 / 1.81 | 20 | 3,200 `FAILURE`, 151,900 dropped, 144,900 ignored |
| Repeated `HELLO` | — | 41.8 / 162.9 / 329.5 | 0.56 / 0.83 | 51 | 1,500 `WELCOME` |
| Invalid (no session) | — | 39.1 / 61.5 / 74.5 | 0.69 / 0.91 | 16 | all ignored |
| Reconnect storm | — | 51.5 / 108.3 / 119.6 | 0.59 / 0.80 | 792 | 30,000 `WELCOME` |
| 10,000 block entities, 30 participating | 1.7 / 17.3 | 22.6 / 52.9 / 78.8 | 2.41 / 5.56 | 2,232 | 1,800 OK |

Session heap: 173 bytes per session (1,000 sessions). Cold first 200
queries: p50 36.8 µs, one 6.6 ms outlier (class loading). These agree with
SC3.1 (§10.6) within run-to-run noise. Benchmark C first failed on this
machine because JFR cannot create a missing output directory; the task
now creates it (development-only fix in `mods/server/build.gradle.kts`).

## 8. Fabric comparison

**The environments are not equivalent.** Fabric (C) runs a real world on a
paced server; Paper (A) reads a fake world in a tight synthetic-tick loop.
Same machine, JVM, heap, day, load shapes and default limits. Conclusions
are only drawn where the difference does not depend on the world.

| Scenario | Fabric (C) | Paper offline (A) | Difference | Comparable? |
| --- | --- | --- | --- | --- |
| Normal request cost, 30 participating (query p50 / p99) | 2.0 / 22.5 µs | 1.0 / 2.8 µs | Paper lower | **No**: A's world reads are proxies; Fabric's include Minecraft's reach and block-shape checks (most of its cost per JFR, §9.3) |
| Tick overhead, heavy 100 (mean / p99) | 51.1 / 97.3 µs | 21.2 / 37.4 µs | Paper lower | **No**, same reason |
| Flood rejection, overload per tick (mean / p99 / max) | 103.7 / 305.6 / 696.6 µs | 106.6 / 179.6 / 304.6 µs | similar means | Partly: drops are world-free; the admitted share is not |
| Invalid frames, no session (per tick) | 39.1 / 61.5 / 74.5 µs | 100.9 / 253.3 / 306.7 µs | Paper ≈ 60 µs more per 1,000 frames | **Yes** (no world access): Bukkit dispatch plus the adapter's thread and online checks, about 0.06 µs per frame |
| Allocation per answered query | 2,232 B | 2,608 B | +376 B | No: A's proxies allocate (argument arrays, boxed values) |
| Allocation per silent frame | 16 B (the harness's reply lambda) | 80 B | +64 B | **Yes**: stage 1 shows `StandardMessenger` allocates 64 B per dispatch |
| Session memory | 173 B | 202 B | +29 B | Same endpoint code; within the method's noise |
| Responses, malformed flood (per 300 ticks) | 3,200 `FAILURE`; 151,900 dropped; 144,900 ignored | 3,200; 151,899; 144,900 (per pass) | identical | **Yes**: shared `CompanionEndpoint` |
| Responses, repeated `HELLO` / reconnect storm | 1,500 / 30,000 `WELCOME` | 1,500 / 30,000 per pass | identical | Yes |
| Responses, overload | 5,120 OK, 10,337 `BUSY` | 4,199 OK, 8,458 `BUSY` per pass | Paper fewer | No: token refill and quiet windows follow the clock; A's exact 50 ms synthetic ticks differ from C's real paced ticks. Both stay within the bucket bound (≤ 6,800 per 300 ticks) |
| Vanilla / non-participant idle | 0 µs, 0 packets | 0 µs, 0 packets; Messenger with no listener 0.04 µs per frame | none | Yes (the plugin keeps no state for them) |

What is known about Paper but not measured: before the plugin sees a
frame, Paper copies the whole payload (up to 32,767 bytes; Fabric stops
at 257) and runs one main-thread task per packet (§11.3). Both happen for
any custom payload on any Paper server, are outside Unified's code and
cannot be changed by the plugin's configuration. Paper's packet limiter
(500 packets/s over 7 s, then kick) bounds how long one client can keep
that up; it acts before the plugin and is not bypassed.

## 9. Performance-budget assessment

- **0.5 ms per tick (target, not a guarantee).** Adapter time per tick in
  A stays below 0.5 ms in every phase at p99 and max except one
  unattributed 8.2 ms tick (run 2, recovery). The budget is enforced by the
  shared endpoint on processed queries; drops and early refusals are not
  charged, as on Fabric (§10). The boundary excludes Paper's network
  thread, packet decoding, the per-packet task, the payload copy, the real
  send, GC and anything other plugins do.
- **4 req/s, burst 8, 64 per tick:** honoured on both platforms (outcomes
  above). Nothing measured justifies different Paper defaults or
  platform-specific admission; the extra Paper cost per frame (dispatch,
  64 B) is about 0.06 µs and the large costs are before the plugin.
  **Defaults unchanged.** Wire protocol unchanged.
- **256-byte frames, 4 KiB replies:** enforced by the shared codec; the
  largest reply in these runs is a 29-byte `RESULT`.

## 10. Limitations and uncertainty

- No running Paper server: no TPS, MSPT, server tick distribution, real
  world-access cost, real send cost, real heap or GC data for Paper.
  These are exactly what benchmark B records once unblocked.
- No real clients: all traffic is simulated (A, B, C). The 2,000-query
  flood over TCP in D is the only real-traffic test and is blocked.
- A uses JDK proxies for Bukkit objects: reflection makes those calls
  slower than plain calls, and they allocate; this is why A is not used to
  compare per-query cost with Fabric.
- One machine, one OS, Windows timers (System.nanoTime resolution about
  100 ns, visible as 0.00/0.10 µs quantization), single runs of C.
- Scenarios **Not Run**: reduced-TPS and 10,000-block-entity phases on
  Paper (need B; they exist in B), 100 *connected* players (needs real or
  bot clients on a real server; no bot framework is approved).

## 11. Reproduction

```bash
# A. Offline adapter benchmark (no server, no EULA): about 15 s
./gradlew :plugins:paper:runAdapterBenchmark
#   -> plugins/paper/build/adapter-benchmark/adapter-benchmark.{md,json}

# C. Fabric baseline (headless game-test server): about 6 min
./gradlew :mods:server:runBenchmarkServer
#   -> mods/server/build/benchmark/sc3-benchmark.{md,jfr}

# Prerequisite for B and D, done by a person, never by the build:
#   accept the Minecraft EULA in tests/server-runtime/build/run-paper/eula.txt (eula=true)

# B. In-server Paper benchmark (real Paper 26.3 build 273, own world "bench-world"): logs BLOCKED without the EULA
./gradlew :tests:server-runtime:runPaperBenchmark
#   -> tests/server-runtime/build/paper-benchmark/paper-benchmark.{md,json}, server.log

# D. Real-network interoperability
./gradlew :tests:server-runtime:runGameTestPaper :tests:server-runtime:runGameTestPaperNoQol
```

B downloads only the pinned, SHA-256-checked Paper JAR, writes only inside
`tests/server-runtime/build/run-paper/` (its own `bench-world`), removes
its plugin JAR afterwards and never touches a personal server. The
benchmark plugin (`unified-server-paper-benchmark-*.jar`) is built from a
separate source set and never reaches `dist/`.

Machine-readable summary of run 2:
[`data/unified-server-paper-sc4-1-adapter.json`](data/unified-server-paper-sc4-1-adapter.json).

## 12. Conclusions and recommendations

1. **Interoperability is not proven.** Real-network SC4 validation stays
   **BLOCKED**; SC4 remains partially complete. Nothing in SC4.1 replaces
   D.
2. The shared endpoint behaves identically on Paper's adapter: the same
   inputs produce the same `FAILURE`, `WELCOME`, drop and ignore counts as
   on Fabric, and the same bounded overload behavior.
3. The Paper adapter adds about 36–60 ns and 64 bytes per frame
   (`StandardMessenger`) plus its guards; that is small next to Paper's
   own per-packet work, which is outside the plugin.
4. No change to defaults, admission or the protocol is justified by these
   measurements. Revisit only with B's results.
5. Next measurement, once a person accepts the EULA: run B and D, then
   record TPS/MSPT, the real per-query cost, GC and the 2,000-query
   network flood counters here and in §12 of the architecture document.
