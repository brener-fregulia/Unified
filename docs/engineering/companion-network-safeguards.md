# Server companion network safeguards (SC3, SC3.1, SC4.1)

**Design.** The optional server companion answers small questions from
clients that negotiated a session. Every frame from a client is untrusted.
The safeguards are:
- per-player token buckets (4 requests/s, burst 8);
- a global limit of 64 queries per tick and a time budget of 0.5 ms per tick;
- frame size limits (256 bytes in, 4 KiB out);
- admission **before decoding**: frames from players without a session, or over budget, are dropped unread;
- closing a session after repeated malformed frames.

The same `CompanionEndpoint` code runs on Fabric and Paper.

## Evidence

| Item | Value |
| --- | --- |
| Kind | **Measured performance under simulated load** (µs per tick, allocation per frame, reply counts); **functional tests** (game tests, unit tests) |
| Source commits | SC3 "before" `693fe53`; SC3.1 recorded in `93ace12`; SC4.1 at `e1e97e3` plus benchmark-only changes, recorded in `0f7f7cd` |
| Versions | Minecraft 26.3; Paper API 26.3 build 273; companions `26.3.0-alpha.1-SNAPSHOT` |
| Method | Development-only benchmark: a headless game-test server paced to 20 TPS, phases of 300 ticks, frames injected on the server thread by fake players. Netty, packet decoding and dispatch are **not** measured. Paper: an offline adapter benchmark with JDK-proxy world objects ([SC3 §9.2](../architecture/unified-server-companion.md#92-method), [SC4.1 §3–§5](../benchmarks/unified-server-paper-sc4-1.md#3-benchmarks-and-what-each-one-measures)) |
| Hardware | Ryzen 7 5700X, 32 GB, **Windows 11**, Temurin 25.0.5.1, `-Xms2G -Xmx2G`, G1 |
| Sample | **One run** per phase (warm unless stated) |
| Baseline | SC3 (before hardening) vs SC3.1 (after); Fabric vs Paper adapter |
| Original records | [Architecture §9–§10](../architecture/unified-server-companion.md#9-sc3-validation-fabric-2026-12-03), [SC4.1 report](../benchmarks/unified-server-paper-sc4-1.md) |

## The hardening that worked (Measured, one run, simulated)

| Phase | Before (SC3) | After (SC3.1) |
| --- | --- | --- |
| Overload, 100 × 8 queries per tick: µs per tick, mean / p99 / max | 496 / 1,016 / 2,527 | 91 / 390 / 792 |
| Overload: replies | 240,000 | 12,595 |
| Overload: allocation per frame | 1,526 B | 60 B |
| Random frames from 100 players without a session: µs per tick, mean / p99 / max | 305 / 962 / 5,530 | 34.2 / 54.8 / 64.7 |
| Normal load (1–30 players, heavy 100) | — | No regression; differences within run-to-run noise |

The cause: before SC3.1, refused frames were still decoded and answered.
After it, 98 % of refused frames in overload are dropped unread, and the
estimated outgoing traffic fell from 400 KB/s to 28 KB/s. The default
limits were not changed.

## Paper compared with Fabric (Measured, one run each, not equivalent)

The shared endpoint produced **identical** response counts on both
platforms for the malformed flood, repeated HELLO and reconnect storms
(*functional*). Only the world-free paths are comparable:
- Paper's message dispatch adds about 0.06 µs and 64 bytes per frame.
- Per-query costs are **not comparable**: the Paper benchmark reads a fake world through reflection proxies.

## What did not work or stayed unproven

- **Real-network validation is blocked.** No dedicated or Paper server has
  run with a real client, because accepting the Minecraft EULA is left to
  a person. The flood over TCP was never run.
- An unexplained 5.5 ms peak in SC3 was not attributed. That code path no
  longer exists; the same phase now peaks at 65 µs.
- The first tick of a flood from 100 sessions can still reach about
  0.8–2 ms (one decoded frame and one reply per session).
- Costs before Unified sees a frame are outside its control: Netty reads,
  packet decoding, per-packet scheduling, and Paper's copy of payloads up to
  32,767 bytes.
- Single runs on Windows with roughly 100 ns timer resolution. Treat the
  figures as magnitudes, not as precise comparisons.
