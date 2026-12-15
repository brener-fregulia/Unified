# CH2 · Chat Heads compatibility

[Approved scope, §14](../qol/specifications/chat-heads-v1.md#14-chat-message-overlap-approved-2026-12-15-po).
Local AT4.1 Fast evidence on desktop-brener, based on
`1a8785ec63c5ae5b9ed804509bdd4d18ecd640da` plus the CH2 working tree (dirty).

## Inputs and isolation

| Minecraft Fabric | Official Chat Heads artifact | Modrinth version metadata |
| --- | --- | --- |
| 26.3 | [1.3.3](https://modrinth.com/mod/chat-heads/version/9O2ZSOkh) | [9O2ZSOkh](https://api.modrinth.com/v2/version/9O2ZSOkh) |
| 26.4 | [1.3.4](https://modrinth.com/mod/chat-heads/version/yJAlTDN6) | [yJAlTDN6](https://api.modrinth.com/v2/version/yJAlTDN6) |

The [reference pins](../../tests/acceptance/chat-heads.json) contain the
official CDN URLs, filenames and full published SHA-512 digests. The runner
requires `--online` for the two reference cases, including when selected
through AT2. It verifies the exact target before writing a read-only JAR
to each disposable profile. Missing pins, failed downloads or mismatched
hashes block that case. Only metadata goes into the evidence directory.
The standalone control uses a separate test source set without Unified
Client. The coexistence case keeps the same profile across launches.
Only after the second game exits does the runner move its own reference
JAR out of that profile's mods directory, leaving both configurations alone.

## Reproduction

Use Java 25 with MC set to 26.3 and then 26.4.

```sh
./gradlew --offline --no-configuration-cache --max-workers=3 -Punified.mc="$MC" :libs:core:test :client:fabric:check :client:fabric:devFixturesClasses :tests:settings-runtime:classes collectJars
python3 tests/acceptance/runner.py --profile fast --feature chat_heads --online --jobs 2 --minecraft "$MC"
```

Both distributions passed verifyDist. Each client ran 712 unit tests
including 18 Chat Heads tests and 10 CompatibilityReport tests. Core
ran 16 tests. No failures or skips. The runner and AT4 suites passed
39 and 13 tests. An initial manifest check caught missing membership
in the formal AT2 suite. Both reference cases now belong to AT2.
The preliminary 26.3 run `run-sfgdnbwo` passed eight cases before adding
the third launch and narrowing the replay check to actual display copies.

## Coverage and limits

- AT2-CHAT checks Unified alone, both positions, disabled history, system
  and disguised messages, wrapped lines, chat and GUI scales and scrolling.
  A scoreboard list objective makes vanilla TAB available with one player.
  The test holds and releases the real key with Unified on and off.
- CH2-CONTROL asserts the external mod is present and Unified Client is
  absent. A vanilla chat visibility predicate observes the stored component
  tree. The ordinary line has exactly one player glyph.
- CH2-COEXIST checks the sender UUID and one glyph on default chat, one
  with Unified OFF and explicitly ON, a wrapped line, a system message
  and a whisper. Three rounds of changes and rewrapping retain the exact
  GuiMessage objects and report glyph count. It checks TAB and both
  localized Settings panels. The next launch checks saved ON and Before
  Line with the reference still present. The final launch checks restored
  Before Line and absence of the compatibility note.
- Unit tests exercise custom styled content, unrelated player sprites,
  non-null signature and trust-tag identity, history eviction, repeated
  display copies, restoration of the original component and saved OFF.
  Integrated profiles do not authenticate secure multiplayer chat.
  The synthetic signature checks object preservation, not cryptographic
  verification. Narration was not listened to. The display hook leaves
  the vanilla narration and reporting paths unchanged.
- The reference uses its defaults. Private configuration, alternate
  external modes and server-specific plugins were not tested. If the
  external mod is installed but skips a message or disables its own
  decoration, Unified still yields and there may be no head.

## Run diagnostics

An earlier 26.4 run (`run-5izwxvh9`) was interrupted. In `run-_cg7oyt1`
the in-game checks completed but the focus guard observed no windows.
All eight cases failed and are excluded. A KWin probe showed that
loadScript returned ID 4 while /Scripting/Script4 was already registered.
For each fresh invocation, two temporary empty scripts reserved IDs (4 and 5, then 8 and 9)
so the standard AT4.1 focus monitor could use a free path. Neither
reservation was executed. The runner used its original journal checks,
background windows, resource admission and frozen launches throughout.

The 26.3 invocation `run-o3ic_ib2` was interrupted after four passes.
It is excluded. The leftover reference in its disposable profile matched
the pin and was deleted. The complete 26.3 rerun used a fresh profile.

## Final AT4.1 evidence

Evidence lives under `build/acceptance/<run>/` in `results.json`,
`junit.xml`, per-case logs and framebuffer PNGs.

| Fabric | Run | Frozen client SHA-256 |
| --- | --- | --- |
| 26.3 | `run-9u04n22l` | `f273e38445b635657b657d490245af0ce4e227929bc23f6c01ba8a0adb9a089c` |
| 26.4 | `run-4bjbuz07` | `9f7d4a6d64e5e60cfe61ff33d60a66bffc931dcad7a69bf0ea56d4dcacf98fd6` |

In each run see `CH2-COEXIST+optimized/phase-1/screenshots/` for
`0001_chatheads-both-enabled.png`, `0002_chatheads-history.png`,
`0003_chatheads-tab-coexist.png`, `0004_chatheads-status-en_us.png`
and `0005_chatheads-status-pt_br.png`. The corresponding baseline
screenshots are under `CH2-COEXIST/phase-1/screenshots/`.

Each final run passed all eight cases across 13 launches, with zero
failures, blocks or skips. AT2-CHAT, CH2-COEXIST and AT1-SETTINGS passed
in both environments, CH2-CONTROL in baseline and AT2-SETTINGS optimized.
The 26.3 run waited once for resource admission. Both ran at most two
instances. JSON and JUnit agreed. Launch logs confirmed reference presence
and removal by phase. Frozen clients matched the distribution files and
neither contained the standalone control or a Chat Heads JAR. Temporary
reservations were unloaded after testing.
