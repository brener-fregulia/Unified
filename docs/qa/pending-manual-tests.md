# Pending Manual QA

The backlog of manual tests the PO has not run yet, for every Unified module.
Each case points to its specification for details, and nothing is repeated
here. Automated results (unit and game tests) are recorded in the specs and
are **not** manual QA.

## Conventions

- **Stable IDs.** `<FEATURE>-NN` (for example `FQ-03`). An ID is never reused
  or renumbered, even after a case is closed or dropped.
- **Status:** `Pending`, `Passed`, `Failed` or `Blocked`. The checkbox is
  ticked only when the status is `Passed`.
- **Only confirmed manual results count.** A case becomes `Passed` only when
  the PO (or a tester they name) reports it. Agents never infer a manual
  result from automated tests, and never mark a case `Passed` themselves.
- **Failed** cases record the steps, the build (module version and commit),
  the platform and the relevant `latest.log` lines.
- **Blocked** cases name the blocker (for example "no public-IP server").
- **New work adds cases.** When a feature has steps that only a person can
  check, add them here in the same change as the feature, under its module.
- **Closing.** Move a finished case to [Completed](#completed), with the date
  and the evidence. Never delete a case silently; a dropped case also moves
  there, with the reason.
- **Releases.** A feature with `Pending`, `Failed` or `Blocked` cases is never
  described as fully validated in a changelog or release note.
- **Safety.** Use disposable worlds and dedicated test instances only. Never
  test failure paths on the PO's real worlds or instances.

Case template:

```markdown
- [ ] **ID — Title** · Priority · Status: Pending
  - Preconditions:
  - Steps:
  - Expected:
  - Observations / evidence:
```

## Summary

| Module | Feature | Priority | Pending | Blocked | Passed | Spec |
| --- | --- | --- | --- | --- | --- | --- |
| Optimizations | FastQuit (`fast_quit`) | High | 0 | 1 | 10 | [fastquit-v1](../optimizations/specifications/fastquit-v1.md) §12 |
| Optimizations | Fast IP Ping (`fast_ip_ping`) | Medium | 0 | 0 | 7 | [fast-ip-ping-v1](../optimizations/specifications/fast-ip-ping-v1.md) §15 |
| QoL | Keyboard Map (KM2) | Medium | 1 | 0 | 0 | [keymap-v1](../qol/specifications/keymap-v1.md) §18 |
| QoL | Target Info entity titles (BUG-TI-02, BUG-TI-02.1, BUG-TI-02.2, 2026-12-16) | High | 1 | 0 | 0 | [target-info-v1](../qol/specifications/target-info-v1.md) §29 |
| QoL | Target Info, placed Shulker Box | Medium | 0 | 1 | 3 | [target-info-v1](../qol/specifications/target-info-v1.md) §17 |
| QoL | Target Info, Jade parity audit, TP1 owners, TP2 Trial Chambers, TP3 blocks (2026-12-02/03), TP4 entity details (2026-12-13) | High | 21 | 0 | 0 | [target-info-v1](../qol/specifications/target-info-v1.md) §18–§21, §24 |
| QoL | Enhanced Statistics (`enhanced_statistics`, implemented 2026-11-29; ES2 Unified Search 2026-12-15) | Medium | 1 | 0 | 7 | [enhanced-statistics-v1](../qol/specifications/enhanced-statistics-v1.md) §11 |
| QoL | Container Access (`container_access`, CA1–3, 2026-12-23) | Medium | 2 | 0 | 0 | [container-access-v1](../qol/specifications/container-access-v1.md) §8 |
| QoL | Light Overlay (`light_overlay`, Light1–3, 2026-12-23) | Medium | 3 | 0 | 0 | [light-overlay-v1](../qol/specifications/light-overlay-v1.md) §8 |
| QoL | Enhanced Debug (`enhanced_debug`, ED0–ED2 implemented 2026-12-21, accepted 2026-12-22; ED2.1 2026-12-22): debug colors, Unified debug metrics, entity count, Food HUD metric | Medium | 7 | 0 | 11 | [enhanced-debug-v1](../qol/specifications/enhanced-debug-v1.md) §9 |
| QoL | Inventory Search (`inventory_search`, implemented 2026-11-28; Unified matching and wider field US2.1 2026-12-10; container contents US2.2 2026-12-10) | Medium | 3 | 0 | 8 |
| QoL | Inventory Mouse Tweaks (`mouse_tweaks`): repeated left-drag distribution fix (US2.2, 2026-12-10) | Medium | 1 | 0 | 0 | [inventory-search-v1](../qol/specifications/inventory-search-v1.md) §11 |
| QoL | Shulker Preview (`shulker_preview`): two capacity bars in the preview (SP1) and on the slot (SP1.1), 2026-12-10 | Medium | 2 | 0 | 0 | [shulker-preview-v1](../qol/specifications/shulker-preview-v1.md) §17 |
| QoL | Effect HUD (`effect_hud`, implemented EH1 2026-12-10; approved pre-freeze exception) | High | 8 | 0 | 0 | [effect-hud-v1](../qol/specifications/effect-hud-v1.md) §9 |
| QoL | Armor HUD (`armor_hud`, implemented FR1 2026-12-10, refined FR1.1 2026-12-11; final pre-freeze refinement) | High | 7 | 0 | 0 | [armor-hud-v1](../qol/specifications/armor-hud-v1.md) §7 |
| QoL | Enhanced Item Tooltip (`enhanced_item_tooltip`, implemented FR1 2026-12-10, attack damage FR1.1 2026-12-11; final pre-freeze refinement) | High | 8 | 0 | 0 | [enhanced-item-tooltip-v1](../qol/specifications/enhanced-item-tooltip-v1.md) §7 |
| Settings | Feature comparisons (FR1 audit, 2026-12-10) | Medium | 3 | 0 | 0 | [settings-ux-v1](../qol/design/settings-ux-v1.md) §21 |
| QoL | Inventory Tabs (`inventory_tabs`, SA3.1 and SA3.2 2026-12-17; SA3.1 PO review partial; Development-only from R3, not release-blocking) | Medium | 13 | 0 | 0 | [inventory-tabs-v1](../qol/specifications/inventory-tabs-v1.md#sa32-interaction-safety-and-ui-refinement-2026-12-17) |
| Server Fabric + QoL | Server-backed trial spawner cooldown (SC2, implemented 2026-12-03) | Medium | 8 | 0 | 0 | [target-info-v1](../qol/specifications/target-info-v1.md) §22, [architecture](../architecture/unified-server-companion.md) §8 |
| Server Fabric + QoL | Real network and load (SC3; SC3-01 and SC3-03 need a dedicated server whose EULA the PO accepted) | High | 3 | 0 | 0 | [architecture](../architecture/unified-server-companion.md) §9 |
| Settings | Multi-loader foundation (MDA1c, 2026-12-08): Fabric unchanged, NeoForge adapter | High | 3 | 0 | 0 | [integration](../architecture/unified-settings-integration.md) §24 |
| Settings | Settings access (FR1.1, 2026-12-11): Options button, Mod Menu, sidebar expansion | High | 4 | 0 | 0 | [integration](../architecture/unified-settings-integration.md) §29 |
| Settings | Documentation links (RM2, 2026-12-13): feature guides and Changelog open in the browser | Medium | 1 | 0 | 0 | [settings-ux-v1](../qol/design/settings-ux-v1.md) §22 |
| Client | Unified Client consolidation (R1, 2026-12-08): one JAR replaces the three in the PO's own instance | High | 5 | 0 | 0 | [client README](../../client/README.md#upgrading-from-the-separate-unified-mods), [integration](../architecture/unified-settings-integration.md) §26 |
| Client | Optimizations in Java (R2.1, 2026-12-08): Fast IP Ping and FastQuit unchanged in daily use | Medium | 2 | 0 | 0 | [consolidation discovery](../discovery/unified-consolidation-java-rust.md#21-r21-implementation-record-optimizations-in-java) §21 |
| Client | QoL in Java (R2.2, 2026-12-08): inventory layout, Inventory Search, Inventory Tabs (experimental) and Enhanced Statistics unchanged in daily use | Medium | 3 | 0 | 0 | [consolidation discovery](../discovery/unified-consolidation-java-rust.md#22-r22-implementation-record-qol-in-java) §22 |
| Client | Settings in Java (R2.3, 2026-12-09): workspace, search, choices and experimental gate unchanged in daily use | Medium | 2 | 0 | 0 | [integration](../architecture/unified-settings-integration.md) §27, [consolidation discovery](../discovery/unified-consolidation-java-rust.md#24-r23-implementation-record-settings-in-java) §24 |
| Client | No Kotlin runtime (R2.4, 2026-12-09): the PO's instance without Fabric Language Kotlin, and next to a mod that needs it | Medium | 2 | 0 | 0 | [consolidation discovery](../discovery/unified-consolidation-java-rust.md#25-r24-implementation-record-no-kotlin-runtime) §25 |
| Server Paper + QoL | Unified Server Paper (SC4, implemented 2026-12-03; SC4.1 benchmark 2026-12-04; SC4-01, SC4-02 and SC4-06 need the EULA accepted by the PO) | High | 6 | 0 | 0 | [architecture](../architecture/unified-server-companion.md) §11–§12 |
| Server Fabric and Paper | Administration commands `/unified` (SC7, implemented 2026-12-10; need a server the PO started) | High | 4 | 0 | 0 | [architecture](../architecture/unified-server-companion.md) §13 |
| Client + Server Fabric and Paper | Integrated-server data and Shulker summary (SC8, implemented 2026-12-11; SC8.1 fixed BUG-SC8-01 on Paper; SC8-04, SC8-05 and SC8.1-01 need a server the PO started) | High | 7 | 0 | 0 | [architecture](../architecture/unified-server-companion.md) §14, [target-info-v1](../qol/specifications/target-info-v1.md) §23 |
| Server Fabric and Paper | Live server configuration (SC9.1, implemented 2026-12-11; needs servers the PO started) | High | 6 | 0 | 0 | [architecture](../architecture/unified-server-companion.md) §15, [administration spec](../specifications/unified-server-administration-v1.md) §1–§4 |
| QoL | Unified Search (`unified_search`, implemented US2 2026-12-10, on by default; US-05 since RV3) | High | 6 | 0 | 0 | [unified-search-v1](../qol/specifications/unified-search-v1.md) §16 |
| Test infrastructure | Background execution and governor (AT4, 2026-12-14); acceptance progress and live status (AT4.2, 2026-12-21) | High | 2 | 0 | 0 | [AT4](../architecture/autonomous-acceptance.md#at4-fast-acceptance-resource-governor-and-background-isolation-implemented-2026-12-14-awaiting-po-review), [AT4.2](../architecture/autonomous-acceptance.md#at42-acceptance-observability-and-progress-tracking-2026-12-21) |
| Release | First release candidate validation (QA1, planned by RM0 2026-12-10; not runnable before a release candidate exists) | High | 0 | 5 | 0 | [release plan](../development/release-plan.md) §3, §6 |

Common preconditions, unless a case says otherwise: production JARs from
`./gradlew build`, a dedicated Prism test instance with Fabric API (Fabric
Language Kotlin only for cases on builds before R2.4) ([setup](../development/linux-setup.md#4-testing-a-build-in-prism-launcher)),
on CachyOS and, where the spec asks for it, Windows 11. Record the module
version and commit with every result.

## Unified: Optimizations

### FastQuit (`fast_quit`) — High priority

Default **on** since 2026-11-30 (Q-FQ1, after FQ-01 to FQ-10 passed); an explicit off is kept. Disposable singleplayer
worlds only. The strings to look for are "Saving world in the background",
"World closed" ("World saved" before 2026-12-23, Q-TR1-1) and "Finishing saving the previous world...".

- [ ] **FQ-11 — Conflict with the original FastQuit** · Medium · Status: Blocked
  - Preconditions: the `fastquit` mod installed alongside.
  - Steps: open Unified: Optimizations' settings.
  - Expected: `fast_quit` is shown inactive, naming `fastquit` as the reason.
  - Observations / evidence: Blocked — not tested (PO report, Windows 11 session reported 2026-11-30). Not run, so not passed.

### Fast IP Ping (`fast_ip_ping`) — Medium priority

Default **on** for non-public IP literals (Q-FIP8). A faster ping is **not**
acceptance evidence: the feature removes a reverse DNS lookup, not network
latency. Never try to bypass Mojang's server blocklist.

## Unified: QoL

### Consolidated regression before SA3

On 2026-12-16 the PO reported **48 PASS, 0 FAIL, 1 PENDING** on the
consolidated checklist. These are manual results, counted separately
from automated runs and the historical backlog. Only AT4-01 remains
on this checklist (focus isolation and perceived performance during
active desktop use). It does not block SA3.

The PO passed all listed checks for BUG-TI-01 (Player List overlap and
remapping), ZM2 (Zoom Lock), EH2 (expiration warning), CH2 (Chat Heads
compatibility), CH3 (command suggestion heads), ES2 (statistics search),
US2.3 (counts and Shulker Preview), KM2 (filters and modifier inspection)
and L10N1 (Unified Server wording and the dedicated Paper interface).

General checks passed for Food HUD, Armor HUD, Item Tooltips, shulker
capacity bars, Creative and recipe book search, Settings navigation and
button placement, persistence across restart and singleplayer Inventory
Search with the SA2 panel. This report establishes no additional platform,
loader, narrator, modded statistics or dedicated Shulker Access coverage.

### Target Info: entity titles (BUG-TI-02, BUG-TI-02.1, BUG-TI-02.2) — High priority

Added 2026-12-16; moved out of Completed on 2026-12-16 because the case is
still open. **Not resolved** until the PO passes TI-NM-M1. The cause found
on the PO's instance, the fix and the automated regression are in
[Target Info §29](../qol/specifications/target-info-v1.md#29-bug-ti-02-bug-ti-021-and-bug-ti-022-entity-titles-implemented-2026-12-16).

- [ ] **TI-NM-M1 — Entity titles on your server and in singleplayer** · High · Status: Partial (BUG-TI-02.2)
  - Preconditions: the Unified Client build from the BUG-TI-02.2 change, in
    your usual instance with your usual resource packs (Recolourful
    Containers enabled), game language Português (Brasil).
  - Steps: on your Paper 26.3 server and in a singleplayer Creative world,
    look at unnamed and named horses, skeleton horses, donkeys, mules,
    wolves and cats (wild and tamed); rename and un-name one with a name
    tag; switch the game language to English and back without restarting;
    press F3+T once.
  - Expected: the title is the custom name, or the mob's Portuguese name
    (Cavalo, Cavalo-Esqueleto, Burro, Mula, Lobo, Gato, as the game's own Portuguese file
    spells it), never English, blank or an identifier; in English, the
    English names. The horse inventory screen title stays as your
    resource pack draws it (hidden).
  - Observations / evidence:
    - PO, 2026-12-17, BUG-TI-02.2 appears to work in the usual
      Minecraft instance with the usual resource packs. Individual
      scenarios and environments were not confirmed separately.
    - PO, 2026-12-16, BUG-TI-02 build, `pt_br`: **Partial**. The empty
      title was fixed, but the skeleton horse showed `skeleton_horse`.
    - PO, 2026-12-16, BUG-TI-02.1 build, `pt_br`, Paper 26.3 and
      singleplayer Creative: **Failed**. Horse showed `Horse` and skeleton
      horse showed `Skeleton Horse`; other labels were translated. Cause
      confirmed from the instance (read-only): Recolourful Containers
      3.1.4 sets these names to U+2000 in `pt_br` and `en_us`, and the
      BUG-TI-02.1 fallback went straight to English.

### Keyboard Map · KM2

- [ ] **KM2-01 — Remaining layout and accessibility checks** · Medium · Status: Pending
  - Steps: in a disposable modpack profile, compare ANSI and ABNT2 at your usual and smallest GUI sizes.
    Filter by mod, inspect shared keyboard and mouse inputs, combine modifiers and clear filters.
    Check unknown origins, long labels and narrator usability in English and Portuguese.
  - Expected: the map remains readable, excluded bindings still occupy inputs, inspection leaves controls
    intact and the distinction between registered actions and contextual gestures is clear.
  - Evidence: [automated coverage](km2.md). PO passed filters and modifier inspection on 2026-12-16.

### Target Info: placed Shulker Box — Medium priority

**Observed by the PO, preliminary (CachyOS, Paper server, 2026-11-27):**
contents are unknown until the box is opened; after opening, the cached
representative item icon is shown; the enhancement appears to work. This is
**not** full manual QA. The automated coverage is in the spec, §17.4.

- [ ] **SH-04 — Stale contents** · Low · Status: Blocked
  - Preconditions: a second player or a hopper feeding the box.
  - Steps: open and close the box; have its contents change without opening
    it.
  - Expected: the overlay still says "Contents as last seen" and never claims
    the contents are current.
  - Observations / evidence: Blocked — unable to test (PO report, Windows 11 session reported 2026-11-30). Not run, so not passed.

### Target Info: Jade parity audit, TP1–TP3 — High priority

> Moved here from the Completed section on 2026-12-05 (repository audit):
> these cases were never run and stay Pending. TI-01 to TI-05 record the
> behavior **before** TP1/TP2 and the companion (SC2); TI-06 to TI-18 check
> the implemented behavior. Consolidating TI-01 to TI-05 is proposed in the
> [repository audit](../development/repository-audit-2026-12.md#8-qa-findings),
> not done: only the PO closes or drops a case.

Added 2026-12-02 ([audit](../discovery/target-info-jade-parity-audit.md)).
These cases confirm the audit's findings in the PO's environments **before**
any Target Info change; they do not test new behavior. Use a disposable
singleplayer world and the PO's Paper test server without installing or
changing anything on the server. Record whether Jade is present on the
client and on the server.

- [ ] **TI-01 — Wolf or cat owner online and offline** · High · Status: Pending
  - Preconditions: a wolf tamed by player A; Unified and, separately, Jade on player B's client.
  - Steps: look at the wolf with A online, then with A offline; on the Paper server and in singleplayer (open to LAN if needed).
  - Expected (audit §8): Unified names A while A is online or loaded, and says "unknown player" when A is offline; Jade may still name A (server part or Mojang lookup).
  - Observations / evidence:

- [ ] **TI-02 — Tamed horse, llama or camel owner** · High · Status: Pending
  - Preconditions: a horse (and a llama or camel) tamed by the tester.
  - Steps: look at it with Unified, then with Jade; on Paper and in singleplayer.
  - Expected (audit §6 I-1): Unified shows no owner line (the finding to fix in BL-TI1); Jade names the owner in singleplayer and, without its server part, shows no owner on Paper.
  - Observations / evidence:

- [ ] **TI-03 — Trial spawner cooldown with Jade** · High · Status: Pending
  - Preconditions: a completed trial spawner in `COOLDOWN`; Jade on the client.
  - Steps: look at it on the Paper server (no Jade on the server) and in singleplayer.
  - Expected (audit §7.2): Jade shows a cooldown only in singleplayer (or with a Jade-compatible server plugin); Unified shows no cooldown in either.
  - Observations / evidence:

- [ ] **TI-04 — Ominous spawner and vault states** · Medium · Status: Pending
  - Preconditions: a Trial Chamber with normal and Ominous spawners and vaults.
  - Steps: look at each with Unified and with Jade, before and after unlocking a vault.
  - Expected (audit §4.5): neither mod shows the spawner or vault state, the Ominous flag or vault eligibility today; record what each shows.
  - Observations / evidence:

- [ ] **TI-05 — The PO's original observation** · High · Status: Pending
  - Preconditions: the same server, world and animal as the original report.
  - Steps: reproduce the wrong owner seen with Unified; note the environment (Paper or singleplayer, Jade on the server or not) and the owner's state (online, offline, horse family).
  - Expected: answers Q-TI16 and confirms which of I-1 and I-3 applies.
  - Observations / evidence:

TI-01 and TI-02 describe the behavior before TP1 (up to `c6940b4`); TI-06
and TI-07 check TP1 ([target-info-v1 §19](../qol/specifications/target-info-v1.md#19-tp1-tame-and-owner-accuracy-implemented-2026-12-02)).

- [ ] **TI-06 — TP1: wolf or cat owner online, then offline** · High · Status: Pending
  - Preconditions: a build with TP1; player A tames a wolf; player B runs Unified. Paper test server, then singleplayer opened to LAN.
  - Steps: B looks at the wolf while A is online; A logs off; B looks again; B reconnects and looks again. Repeat with two wolves of two different owners.
  - Expected: `Owner: A` while A is online; still `Owner: A` after A logs off in the same session; after B reconnects, `Owner: A` only if Minecraft's local name cache knows A, else `Tamed (owner name unavailable)`; never a UUID, never the other owner's name. Record what Jade shows, without claiming parity.
  - Observations / evidence:

- [ ] **TI-07 — TP1: tamed and wild horse family** · High · Status: Pending
  - Preconditions: a build with TP1; a wild horse, a tamed horse, a tamed llama or donkey, a camel; Paper and singleplayer; English and Portuguese.
  - Steps: look at each animal.
  - Expected: wild: no owner row; tamed: `Tamed` / `Domado` only, never a name and never "wild"; camel: no owner row (camels need no taming).
  - Observations / evidence:

TI-08 to TI-12 check TP2 ([target-info-v1 §20](../qol/specifications/target-info-v1.md#20-tp2-trial-chambers-implemented-2026-12-02)) in a real Trial Chamber: a disposable singleplayer world, then the PO's Paper test server without Jade or any Unified server part (nothing installed or changed on it). English and Portuguese.

- [ ] **TI-08 — Trial Spawner states** · High · Status: Pending
  - Preconditions: a build with TP2; a Trial Chamber with normal spawners; survival.
  - Steps: look at a spawner before approaching it, while fighting (active), right after the last mob dies (preparing and ejecting reward), and afterwards (cooldown).
  - Expected: `State:` follows Waiting for players → Active → Preparing reward → Ejecting reward → Cooling down; `Mob: <type>` matches the spinning mob; no time, number or countdown anywhere while cooling down.
  - Observations / evidence:

- [ ] **TI-09 — Ominous spawners and vaults** · High · Status: Pending
  - Preconditions: Bad Omen or Trial Omen; the same chamber.
  - Steps: look at spawners and vaults before and after they turn Ominous; compare with normal ones.
  - Expected: `Ominous` / `Sombrio` only on Ominous blocks; states as in TI-08.
  - Observations / evidence:

- [ ] **TI-10 — Vault before and after your own reward** · High · Status: Pending
  - Preconditions: a normal and an Ominous vault; a matching key; ideally a second player.
  - Steps: approach the vault; look at it; unlock it with the key; look again after the ejection; step out of range and back.
  - Expected: `State: Active` and `Reward available to you` before unlocking; during unlocking and ejection no reward row; afterwards no reward row and never an "already claimed" row; if the second player has not claimed, the vault may stay `Active` for them without a reward row for you.
  - Observations / evidence:

- [ ] **TI-11 — Reconnect and chunk reload** · Medium · Status: Pending
  - Preconditions: a spawner in cooldown and a vault you can still unlock.
  - Steps: disconnect and reconnect; separately, walk far enough to unload the chunk (or lower the render distance) and come back.
  - Expected: after each, the spawner shows `Cooling down` (no time) and its mob; the vault shows its state and, when back in range, `Reward available to you` again.
  - Observations / evidence:

- [ ] **TI-12 — Paper server parity of the client-only data** · High · Status: Pending
  - Preconditions: the PO's Paper test server without Jade or Unified server support; the same checks as TI-08 to TI-10.
  - Steps: repeat TI-08 to TI-10 on Paper; record what Jade shows on the same blocks, without claiming parity.
  - Expected: identical Unified rows on Paper and in singleplayer.
  - Observations / evidence:

TI-13 to TI-18 check TP3 ([target-info-v1 §21](../qol/specifications/target-info-v1.md#21-tp3-vanilla-block-information-implemented-2026-12-03)): a disposable singleplayer world, then the PO's Paper test server (nothing installed or changed on it). English and Portuguese.

- [ ] **TI-13 — Natural and placed mob spawners** · Medium · Status: Pending
  - Preconditions: a natural dungeon or mineshaft spawner; a spawner placed in Creative, empty, then set with a spawn egg.
  - Steps: look at each.
  - Expected: natural and egg-set spawners show `Mob: <type>` matching the spinning mob; the empty one shows `Mob: unknown`; no delay or countdown anywhere.
  - Observations / evidence:

- [ ] **TI-14 — Note block pitch and instrument** · Medium · Status: Pending
  - Steps: tune a note block through several clicks (0 → 12 → 24); change the block under it (dirt, gold, wood, glass) and place a mob head on top.
  - Expected: `Note: F♯ (0)`, `(12)`, `(24)` and the names between; the instrument follows the block below; with a head on top, the head's name and no note row.
  - Observations / evidence:

- [ ] **TI-15 — Composter levels** · Medium · Status: Pending
  - Steps: fill a composter item by item until bone meal is ready; collect it.
  - Expected: `Compost: n/7` rising, then `Ready to collect`; back to `Compost: 0/7` after collecting; never a time.
  - Observations / evidence:

- [ ] **TI-16 — Hopper and redstone** · Medium · Status: Pending
  - Steps: look at a hopper; power it with a lever, a redstone block and a torch; unpower it.
  - Expected: `Enabled` / `Disabled by redstone` follow the signal; never `Locked`; the hopper's contents are never shown.
  - Observations / evidence:

- [ ] **TI-17 — Water, powder snow and lava cauldrons** · Medium · Status: Pending
  - Steps: fill and empty a cauldron with buckets and bottles; let powder snow accumulate; place lava.
  - Expected: `Empty`, `Level: 1/3` to `3/3` for water and powder snow, `Full` for lava.
  - Observations / evidence:

- [ ] **TI-18 — TNT and Paper parity** · Medium · Status: Pending
  - Steps: look at normal TNT and at `tnt[unstable=true]` (placed by an operator in a disposable world); repeat TI-13 to TI-17 on the Paper server.
  - Expected: normal TNT: no row; unstable: `Unstable: ignites when broken`, no fuse; Paper rows identical to singleplayer.
  - Observations / evidence:

TI-19 to TI-21 check TP4 ([target-info-v1 §24](../qol/specifications/target-info-v1.md#24-tp4-client-synced-entity-details-implemented-2026-12-13)) on 26.3 and 26.4, in a disposable world, English and Portuguese.

- [ ] **TI-19 — Villagers and zombie villagers** · Medium · Status: Pending
  - Steps: look at an unemployed villager, a nitwit, a villager with a job before and after trading up a level, and a zombie villager before and after a splash potion of Weakness plus a golden apple.
  - Expected: `Profession: …` always; `Level: Novice (1/5)` and so on only with a job, updating after the level-up; `Converting to a villager` only after the cure starts, without any time; Portuguese names match the game's own.
  - Observations / evidence:
- [ ] **TI-20 — Horses, llamas and armor** · Medium · Status: Pending
  - Steps: look at several wild horses, a donkey, a llama and a camel; put horse armor on a tamed horse and wolf armor on a tamed wolf; look at a baby horse.
  - Expected: horses and donkeys show `Speed: … blocks/s` and `Jump: … blocks` that differ between animals and feel right when ridden; llamas show `Strength: N/5` only; camels neither; armor rows appear with the armor and disappear without it; babies show `Baby`.
  - Observations / evidence:
- [ ] **TI-21 — Lectern, jukebox and the setting** · Low · Status: Pending
  - Steps: put a book on a lectern and take it; insert a disc in a jukebox and eject it; turn "Entity details" off in Unified Settings and look at a villager; repeat on the PO's Paper server.
  - Expected: lectern and jukebox rows follow at once, never naming the book or disc; with the setting off a villager shows only name, health and source; rows identical on the server.
  - Observations / evidence:

TI-22 checks TI-O1 ([target-info-v1 §25](../qol/specifications/target-info-v1.md#25-ti-o1-server-backed-entity-owners-implemented-2026-12-13)) with two real people; the automated scenes cover one player.

- [ ] **TI-24 — Entity timers in normal play** · Medium · Status: Pending
  - Steps: on the PO's Fabric (26.3 or 26.4) and Paper 26.3 servers, breed two cows and look at the parents and the calf; feed the calf wheat; lock a calf with a golden dandelion; cure a zombie villager (with and without iron bars nearby); look at a laying chicken, an armadillo and a farmer before and after it restocks; turn "Entity timers" off; `/unified config set providers.entity_timers false`.
  - Expected: rows count down smoothly; feeding shortens the growing-up time within a few seconds; a locked calf shows "Age locked" and no growing-up time; the cure time never runs out before the cure; no scute row on Paper; with the setting or the provider off only the usual rows; never UUIDs or player data; no lag.
  - Observations / evidence:
- [ ] **TI-23 — Block progress in normal play** · Medium · Status: Pending
  - Steps: on the PO's Fabric (26.3 or 26.4) and Paper 26.3 servers, look at a furnace smelting a stack, a blast furnace, a smoker, a brewing stand mid-brew, a beehive as bees come and go, a comparator reading a chest (Fabric) and a lectern while another player turns pages; turn "Block progress" off; `/unified config set providers.block_progress false`.
  - Expected: rows count down smoothly and restart for each item; percentages only where a total is known (no fuel % on Paper, no comparator row on Paper); changes appear within a few seconds; never items, recipes or book text; with the setting or the provider off only the usual rows; no lag.
  - Observations / evidence:
- [ ] **TI-22 — Owners with a second player** · Medium · Status: Pending
  - Steps: on the PO's Fabric (26.3 or 26.4) and Paper 26.3 test servers, a second player tames a horse and a wolf; the PO looks at both while that player is online, then after they log off; then `/unified config set providers.entity_owner_names false` and look at a new horse they tamed; finally `providers.entity_owner false`.
  - Expected: `Owner: <their name>` online and offline (from the server's cache); with names off `Tamed (owner name unavailable)` for the horse; with the provider off the horse shows `Tamed` and the wolf keeps its client-side row; never a UUID; no lag.
  - Observations / evidence:

### Enhanced Statistics (`enhanced_statistics`) — Medium priority

**Implemented 2026-11-29** ([spec §15](../qol/specifications/enhanced-statistics-v1.md#15-v1-implementation-implemented-2026-11-29)).
The automated game test covers these paths; it does not replace them. Use
production JARs, in a disposable world or the PO's Paper test server.

### Settings import and export — Medium priority

- [ ] **CB-01 — Move settings to another instance** · Medium · Status: Pending
  - Preconditions: two test instances with Unified, ideally on different Minecraft versions; not a personal instance.
  - Steps: Settings Home → Import and export → Export; copy the file to the other instance by "Open folder" or by dropping it on the window; import; restart; then import the "before-import" file and restart again.
  - Expected: the preview is easy to understand; the second instance has the first one's settings and keys; the backup brings the old ones back.
  - Observations / evidence:

### Container Access (`container_access`) — Medium priority

- [ ] **CA-01 — Everyday storage room** · Medium · Status: Pending
  - Preconditions: a test world with labelled chests (signs, item frames, hanging signs).
  - Steps: open containers through their labels for a few minutes, with tools and blocks in hand; edit a sign and turn a framed item by sneaking.
  - Expected: it feels like clicking the container; nothing is placed, thrown or turned by accident; editing by sneaking is easy to discover.
  - Observations / evidence:
- [ ] **CA-02 — Server with protection or sign shops** · Medium · Status: Pending
  - Preconditions: a test server with a claim or shop plugin.
  - Steps: click labels in and outside a claim; use a shop sign plainly and while sneaking; turn off wall signs and try again.
  - Expected: refusals look like a direct click's; the shop works while sneaking and with the setting off.
  - Observations / evidence:

### Light Overlay (`light_overlay`) — Medium priority

- [ ] **LO-01 — Readability in a real world** · Medium · Status: Pending
  - Preconditions: a test world with a cave, a house and snow or sand; set the Light Overlay key in Controls.
  - Steps: press the key and walk through the three places by day and night; turn around; try both light types together.
  - Expected: numbers are readable at a glance, stay upright and never cover what you are doing; 12 by 6 blocks is a sensible default.
  - Observations / evidence:
- [ ] **LO-02 — Lighting up a cave** · Medium · Status: Pending
  - Preconditions: as LO-01, with the spawn-surface frame on.
  - Steps: place and break torches, open a hole to the sky, use slabs and carpets.
  - Expected: numbers change at once; the frame's setting and note read as an estimate, not a promise.
  - Observations / evidence:
- [ ] **LO-03 — Multiplayer and largest range** · Low · Status: Pending
  - Preconditions: a test server; ranges at 32 and 16.
  - Steps: fly around, change dimension, reconnect.
  - Expected: no numbers from the previous place; the game stays as smooth as you find acceptable.
  - Observations / evidence:

### Enhanced Debug (`enhanced_debug`, ED0–ED2.1) — Medium priority

**Implemented 2026-12-21; accepted 2026-12-22; ED2.1 2026-12-22**
([spec](../qol/specifications/enhanced-debug-v1.md)). The ED-DEBUG game test
covers the logic on Fabric 26.3 and 26.4; these cases check what only a
person can judge (readability, feel, real servers). Use production JARs in a
dedicated test instance and a disposable world.

The PO's manual validation of 2026-12-22 (21 PASS, 0 FAIL;
[spec §9.4](../qol/specifications/enhanced-debug-v1.md#94-manual-qa-po-2026-12-22))
closed ED-01 to ED-07, ED-09 and ED-13 to ED-15 (moved to
[Completed](#enhanced-debug-ed0ed2)). The cases below stay pending: the
report did not cover them, or covered them only in part. The consolidated
manual QA before release still applies.

- [ ] **ED-08 — Label placement** · Medium · Status: Pending
  - Steps: look at groups near and far, at the screen edges, with boss bars and Target Info visible.
  - Expected: one label above the group, never behind the camera, never over Target Info, never through walls for other blocks.
  - Observations / evidence: PO report 2026-12-22: Target Info coexistence and coexistence with other HUDs PASS. Not reported: groups near and far, screen edges, behind the camera.
- [ ] **ED-10 — Multiplayer** · Medium · Status: Pending
  - Steps: count mobs on a dedicated Fabric server, a Paper server and a vanilla server, without Unified Server.
  - Expected: counts of the entities the client tracks; no errors; nothing sent to the server.
  - Observations / evidence: PO report 2026-12-22: real Paper multiplayer (the PO's own server) PASS. Not reported: dedicated Fabric and vanilla servers.
- [ ] **ED-11 — Reduced debug info and F1** · Low · Status: Pending
  - Steps: enable the accessibility option "Reduced Debug Info", then the `reduced_debug_info` game rule; press F1.
  - Expected: metric and label hidden in each case; back when turned off.
  - Observations / evidence: PO report 2026-12-22: F1 behavior PASS. Not reported: reduced debug info (accessibility option and game rule).
- [ ] **ED-12 — Other debug mods** · Low · Status: Pending
  - Steps: add a mod that registers F3 entries.
  - Expected: its entries keep their look until colored, and can then be colored.
  - Observations / evidence: Not covered by the PO report of 2026-12-22.
- [ ] **ED-16 — ED2.1: Food HUD line as a Unified metric** · Medium · Status: Pending
  - Preconditions: a build with ED2.1 (2026-12-22), Enhanced Debug and Food HUD on.
  - Steps: open F3; F3 + F6 and search "food"; Unified Settings → Enhanced Statistics → Unified debug metrics; try Off, Overlay, Always and a color for "Food and saturation (Food HUD)"; turn the Food HUD off and on.
  - Expected: the food line appears exactly once, with the overlay by default; F3 + F6 has no `qol_unified:food_hud` row; modes and color apply at once, persist and are independent of the mob count; no line while the Food HUD is off; the HUD bar, previews and tooltips are unchanged.
  - Observations / evidence:
- [ ] **ED-17 — ED2.1: migration of an existing configuration** · Medium · Status: Pending
  - Preconditions: a dedicated test instance whose configuration came from a pre-ED2.1 build, with the food line set to Always in F3 + F6 (and optionally recolored).
  - Steps: start the ED2.1 build; open F3 with the overlay closed; open the metric section; look in `config/qol_unified/backups/`.
  - Expected: the food line stays Always (and keeps its color); the mob count is Overlay unless it was customized; a pre-migration backup exists; `debug-profile.json` and the other F3 + F6 entries are unchanged.
  - Observations / evidence:
- [ ] **ED-18 — ED2.1: Settings search** · Low · Status: Pending
  - Steps: in Unified Settings search "mobs", "food", then the Portuguese names after switching language.
  - Expected: both metrics are found as Enhanced Statistics results; choosing one opens that page at the metric's row.
  - Observations / evidence:

### Inventory Search (`inventory_search`) — Medium priority

**Implemented 2026-11-28** ([spec §15](../qol/specifications/inventory-search-v1.md#15-v1-implementation-implemented-2026-11-28)).
The automated game test covers these paths; it does not replace them. Use
production JARs with Fabric API and Fabric Language Kotlin, in disposable
worlds only.

- [ ] **IS-09 — Search row above the container (MG2)** · Medium · Status: Pending
  - Added 2026-12-01 ([modular-inventory-gui-v1 §17](../qol/specifications/modular-inventory-gui-v1.md#17-mg2-implementation-record-inventory-search-2026-12-01)).
  - Steps: on Windows 11 with **Inventory Profiles Next** installed, open a
    large chest, a single chest and the player inventory at GUI scales 2, 3
    and auto, at 1080p and 720p. Repeat with Inventory Tabs on (experimental
    gate Yes). Use Ctrl+F, click the field, type, press Escape.
  - Expected: the field is in its own row directly above the container (below
    the tabs when they are shown, since MG3) and never covers the title, a slot or an Inventory
    Profiles Next button; at small sizes the icon or nothing appears in the
    title row, never over a button. Record whether KI-IS1 still occurs.
- [ ] **IS-10 — Unified matching, tags and the wider field (US2.1)** · High · Status: Pending
  - Added 2026-12-10 ([inventory-search-v1 §15.11](../qol/specifications/inventory-search-v1.md#1511-unified-search-matching-and-adaptive-width-us21-2026-12-10)); a client JAR built at or after the US2.1 commit; disposable world; Português (Brasil).
  - Steps: carry an oak log, oak planks, Flint and Steel, Elytra and a diamond pickaxe; in the player inventory, a chest, a large chest and a Shulker Box search `tronco`, `oak log`, `isqueiro`, `picareta diamond`, `elyrta`, `minecraft:oak_log`, `minecraft:logs`, `#minecraft:logs`, `#logs`, `minecraft:diamond_pickaxe`. Move or add items while a query is active. Turn Unified Search off and repeat a few queries; then turn Inventory Search off and search `isqueiro` in the creative inventory. Try GUI scales 2, 3 and auto, a window resize, and Inventory Tabs on (experimental gate Yes).
  - Expected: names, English names, the alias and the typo are found; `minecraft:logs` finds nothing; the two tag queries mark only logs; only slots are marked, nothing moves; marks follow moved and added items; Inventory Search keeps working with Unified Search off and the creative search with Inventory Search off; `minecraft:diamond_pickaxe` is fully visible above the player inventory and chests, scrolls in the large chest's title row; the field never covers a slot, a tab or another button.
  - Observations / evidence:

- [ ] **IS-11 — Search inside containers and the Search category (US2.2)** · High · Status: Pending
  - Added 2026-12-10 ([inventory-search-v1 §15.12](../qol/specifications/inventory-search-v1.md#1512-search-inside-containers-and-the-search-category-us22-2026-12-10)); a client JAR built at or after the US2.2 commit; disposable world; Português (Brasil).
  - Steps: open Unified Settings → Unified: QoL: check the **Busca** category holds Busca no Inventário and Unified Search, and Inventário still holds Shulker Preview, Inventory Mouse Tweaks and Inventory Tabs; check **Buscar dentro de containers** is on. Fill a Shulker Box with Flint and Steel, oak planks and Elytra; a bundle with a diamond pickaxe and copper ingots; a bundle holding a bundle holding Elytra. In the player inventory, a chest and a large chest search `isqueiro`, `oak planks`, `elitros`, `picareta diamond`, `#minecraft:planks`, `minecraft:copper_ingot`, `trouxa`, `copper` (with a Hopper in the inventory) and `elyrta`. Take an item out of a box while its query is active. Turn **Buscar dentro de containers** off, then on, with a query active. Turn Shulker Preview off and search again. Restart the game and check the setting kept its value.
  - Expected: a slot whose own item matches keeps the yellow frame; a box or bundle that only holds a match gets a turquoise frame and its depth (1, or 2 for the bundle in a bundle) in the top-left corner, never over the count, a bar or Shulker Preview's icon; `trouxa` frames bundles yellow even when they hold another bundle; `copper` does not add the Hopper; the count is the number of framed slots; removing the item updates the frame at once; with the setting off only direct matches remain; Shulker Preview off changes nothing; nothing moves; the setting survives a restart.
  - Observations / evidence:

### Shulker Preview (`shulker_preview`) — Medium priority

SP1 (2026-12-10, [spec §17](../qol/specifications/shulker-preview-v1.md#17-sp1-two-capacity-bars-in-the-preview-approved-2026-12-10)); a client JAR built at or after the SP1 commit; disposable world.

- [ ] **SP-01 — Two capacity bars** · Medium · Status: Pending
  - Steps: fill Shulker Boxes of different colours with: 1,640 bamboo blocks and 14 signs (27 slots); one cobblestone in each of the 27 slots; 27 swords; 9 swords, 9 stacks of 16 Ender Pearls and 9 stacks of 64 stone; three partial slots; nothing. Hover each in the inventory and a chest, then hold Shift. Try GUI scales 1 to 4 and auto in a large and a small window.
  - Expected (tooltips): in both previews the upper bar (blue, red when full) shows item capacity and the turquoise bar below it the occupied slots: bamboo and signs, upper bar almost full and turquoise full; one per slot, upper bar a sliver and turquoise full; swords and mixed limits, both full (upper bar red); three slots, both short; the empty box shows the vanilla tooltip. Counts, kinds, contents, the slot icon is unchanged (the slot's own bars are SP-02); the bars never overlap text or the grid at any scale.
  - Observations / evidence:
- [ ] **SP-02 — Two capacity bars on the slot (SP1.1)** · Medium · Status: Pending
  - Added 2026-12-10 ([spec §17.4](../qol/specifications/shulker-preview-v1.md#174-sp11-both-bars-on-the-slot-overlay-approved-2026-12-10)); a client JAR built at or after the SP1.1 commit; the boxes of SP-01.
  - Steps: look at the boxes in the hotbar, the inventory, a chest and the creative inventory without hovering, at GUI scales 1 to 4 and auto. Search `bamboo`, then the box's colour name (`green shulker`), with Inventory Search. Turn **Slot icon** off, then Shulker Preview off.
  - Expected: under each box a blue bar (red when full) with a turquoise bar right below it, both inside the slot: bamboo and signs, blue almost full and turquoise full; one per slot, blue a sliver and turquoise full; swords and mixed limits, both full; three slots, both short. Search frames (yellow, turquoise with the depth digit) stay fully visible and distinct from the bars; nothing covers a count or another item's bar. With Slot icon or the feature off, no bars. Tooltips unchanged.
  - Observations / evidence:

### Effect HUD (`effect_hud`) — High priority

Implemented 2026-12-10 (EH1, [spec](../qol/specifications/effect-hud-v1.md)); approved pre-freeze exception. A client JAR built at or after the EH1 commits; a disposable singleplayer world in Creative or Survival on Peaceful; Português (Brasil) and English. `@s` targets yourself. Never test high amplifiers of Levitation, Jump Boost, Instant Damage or Wither.

- [ ] **EH-01 — Several effects and levels** · High · Status: Pending
  - Steps: `/effect give @s speed 120 0`, `/effect give @s strength 120 1`, `/effect give @s haste 120 2`, `/effect give @s weakness 120 0`, `/effect give @s mining_fatigue 120 1`, `/effect give @s slowness 120 3`.
  - Expected: the panels keep vanilla's positions, rows (beneficial on top, harmful below), order and backgrounds; each has a thin bar at the bottom edge, under the icon, and its level top right: I, II, III, I, II, IV; no names, no countdowns.
  - Observations / evidence:
- [ ] **EH-02 — High levels and numeral format** · High · Status: Pending
  - Steps: `/effect give @s luck 60 255`, `/effect give @s unluck 60 254`, `/effect give @s haste 60 99`, `/effect give @s night_vision 60 49`, `/effect give @s speed 60 9`. Then turn **Usar números romanos** off and on in Unified Settings → HUD de Efeitos, with the effects active. Try GUI scales 1, 2, 3, 4 and auto and a small and a maximised window.
  - Expected: CCLVI, CCLV, C, L, X (256, 255, 100, 50, 10 with the setting off), switching at once; long numerals shrink to fit the panel, never cut off and never leaving it; readable over light and dark icons at every scale.
  - Observations / evidence:
- [ ] **EH-03 — Bar progress, refresh and replacement** · High · Status: Pending
  - Steps: `/effect give @s speed 20 0`; watch 10 seconds; `/effect give @s speed 60 0`; wait; `/effect give @s speed 5 2`; wait 5 seconds; `/effect clear @s speed`.
  - Expected: the bar shrinks from right to left with the elapsed part dark but visible; about half after 10 s; the refresh fills it again; the level-III replacement shows III and a full bar; after it ends, level I returns with a full bar for its remaining time; clearing removes the panel. The vanilla blink in the last 10 seconds still happens.
  - Observations / evidence:
- [ ] **EH-04 — Infinite and ambient effects** · Medium · Status: Pending
  - Steps: `/effect give @s night_vision infinite 0`; stand in a beacon's range (Haste or Speed); stand near an activated conduit in water if available.
  - Expected: the infinite effect shows a full dashed bar that never shrinks; the beacon effect keeps vanilla's ambient (blue-edged) background and its bar refills every few seconds instead of emptying.
  - Observations / evidence:
- [ ] **EH-05 — Hidden icons, hidden HUD and screens** · High · Status: Pending
  - Steps: `/effect give @s haste 60 1 true` (particles and icon hidden); press F1; open the inventory with effects active; switch to Spectator mode and back.
  - Expected: the hidden effect never shows a panel, bar or level; F1 hides everything as in vanilla; the inventory's own effect list is unchanged and the top-right panels behave as in vanilla while it is open; Spectator behaves as in vanilla.
  - Observations / evidence:
- [ ] **EH-06 — Joining, leaving and death** · Medium · Status: Pending
  - Steps: give `speed 120 0`, wait 60 s, save and quit to title, rejoin; then die (`/kill @s`) with effects active and respawn; then join a test server if available.
  - Expected: after rejoining the bar starts full for the remaining time (documented limitation); after death no stale panels; nothing in the world or the save changes.
  - Observations / evidence:
- [ ] **EH-07 — Settings** · High · Status: Pending
  - Steps: in Unified Settings → Unified: QoL → HUD e Informações → HUD de Efeitos, check the three settings and the note; turn each off and on with effects active; turn **Mostrar nível do efeito** off; set **Usar números romanos** off while the level is shown, hide the level, show it again; restart the game.
  - Expected: each change applies at once; with the level off no level is shown and **Usar números romanos** is greyed out with its value kept; showing the level again uses the kept format; choices survive a restart; English and Portuguese texts read naturally.
  - Observations / evidence:
- [ ] **EH-08 — Feature off and other HUD features** · Medium · Status: Pending
  - Steps: turn HUD de Efeitos off and on with effects active; with it on, check Food HUD (Hunger effect shaking icons), Target Info and a resource pack that changes `hud/effect_background` if available.
  - Expected: off is exactly vanilla; on again, bars start full; Food HUD and Target Info unchanged; the resource pack's panel textures are used.
  - Observations / evidence:

### Armor HUD (`armor_hud`) — High priority

Implemented 2026-12-10 (FR1, [spec](../qol/specifications/armor-hud-v1.md)); final pre-freeze refinement. A client JAR built at or after the FR1 commits; a disposable singleplayer world in Survival on Peaceful; Português (Brasil) and English. `@s` targets yourself.

- [ ] **AH-01 — Full set and damage** · High · Status: Pending
  - Steps: `/item replace entity @s armor.head with netherite_helmet[enchantments={protection:4}]`, `/item replace entity @s armor.chest with diamond_chestplate[damage=264]`, `/item replace entity @s armor.legs with iron_leggings[damage=220]`, `/item replace entity @s armor.feet with leather_boots`. Look at the hotbar with the offhand empty, then holding a shield.
  - Expected: four pieces just left of the offhand slot, helmet to boots, without slot frames (FR1.1 default; AH-07 covers the frames); the helmet glints; vanilla's durability bars (half on the chestplate, almost empty and red on the leggings, none on the undamaged pieces). Nothing moves when the shield is put in the offhand; no overlap with the offhand slot, hotbar, hearts, armor or food.
  - Observations / evidence:
- [ ] **AH-02 — Missing pieces, Elytra and non-armor heads** · High · Status: Pending
  - Steps: remove the chestplate (`/item replace entity @s armor.chest with air`), then wear `elytra[damage=400]`; put a `carved_pumpkin` on the head; remove everything.
  - Expected: an empty slot where the chestplate was, the others in place; the Elytra and the pumpkin drawn as in the inventory; with nothing worn, no strip at all.
  - Observations / evidence:
- [ ] **AH-03 — Numeric durability** · High · Status: Pending
  - Steps: with the AH-01 set, turn **Mostrar durabilidade numérica** on in Unified Settings → HUD de Armadura; then wear the Elytra and the pumpkin; turn it off.
  - Expected: off by default; when on, at once, a small white number (75 % of the text size) above each damageable piece (407, 264, 5, 65), never over the icon or the bar, readable and not touching its neighbours; none above the pumpkin; gone at once when off.
  - Observations / evidence:
- [ ] **AH-04 — Left hand, GUI scales and window sizes** · Medium · Status: Pending
  - Steps: set Options → Skin Customization → Main Hand: Left; try GUI scales 1 to 4 and auto in a small and a maximised window.
  - Expected: the offhand slot and the strip move to the right of the hotbar, mirrored; at every scale the strip either fits without overlap or, on a window too narrow for it (for example a 640 × 480 window at GUI scale 2), is not drawn; nothing clipped.
  - Observations / evidence:
- [ ] **AH-05 — F1, spectator, creative and the feature off** · Medium · Status: Pending
  - Steps: press F1; switch to spectator, then creative, then survival; turn the feature off and on in Unified Settings.
  - Expected: hidden with F1 and in spectator; shown in creative and survival; off restores vanilla at once, on brings it back.
  - Observations / evidence:
- [ ] **AH-07 — Slot frames, number position and size (FR1.1)** · High · Status: Pending
  - Steps: with the AH-01 set, in Unified Settings → HUD de Armadura: (1) with **Mostrar durabilidade numérica** off, look at **Posição da durabilidade numérica** and **Tamanho da durabilidade numérica**; (2) turn **Mostrar molduras dos slots** on and off, also with the leggings removed; (3) turn numbers on and try Acima/Abaixo with 50 %, 75 % and 100 %, with and without frames; (4) with Abaixo and 100 %, try GUI scales 1 to 4 and auto, and Main Hand: Left; (5) compare the Vanilla / QoL ON sample with the HUD after each change; restart the game.
  - Expected: (1) both greyed out, values kept; (2) off: only icons, glint and bars, nothing where the leggings were, the other pieces in place; on: the hotbar-style frame at the same place; (3) numbers readable at every size, above or below the pieces (or their frame), never over an icon or bar; (4) below, nothing cut off at the bottom of the screen, the strip slightly raised but still beside the offhand slot and below the chat, mirrored for the left hand; (5) the sample matches; choices kept after the restart.
  - Observations / evidence:
- [ ] **AH-06 — Modded or resource-pack equipment (optional)** · Low · Status: Pending
  - Steps: with a mod or resource pack that adds or retextures armor, wear its pieces.
  - Expected: drawn with their own textures and bars, like in the inventory; a number only when the piece has durability.
  - Observations / evidence:

### Enhanced Item Tooltip (`enhanced_item_tooltip`) — High priority

Implemented 2026-12-10 (FR1, [spec](../qol/specifications/enhanced-item-tooltip-v1.md)); final pre-freeze refinement. Same build and world as Armor HUD; Português (Brasil) and English. Give items with `/give @s <item>`.

- [ ] **ET-01 — Durability in normal tooltips** · High · Status: Pending
  - Steps: hover `netherite_sword[damage=1]`, an undamaged `diamond_pickaxe`, `elytra[damage=100]`, `stone`, `diamond_pickaxe[unbreakable={}]`.
  - Expected: "Durabilidade: 2030 / 2031", "Durabilidade: 1561 / 1561", "Durabilidade: 332 / 432" at the end of the tooltip; nothing for stone and the unbreakable pickaxe; no registry ids.
  - Observations / evidence:
- [ ] **ET-02 — F3+H** · High · Status: Pending
  - Steps: press F3+H and hover the damaged sword and the undamaged pickaxe; press F3+H again.
  - Expected: exactly one durability line on each (never two), plus vanilla's own advanced details (id, components) only while F3+H is on.
  - Observations / evidence:
- [ ] **ET-03 — Maximum enchantment levels** · High · Status: Pending
  - Steps: hover `netherite_pickaxe[enchantments={unbreaking:3,efficiency:4,mending:1,silk_touch:1}]`, `enchanted_book[stored_enchantments={sharpness:5}]`, `diamond_helmet[enchantments={binding_curse:1,protection:2}]`, `diamond_sword[enchantments={sharpness:10}]`.
  - Expected: "Inquebrável III/III", "Eficiência IV/V", "Remendo I/I", "Toque Suave I/I" in vanilla's order and gray; the book "Afiação V/V"; "Maldição do Ligamento I/I" in red; "Afiação X/V" (not clamped).
  - Observations / evidence:
- [ ] **ET-04 — Numeral format and its dependency** · High · Status: Pending
  - Steps: in Unified Settings → Informações Avançadas de Itens, turn **Usar números romanos** off; hover the pickaxe; turn **Mostrar nível máximo dos encantamentos** off; look at the Roman control; hover again; turn maximum levels back on.
  - Expected: "Inquebrável 3/3" at once; with maximum levels off the Roman control is greyed out and the line is vanilla's ("Inquebrável III", "Remendo"); turning it back on shows "3/3" again (the preference kept). Durability unaffected throughout.
  - Observations / evidence:
- [ ] **ET-05 — Settings and feature off** · Medium · Status: Pending
  - Steps: turn **Mostrar durabilidade** off; then the whole feature off; then on.
  - Expected: durability lines disappear at once (F3+H still shows vanilla's line on damaged items); with the feature off, tooltips are exactly vanilla's; on again restores everything.
  - Observations / evidence:
- [ ] **ET-07 — Enchantment-adjusted attack damage (FR1.1)** · High · Status: Pending
  - Steps: hover `netherite_sword[enchantments={sharpness:4}]`, an unenchanted `netherite_sword`, `diamond_sword` with Sharpness 1 to 5 (`[enchantments={sharpness:1}]` …), `diamond_axe[enchantments={sharpness:5}]`, `diamond_sword[enchantments={smite:5,bane_of_arthropods:5}]`, `diamond_sword[enchantments={sharpness:10}]`; press F3+H and hover the first again; then turn **Mostrar bônus de dano dos encantamentos** off and on, and the whole feature off and on. Repeat the first in English.
  - Expected: under "Na mão principal:", " Dano de Ataque: 8 + 2.5 = 10.5" (English " Attack Damage: 8 + 2.5 = 10.5") in place of " 8 Dano de Ataque", once, with "+ 2.5" in blue; unenchanted unchanged; Sharpness 1–5 on the diamond sword: 7 + 1 = 8, 7 + 1.5 = 8.5, 7 + 2 = 9, 7 + 2.5 = 9.5, 7 + 3 = 10; axe 9 + 3 = 12; Smite and Bane: vanilla line, no bonus (they only apply to some mobs); Sharpness X: 7 + 5.5 = 12.5; F3+H: the same single line; setting or feature off: vanilla's line at once; Attack Speed and every other line unchanged throughout.
  - Observations / evidence:
- [ ] **ET-08 — Datapack-changed damage enchantments (optional)** · Low · Status: Pending
  - Steps: in a world with a datapack that changes `minecraft:sharpness`'s `minecraft:damage` effect (for example `base` 2) or adds a damage enchantment, hover a sword with it; check the Unified Settings sample too.
  - Expected: the bonus follows the datapack's definition (Sharpness I with base 2: 8 + 2 = 10); an effect with requirements adds nothing; no crash or doubled line.
  - Observations / evidence:
- [ ] **ET-09 — Enchanting table offers (ET1.1 regression)** · High · Status: Pending
  - Steps: survival, a table with bookshelves, an enchantable item and lapis; hover each offer with **Usar números romanos** off, then on; turn **Mostrar nível máximo dos encantamentos** off; turn the feature off; repeat in English; compare with an enchanted book of the offered enchantment.
  - Expected: "Estocada 3/3 . . . ?" (or the offered enchantment and level, with its own maximum), Roman "III/III", vanilla "Estocada III . . . ?" with maximum levels or the feature off; costs, the level requirement, gray/red availability and the "?" unchanged; offers without a clue show no tooltip.
  - Automated: AT2-TOOLTIP (ET1.1 step, `run-oswg42nq`, PASS) with synchronized-offer fixtures; real random offers and bookshelf layouts remain for this check.
  - Observations / evidence:
- [ ] **ET-06 — Modded or datapack enchantments (optional)** · Low · Status: Pending
  - Steps: with a mod or datapack that adds enchantments, hover an item carrying one.
  - Expected: its localized name with level/maximum from its own definition.
  - Observations / evidence:

### Settings comparisons (FR1 audit) — Medium priority

Implemented 2026-12-10 ([settings-ux §21](../qol/design/settings-ux-v1.md#21-fr1-comparison-audit-implemented-2026-12-10)). Unified Settings opened in a world and on the title screen; Português (Brasil) and English.

- [ ] **FC-01 — New comparisons** · Medium · Status: Pending
  - Steps: open the pages of HUD de Efeitos, HUD de Armadura, Informações Avançadas de Itens, Busca no Inventário and Cabeças no chat and scroll to the comparison.
  - Expected: each shows a Vanilla and a QoL ON sample that matches what the feature does in game; nothing overlaps the panel or the settings below; scrolling works.
  - Observations / evidence:
- [ ] **FC-02 — Samples follow settings** · Medium · Status: Pending
  - Steps: change Usar números romanos (Effect HUD and tooltips), Mostrar durabilidade numérica, Buscar dentro de containers, Sobreposição de saturação and Posição da cabeça, looking at each comparison.
  - Expected: the QoL ON sample changes at once to match (Arabic numbers, numbers above the armor, nested box dimmed, no saturation overlay, head before the line).
  - Observations / evidence:
- [ ] **FC-03 — Title screen and GUI scales** · Low · Status: Pending
  - Steps: open Unified Settings from the title screen; then in a world at GUI scales 1 to 4 and auto.
  - Expected: on the title screen, item-based samples (Armor HUD, tooltips, Inventory Search, Shulker Preview) show the "available in a world" note, Effect HUD and Chat Heads draw; in a world all draw crisply at every scale without clipping.
  - Observations / evidence:

### Shulker Access (`shulker_access`, SA2) — High priority

Implemented 2026-12-14 for singleplayer ([spec §17](../qol/specifications/shulker-access-v1.md#17-sa2-implementation-and-acceptance)); the formal cases run in `SA2-FABRIC`. These checks cover what automation cannot judge. Disposable worlds only.

- [ ] **SA-01 — Feel of the gestures** · High · Status: Pending
  - Steps: in survival, open a chest with a filled Shulker Box; middle-click it, move items with left, right and Shift clicks; close with Escape; then Alt + wheel over the box, Alt + left-click and Alt + right-click with a held stack.
  - Expected: every gesture does what the [gesture table](../qol/specifications/shulker-access-v1.md#104-gestures-and-bindings-implemented-sa2-proposed-until-po-review) says; nothing moves by accident; on KDE, note whether Alt + drag moving the window gets in the way.
  - Observations / evidence:
- [ ] **SA-02 — Layout on your own screens** · Medium · Status: Pending
  - Steps: GUI scales 1–4 and a small window; with the recipe book open; with JEI, REI or EMI if installed.
  - Expected: the panel never covers the container except as the popover, and clicks never reach covered slots.
  - Observations / evidence:
- [ ] **SA-03 — Settings and languages** · Medium · Status: Pending
  - Steps: QoL → Inventory → Shulker Access in English and Português (Brasil); turn quick access, the panel and the feature off in turn.
  - Expected: texts are correct in both languages; each switch disables only its part; with the feature off, middle-click and Alt behave as vanilla.
  - Observations / evidence:
- [ ] **SA-04 — Multiplayer stays read-only** · High · Status: Pending
  - Steps: join a vanilla server, a Unified Server Fabric and a LAN world as a guest.
  - Expected: no panel and no quick-access actions; the Shulker Preview works as before.
  - Observations / evidence:

**SA4 (2026-12-19):** Paper Shulker Access on Paper 26.3 build 273 ([SA4](sa4.md)). The formal cases run in `SA4-PAPER-TCP`. These checks need a person and a **disposable** Paper test server, never the PO's personal server.

- [ ] **SA-05 — SA4: installation and rollback on a disposable Paper server** · High · Status: Pending
  - Preconditions: a disposable Paper 26.3 build 277 (recommended) or 273 server; the Unified Server JAR from the SA4 build; Unified Client.
  - Steps: follow [Installation for the PO](sa4.md#installation-for-the-po): install, enable `providers.shulker_access`, grant `unified.shulker_access` with your permissions plugin, use tabs, Shift, the wheel, double-click, the swap keys and the even split on a chest, barrel and Ender Chest; then roll back (provider off, then the JAR removed).
  - Expected: everything works as on dedicated Fabric; the startup and enable warnings appear; after the rollback no tab appears, Shulker Preview keeps working and the world loads unchanged.
  - Observations / evidence:
- [ ] **SA-06 — SA4: your protection plugins** · High · Status: Pending
  - Preconditions: the disposable server with the protection, claim or logging plugins you use (for example LuckPerms, a claims plugin, CoreProtect).
  - Steps: inside and outside a protected area, try Shulker Access on a container you may not open and on one you may; check the logging plugin's records.
  - Expected: you cannot reach a container you could not open; note any plugin that should react to `UnifiedShulkerAccessEvent` but does not (expected: plugins watching only click events do not see these moves, as the warning says).
  - Observations / evidence:
- [ ] **SA-07 — SA4: refusal on another Paper build** · Medium · Status: Pending
  - Preconditions: a disposable server on any Paper build other than 26.3 builds 273, 277 and 278.
  - Steps: enable `providers.shulker_access` and run `/unified validate`.
  - Expected: `[FAIL] Provider shulker_access` with the build named; no tab in the client; Shulker Preview and Summary keep working; no error in the log.
  - Observations / evidence:
- [ ] **SA-08 — SA4.1: gestures under load and the access report** · Medium · Status: Pending
  - Preconditions: the disposable Paper server from SA-05 with the SA4.1 JARs, the provider on and the permission granted; two players with Unified Client if possible.
  - Steps:
    1. Both players run fast gestures at the same time on boxes in their own chests: Shift-drag over several cells, right-drag distribution and the wheel.
    2. Run `/unified player <name>`; remove the permission and run it again; grant it back; turn the provider off and on.
  - Expected:
    - Gestures complete without stopping partway; any short pause is the recovery.
    - No item is duplicated or lost.
    - The report reads `Shulker Access now: available`, then `unavailable, not permitted now`, then `available` (after a new observation), then `unavailable, the provider is off`.
  - Observations / evidence:
- [ ] **SA-09 — SA4.1 final: consolidated Paper checklist before the personal server** · High · Status: Pending
  - Preconditions: a **disposable** Paper 26.3 build 277 (recommended) or 273 server (check `version`); JARs built from `66dd815` or later ([artifacts of the 277 qualification](sa4.md#build-277-qualification-2026-12-22)); two players with that Unified Client if possible; the [installation guide](sa4.md#installation-for-the-po). Never the personal server.
  - Steps:
    1. Back up as the guide says, install `unified-server-26.3.0-alpha.1-SNAPSHOT.jar` and start once. Check that `plugins/UnifiedServer/config.json` lists `limits.shulker_access_tick_micros` 1500 and `limits.max_tick_micros` 500.
    2. Start once more with a `config.json` from before SA4.1 (no `shulker_access_tick_micros`). Check `/unified config get limits.shulker_access_tick_micros` shows 1500 and that the file was not rewritten.
    3. Enable `providers.shulker_access` and grant `unified.shulker_access`. `/unified validate` passes for the provider; `/unified status` shows `Shulker Access 1500 µs per tick`.
    4. Single clicks: take a stack out of the box panel, put one in, swap with the cursor, Shift+click into the box view; then the same while the second player runs gestures.
    5. Gestures: both players at once, as in SA-08 step 1.
    6. Set `limits.shulker_access_tick_micros` to `50` live and repeat steps 4 and 5; set it back to `1500`.
    7. `/unified player <name>` with and without the permission.
    8. Rollback: provider off, then the JAR removed, then (optional) the previous JAR back with the new `config.json`.
  - Expected:
    - Every click and gesture applies once. At 50 µs, short pauses are the recovery; a click may stop without moving anything, and never moves twice.
    - No item is duplicated or lost; boxes keep their names, enchantments and contents.
    - A previous JAR names `limits.shulker_access_tick_micros` as an unknown key and starts normally.
    - After the rollback no tab appears, Shulker Preview works and the world loads unchanged.
    - Any other Paper build is reported, not installed, until [qualified](sa4.md#qualifying-another-paper-build).
  - Observations / evidence:

- [ ] **SA-10 — SA5: keys over the panel and while typing** · Medium · Status: Pending
  - Preconditions: singleplayer, the floating panel on, a chest with a filled Shulker Box and other items.
  - Steps:
    1. Open the box's panel in a small window so that it covers chest slots. Press number keys and the drop key over it.
    2. Type digits in Inventory Search (then in JEI's or REI's search, if you use one) with the pointer over a shown cell.
    3. Alt + click boxes quickly, taking and putting back stacks.
  - Expected: nothing under the panel ever moves; number keys swap the panel's cell; typing moves nothing; every Alt + click moves exactly one stack or none.
  - Observations / evidence:

### Inventory Mouse Tweaks (`mouse_tweaks`) — Medium priority

Implemented 2026-11-28 ([spec](../qol/specifications/mouse-tweaks-v1.md)); earlier checks were covered by IS-05 and the game test. Disposable worlds only.

- [ ] **MT-01 — Repeated left-drag distribution (US2.2 fix)** · Medium · Status: Pending
  - Added 2026-12-10 ([mouse-tweaks-v1 §15](../qol/specifications/mouse-tweaks-v1.md#15-us22-fix-repeated-left-drag-distribution-2026-12-10)); a client JAR built at or after the US2.2 fix; survival; on a dedicated test server too if available.
  - Steps: open a dispenser (then a dropper and a chest); pick up 64 cobblestone and left-drag across the nine slots; put the remaining one away, pick up another 64 and drag across the same nine slots again. In a chest, repeat over a stack of 60, a different item and a small stack. Then try left-drag collection (a cursor of 10 over two stacks of 5), right-drag, Shift + drag and the wheel. Repeat the first step with Inventory Mouse Tweaks off.
  - Expected: each round puts 7 in every slot (14 after the second) and leaves 1 on the cursor; stacks never exceed 64 and the different item is untouched; collection, right-drag, Shift + drag and wheel work as before; with the feature off the result is the same; no item is lost or duplicated after closing and reopening the container.
  - Observations / evidence:

### Inventory Tabs (`inventory_tabs`, SA3.1 to SA3.4) — Medium priority

**Development-only from R3 [Approved 2026-12-10]:** not release-blocking
([release plan §4.1](../development/release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10-superseded-2026-12-23)).
SA3.1 (2026-12-17) replaced nearby navigation with tabs for the open
container and the Shulker Boxes stored in it
([spec](../qol/specifications/inventory-tabs-v1.md#sa31-implementation-2026-12-17)).
IT-01–IT-14 tested the removed behavior and are dropped (see
[Dropped cases](#dropped-cases)). Turn on Unified Settings Home → **Enable
experimental features** first. Use disposable worlds and test servers only;
never the PO's own server.

**PO manual review of SA3.1 (2026-12-17): partial.** Two defects were
reported: items left the hidden parent on a real Paper server with Shift +
drag, and the parent was shown while a box tab looked selected after an
insertion. SA3.2 fixes both and changes the layout
([spec](../qol/specifications/inventory-tabs-v1.md#sa32-interaction-safety-and-ui-refinement-2026-12-17)).
IT-15 and IT-16 now expect the SA3.2 layout; IT-22–IT-25 cover SA3.2.

**PO manual review of SA3.2 (2026-12-17): partial.** SA3.3 follows it
([spec](../qol/specifications/inventory-tabs-v1.md#sa33-feature-integration-and-availability-2026-12-17)):
tabs exist only with interactive Shulker Access, and they show real names.
Mouse Tweaks works over a shown box, and Inventory Sort is suspended and
absent. IT-18 and IT-19 now expect the SA3.3 behavior. IT-26 and IT-27 are
dropped. IT-28–IT-32 cover SA3.3.

**SA3.4 (2026-12-18)** adds the wheel, double-click collection and the new
gesture scheduling over a shown box
([spec](../qol/specifications/inventory-tabs-v1.md#sa34-interaction-parity-2026-12-18)).
IT-30 now expects the SA3.4 wheel; IT-33–IT-35 cover SA3.4.

**SA3.5 (2026-12-18)** adds hotbar and offhand swaps and the atomic even
split over a shown box; dropping stays refused
([spec](../qol/specifications/inventory-tabs-v1.md#sa35-transactional-interaction-completion-2026-12-18)).
IT-34 now expects the SA3.5 behavior; IT-36 and IT-37 cover SA3.5.

- [ ] **IT-15 — Look and feel of the tab row and box view** · Medium · Status: Pending
  - Preconditions: a chest, a double chest with more boxes than fit in one row, a barrel and an Ender Chest, each holding dyed and renamed Shulker Boxes; a box in the player's inventory.
  - Steps: open each container at GUI scales 2, 3, 4 and auto, 1920×1080 and 1280×720; select boxes, page with Previous and Next, return with the first tab and with Escape.
  - Expected: the container's tab is always first; box tabs follow storage order with their real color, name, Shulker Preview icon and both capacity bars; the shown box replaces the grid (a double chest's box tab uses the compact single-chest layout with your inventory moved up, and the container's tab restores the full layout); the player's box gets no tab; nothing overlaps Inventory Search or vanilla controls; where no row fits above, the tabs form a column on the left.
  - Observations / evidence:

- [ ] **IT-16 — Clicking through the shown box feels like a container** · Medium · Status: Pending
  - Preconditions: singleplayer; then a dedicated Fabric test server with `providers.shulker_access` on and permission granted.
  - Steps: take, place, swap, half and one-by-one clicks in the shown box; Shift + click in the box and on your stacks; drag, scroll, double-click and use number keys over the shown cells.
  - Expected: every action moves exactly what it shows; nothing ever enters or leaves the hidden container grid; the parent's own items are unchanged until you return to it; no item is lost or duplicated.
  - Observations / evidence:

- [ ] **IT-17 — Quick-access button** · Medium · Status: Pending
  - Preconditions: as IT-15.
  - Steps: hover boxes in the container, with and without a cursor stack; click the corner button; click elsewhere in the slot; drag across boxes.
  - Expected: the button appears only with an empty cursor, selects the box's tab without moving it, and never blocks ordinary clicks or drags elsewhere in the slot.
  - Observations / evidence:

- [ ] **IT-18 — Places without Shulker Access** · Medium · Status: Pending
  - Preconditions: a vanilla server, a Paper server, a Fabric server with the policy off, then on without permission; a hopper feeding a chest with Lithium installed; a chest without boxes.
  - Steps: open a container holding Shulker Boxes in each; hover a box.
  - Expected (SA3.3): no tabs and no quick button anywhere, not even a lone container tab; Shulker Preview still shows the box contents; Lithium keeps working normally.
  - Observations / evidence:

- [ ] **IT-19 — Changes while a box is shown** · Medium · Status: Pending
  - Preconditions: a dedicated Fabric test server, two players at one chest.
  - Steps: while one player shows a box, the other takes it out, replaces it, or edits its contents; an operator revokes the permission, then turns `providers.shulker_access` off.
  - Expected: removal or replacement returns the first player to the container; a stale click is refused and never acts on another box; on revocation the container comes back at once (its slots, layout and title), the tabs disappear and a short message explains it (SA3.3).
  - Observations / evidence:

- [ ] **IT-20 — Inventory Search with box tabs** · Medium · Status: Pending
  - Preconditions: Inventory Search on with "Search inside containers"; boxes holding matching items.
  - Steps: search, switch between the container and box tabs, move matching items, change language between English and Portuguese.
  - Expected: one stable total for the container; matching box tabs are marked and their tooltip shows the box's own count; the shown box marks its matching cells; counts follow real changes.
  - Observations / evidence:

- [ ] **IT-22 — SA3.2: the PO's Paper reproduction with the inventory mod** · High · Status: Pending
  - Preconditions: the PO's own setup that reproduced the leak (InventoryProfilesNext with its swipe feature, Inventory Mouse Tweaks on), connected to a **disposable** Paper test server (Shulker Access read-only there); a chest holding a Shulker Box and other items.
  - Steps: select the box's tab; hold Shift and left-drag across the shown cells, slowly and fast, starting on a cell and starting on your inventory; also right-drag with a stack, double-click your stacks, press number keys, Q and F over the cells, and scroll.
  - Expected: nothing ever leaves or enters the hidden chest (compare its contents after returning to the chest tab, and with a second player or `/data get block`); the lock explains read-only; your own inventory stays usable.
  - Observations / evidence:

- [ ] **IT-23 — SA3.2: the selected tab and the shown inventory stay together** · High · Status: Pending
  - Preconditions: singleplayer, then a dedicated Fabric test server with Shulker Access granted; a box with room.
  - Steps: select a box; extract an item, then Shift + click stacks into it from the hotbar and from the main inventory, several times quickly; fill it until an insertion is partial and then refused; switch tabs between operations.
  - Expected: the selected box stays shown and only its tab looks selected; the chest grid never flashes in between; refused insertions keep the box shown.
  - Observations / evidence:

- [ ] **IT-24 — SA3.2: two-stage Escape** · Medium · Status: Pending
  - Steps: from a box tab press Escape, then Escape again; repeat with an item on the cursor; press Escape on the container tab.
  - Expected: the first Escape shows the container and selects its tab; the second closes and returns the cursor stack; Escape on the container tab closes at once.
  - Observations / evidence:

- [ ] **IT-25 — SA3.2: compact layout, GUI scales and resource packs** · Medium · Status: Pending
  - Preconditions: a double chest with boxes; Recolourful Containers (or another container texture pack); GUI scales 2, 3, 4 and auto at 1920×1080 and 1280×720.
  - Steps: switch between the container tab and box tabs; hover and click every visible slot; read the tooltips; check the search field and sort controls.
  - Expected: the box tab draws a normal three-row chest with the pack's texture and no empty gray area; tooltips, hover and clicks match the drawn slots after every switch; the container tab restores the full chest; tabs are reachable at every scale.
  - Observations / evidence:

- [ ] **IT-28 — SA3.3: container and box names** · High · Status: Pending
  - Preconditions: an unnamed chest, double chest, trapped chest, barrel and Ender Chest, and a chest renamed in an anvil with a colour, each holding a named and an unnamed Shulker Box; a server that sends its own container titles if available.
  - Steps: hover the container's tab; select each box tab and back; switch the game between English and Portuguese; reload resource packs (F3 + T).
  - Expected: the tab shows the real name ("Chest", "Large Chest", "Trapped Chest", "Barrel", "Ender Chest", or the custom name in its colour), never "(container)"; while a box is shown the window title is the box's name ("Tools" or "Shulker Box"); back on the container its own title returns; names follow the language and reload.
  - Observations / evidence:

- [ ] **IT-29 — SA3.3: resource packs with hidden titles** · Medium · Status: Pending
  - Preconditions: a resource pack that draws container titles into its art and blanks the text (or a pack whose `container.chest` is blank).
  - Steps: open a chest with boxes; hover the container's tab; show a box; disable the pack.
  - Expected: the pack's look is kept (no title text drawn over its art); the container's tab tooltip stays readable; disabling the pack brings the normal titles back.
  - Observations / evidence:

- [ ] **IT-30 — SA3.3: Mouse Tweaks over a shown box** · High · Status: Pending
  - Preconditions: singleplayer, then a dedicated Fabric test server with Shulker Access granted; Inventory Mouse Tweaks on.
  - Steps: with a box shown, right-drag a stack across cells; left-drag with a matching stack to collect; Shift + drag across cells and across your inventory; Shift + drag into a nearly full box; scroll the wheel over cells and your items; switch tabs quickly during a drag.
  - Expected: right-drag places one per cell, collection gathers into the cursor, Shift + drag moves stacks in and out, a full box stops the drag without losing items; the wheel moves one item per notch (SA3.4, IT-33); the container behind never changes; Mouse Tweaks elsewhere works as before.
  - Observations / evidence:

- [ ] **IT-31 — SA3.3: InventoryProfilesNext with a box shown** · High · Status: Pending
  - Preconditions: a test instance with InventoryProfilesNext (never the PO's personal instance); singleplayer and a dedicated Fabric test server with Shulker Access.
  - Steps: show a box; use IPN's Shift swipe, its sort buttons and keys, and its move-matching actions.
  - Expected: the hidden container never changes; nothing is lost or duplicated; the box stays shown.
  - Observations / evidence:

- [ ] **IT-32 — SA3.3: Inventory Sort absent** · Medium · Status: Pending
  - Steps: install the packaged client; open Unified Settings, QoL → Inventory, the Keyboard Map and Minecraft's controls; open containers.
  - Expected: no Inventory Sort entry, setting, shortcut, key binding or button anywhere; no gap where its controls used to be.
  - Observations / evidence:

- [ ] **IT-33 — SA3.4: wheel over a shown box** · High · Status: Pending
  - Preconditions: singleplayer, then a dedicated Fabric test server with this Unified Server and Shulker Access granted; Inventory Mouse Tweaks on with wheel transfer; a box with some stacks; your inventory with matching, named and non-stackable items.
  - Steps: scroll down and up over a cell and over your own stacks, slowly and very fast; reverse direction mid-scroll; switch Mouse Tweaks' wheel direction and search order; try a full box and a full inventory; repeat on a server running an SA3.3 Unified Server.
  - Expected: one item per notch, in the direction and order Mouse Tweaks would use for a placed box; named items stay separate; nothing appears or disappears; a full side moves nothing; the container behind never changes. On the older server the wheel moves nothing and the lock explains why.
  - Observations / evidence:

- [ ] **IT-34 — SA3.4: double-click and the drop key** · High · Status: Pending
  - Preconditions: as IT-33; several stacks of one item in the box and in your inventory.
  - Steps: double-click a stack in the box, then one in your inventory; Shift + double-click a stack in the box and one in your inventory; over a cell press the drop key, then Ctrl + drop.
  - Expected: double-click gathers the item from the box and your inventory into the cursor (up to a full stack); Shift + double-click moves every stack of that item across; the drop key moves nothing, drops nothing on the ground and the lock explains it (SA3.5: dropping stays blocked). Number keys, offhand and the left-drag split are IT-36 and IT-37.
  - Observations / evidence:

- [ ] **IT-35 — SA3.4: interrupted gestures and recipe viewers** · Medium · Status: Pending
  - Preconditions: a dedicated Fabric test server with a second player or a hopper able to change the box; a client with JEI, REI or EMI in a small window.
  - Steps: start a long wheel or right-drag gesture while the other player or a command changes your inventory or the box; close the container mid-gesture; open containers with boxes in a small window with the recipe viewer on.
  - Expected: the gesture continues after a short check or stops with "Stopped: …"; nothing is lost or duplicated; the tabs never sit on the left column under the recipe viewer (hidden when there is no room above).
  - Observations / evidence:

- [ ] **IT-36 — SA3.5: number keys and the offhand key over a shown box** · High · Status: Pending
  - Preconditions: singleplayer, then a dedicated Fabric test server with this Unified Server and Shulker Access granted; a box with a damaged or enchanted tool, a renamed stack and a full stack; your hotbar with some empty and some filled slots; a Shulker Box in one hotbar slot.
  - Steps: over a cell, press each number key with an empty cursor (into an empty hotbar slot, onto a filled one, from an empty cell); press the offhand key over a cell, then again; try a number key with an item on the cursor; press the number key of the hotbar slot that holds a Shulker Box; repeat on a server running an SA3.4 Unified Server.
  - Expected: the cell and that hotbar slot or the offhand exchange whole stacks, names, damage and enchantments kept, exactly as with a placed box; your offhand shows the new item at once; with a cursor nothing happens; a Shulker Box never goes into the box and the lock explains it; the container behind never changes. On the older server the keys move nothing and the lock explains why.
  - Observations / evidence:

- [ ] **IT-37 — SA3.5: even split over a shown box** · High · Status: Pending
  - Preconditions: as IT-36; a stack of 10 to 64 of one item; empty cells and empty inventory slots; a cell with a different item.
  - Steps: pick up the stack and left-drag it over several empty cells; over cells and your own inventory slots in one drag; across a cell holding a different item; over your own slots only; drag back onto the first slot only; repeat on an SA3.4 server.
  - Expected: each slot gets the same share (rounded down) and the rest stays on the cursor, as with a placed box; a slot holding a different item is skipped as in vanilla; one drag is applied all at once or not at all; nothing appears or disappears; the container behind never changes. On the older server a drag over cells moves nothing and the lock explains why. (The vanilla preview highlight is not drawn over a shown box.)
  - Observations / evidence:

- [ ] **IT-21 — Player inventory boxes and the optional panel** · Medium · Status: Pending
  - Preconditions: Shulker Access on, Inventory Mouse Tweaks on.
  - Steps: Alt + wheel, Alt + click and Alt + right-click on a box in your inventory with Shulker Preview on and off; turn on "Middle-click opens a floating panel" and use it.
  - Expected: bundle-like access works with Mouse Tweaks unaffected; the panel opens only when its setting is on.
  - Observations / evidence:

## Unified Server Fabric (with Unified: QoL)

### Server-backed trial spawner cooldown (SC2) — Medium priority

Automated coverage: [target-info-v1 §22.4](../qol/specifications/target-info-v1.md#224-acceptance-criteria-and-validation)
and [architecture §8.3](../architecture/unified-server-companion.md#83-tests).
Use a **dedicated Fabric test server** and disposable worlds only; never the
PO's existing Paper server or personal worlds. Server preconditions: Fabric
Loader and Fabric API for 26.3 plus `unified-server-<version>-fabric.jar` (or the universal JAR)
from `dist/server/` (since SC3; never put it in a client's mods folder
unless that profile is meant to host singleplayer worlds with it).

AT3 (2026-12-12): autonomous network scenarios and their current verdicts are in the
[AT3 network coverage](at2-acceptance-coverage.md#at3-network-coverage). AT3.1 (2026-12-12):
with the PO's `fabric-26.3` and `paper-26.3` fixtures the dedicated-server cases ran and pass
(Fabric in its own JVM with a real restart). These are autonomous results; the manual statuses
below are unchanged until the PO reports them.

- [ ] **SC2-01 — Exact cooldown on a dedicated server** · High · Status: Pending
  - Preconditions: companion on the server; QoL on the client.
  - Steps: complete a trial at a real Trial Spawner (or `/setblock` one in
    the cooldown state); look at it.
  - Expected: `State: Cooling down` and `Cooldown ends in m:ss`, counting
    down; about 30:00 right after a normal trial; Ominous spawners too.
  - Observations / evidence:
- [ ] **SC2-02 — Vanilla client on a companion server** · High · Status: Pending
  - Preconditions: companion on the server; an unmodded 26.3 client.
  - Steps: join, play near trial spawners, leave.
  - Expected: no kick, error or message; the server log shows no companion
    session for that player.
  - Observations / evidence:
- [ ] **SC2-03 — QoL on servers without the companion** · High · Status: Pending
  - Preconditions: a Fabric server without the companion, and a Paper test
    server without any Unified plugin.
  - Steps: join each and look at a cooling trial spawner.
  - Expected: TP2 behavior only (`Cooling down`, no time); the client log
    has no "Unified Server companion available" line and no error.
  - Observations / evidence:
- [ ] **SC2-04 — Singleplayer with and without the companion** · Medium · Status: Pending
  - Preconditions: one Prism profile with QoL and the companion; one with
    QoL only.
  - Steps: in a new world, look at a cooling trial spawner in each profile.
  - Expected: exact time with both mods; `Cooling down` alone with QoL only.
  - Observations / evidence:
- [ ] **SC2-05 — Server configuration** · Medium · Status: Pending
  - Steps: restart the server with `config/unified-server.json` set to
    `"enabled": false`, then with the provider `false`, then with broken
    JSON.
  - Expected: no companion / `Cooling down` only / one warning, defaults
    used, the file left as written.
  - Observations / evidence:
- [ ] **SC2-06 — Tick freeze and tick rate** · Low · Status: Pending
  - Steps: while looking at a cooling spawner, `/tick freeze`; wait over
    10 s; `/tick unfreeze`; then `/tick rate 40`.
  - Expected: after a refresh, `Cooldown paused, m:ss left`; counting again
    after unfreezing; durations follow the tick rate; never a negative time.
  - Observations / evidence:
- [ ] **SC2-07 — Disconnect, server switch, chunk unload** · Medium · Status: Pending
  - Steps: look at a cooling spawner; switch servers, return; walk away out
    of view distance and come back.
  - Expected: no value from another server or an earlier spawner is shown;
    the exact time returns after looking again.
  - Observations / evidence:
- [ ] **SC2-08 — Production install** · Medium · Status: Pending
  - Steps: dedicated server with only Fabric API and the companion (no
    Fabric Language Kotlin); client with QoL and the companion in one profile.
  - Expected: both start without loader errors; one protocol library copy
    in the mod list.
  - Observations / evidence:

### Real network and load (SC3) — High priority

Automated coverage: [architecture §9](../architecture/unified-server-companion.md#9-sc3-validation-fabric-2026-12-03)
(simulated load and security; **no real-network run**: the dedicated
runtime test needs the EULA accepted by the user, §8.4).

AT3 (2026-12-12): autonomous network scenarios and their current verdicts are in the
[AT3 network coverage](at2-acceptance-coverage.md#at3-network-coverage). AT3.1 (2026-12-12):
with the PO's `fabric-26.3` and `paper-26.3` fixtures the dedicated-server cases ran and pass
(Fabric in its own JVM with a real restart). These are autonomous results; the manual statuses
below are unchanged until the PO reports them.

- [ ] **SC3-01 — Real-network interoperability** · High · Status: Pending (blocked until the EULA is accepted by the user)
  - Preconditions: a local Fabric 26.3 dedicated test server you accepted
    the EULA for; one client with QoL, one unmodded client.
  - Steps: (1) QoL client joins with the companion, looks at a cooling
    spawner; (2) same server without the companion; (3) unmodded client
    joins the companion server; (4) disconnect and reconnect; (5) switch to
    another server and back; (6) set `providers.trial_spawner_cooldown` to
    `false`, restart, rejoin; (7) add 200 ms latency (e.g. a local proxy)
    and repeat (1); (8) kill the server while looking at the spawner, start
    it again, rejoin.
  - Expected: exact time in (1), (4), (5), (7); `Cooling down` only in (2)
    and (6); no kick, message or companion session for the unmodded client
    in (3); never a value from another server or spawner; normal play after
    (8). Optionally run `./gradlew :tests:server-runtime:runGameTestCompanion`
    (and `QolOnly`, `ServerOnly`) after accepting the EULA in their run
    directories and attach the log lines `[server-runtime] dedicated`.
  - Observations / evidence:
- [ ] **SC3-03 — Recovery after overload on a real network** · Medium · Status: Pending (blocked until the EULA is accepted by the user)
  - Preconditions: the SC3-01 server with `config/unified-server.json`
    `limits.requests_per_tick` set to `1` and `limits.max_tick_micros` to
    `50` (so ordinary use overloads it; since SA4.1, 2026-12-20, this key
    no longer covers Shulker Access, whose own key is
    `limits.shulker_access_tick_micros`); one QoL client.
  - Steps: look quickly between several cooling spawners for 30 s; then
    restore the defaults, restart, rejoin and look at one spawner.
  - Expected: under the tiny limits the time line sometimes appears late
    or not at all, but `Cooling down` is always shown, the game never
    stutters and the server log shows no warnings; with the defaults the
    exact time appears again.
  - Observations / evidence:
- [ ] **SC3-02 — Several real clients** · Medium · Status: Pending
  - Preconditions: the SC3-01 server; 2–5 QoL clients (or more if
    available), spark installed on the server only for this test.
  - Steps: all look at and switch between cooling spawners for 5 minutes;
    record `/spark tps` and `/spark profiler` for the server thread.
  - Expected: no TPS change attributable to `unified.server`; no warnings
    in the server log.
  - Observations / evidence:

### Unified Server Paper (SC4) — High priority

Automated coverage: [architecture §11](../architecture/unified-server-companion.md#11-sc4-unified-server-paper-2026-12-03)
(unit tests; the `Paper` and `PaperNoQol` runtime scenarios start a real
Paper server but run only after you accept the EULA in their isolated
directory, `tests/server-runtime/build/run-paper/eula.txt`).

AT3 (2026-12-12): autonomous network scenarios and their current verdicts are in the
[AT3 network coverage](at2-acceptance-coverage.md#at3-network-coverage). AT3.1 (2026-12-12):
with the PO's `fabric-26.3` and `paper-26.3` fixtures the dedicated-server cases ran and pass
(Fabric in its own JVM with a real restart). These are autonomous results; the manual statuses
below are unchanged until the PO reports them.

- [ ] **SC4-01 — QoL client on Paper with the plugin (real network)** · High · Status: Pending (blocked until the EULA is accepted by the user)
  - Preconditions: a local Paper 26.3 test server (not a personal one) you
    accepted the EULA for, `unified-server-*-paper.jar` (or the universal `unified-server-<version>.jar`) from `dist/server/`
    in its `plugins/` folder; one client with QoL.
  - Steps: (1) join, look at a cooling trial spawner, then an ominous one;
    (2) disconnect and reconnect; (3) set `providers.trial_spawner_cooldown`
    to `false` in `plugins/UnifiedServer/config.json`, restart, rejoin;
    (4) remove the plugin, restart, rejoin. Alternatively run
    `./gradlew :tests:server-runtime:runGameTestPaper` and attach the
    `[server-runtime] paper` lines.
  - Expected: exact time in (1) and (2) for both variants; `Cooling down`
    without a time in (3) and (4); the server log shows the plugin enabled
    and, at stop, `0 open sessions dropped`.
  - Observations / evidence:
- [ ] **SC4-02 — Unmodded client on Paper with the plugin** · High · Status: Pending (blocked until the EULA is accepted by the user)
  - Preconditions: the SC4-01 server; one vanilla client (no Fabric).
  - Steps: join, play for a few minutes near a trial spawner, leave.
  - Expected: no message, kick or warning; the server log shows no
    Unified line besides enable and stop (`0 open sessions`, `queries 0`).
  - Observations / evidence:
- [ ] **SC4-03 — Alongside other plugins** · Medium · Status: Pending
  - Preconditions: the SC4-01 server with 2–3 common plugins (e.g. a
    permissions and a world-protection plugin).
  - Steps: start, join with QoL, look at a cooling spawner; stop.
  - Expected: no class-loading errors or conflicts in the log; exact time
    shown.
  - Observations / evidence:
- [ ] **SC4-04 — Plugin disable and server restart** · Medium · Status: Pending
  - Preconditions: the SC4-01 server and client.
  - Steps: while looking at a cooling spawner, disable the plugin (e.g.
    `/reload confirm`, unsupported but common, or a plugin manager), keep
    looking for 10 s; then restart the server and rejoin.
  - Expected: no error or kick; the time disappears or stays until the
    client's cache expires, then `Cooling down` only; after the restart and
    rejoin the exact time is back.
  - Observations / evidence:
- [ ] **SC4-05 — Several clients and load on Paper** · Medium · Status: Pending
  - Preconditions: the SC4-01 server; 2–5 QoL clients, spark installed only
    for this test.
  - Steps: all look at and switch between cooling spawners for 5 minutes;
    record `/spark tps` and `/spark profiler` for the main thread.
  - Expected: no TPS change attributable to `unified.server.paper` or
    `unified.protocol`.
  - Observations / evidence:
- [ ] **SC4-06 — In-server Paper benchmark (SC4.1)** · Medium · Status: Pending (blocked until the EULA is accepted by the user)
  - Preconditions: `eula=true` written by you in
    `tests/server-runtime/build/run-paper/eula.txt`; an otherwise idle
    machine.
  - Steps: run `./gradlew :tests:server-runtime:runPaperBenchmark` (about
    3 minutes; it uses its own world, `bench-world`, and removes its plugin
    afterwards); attach `tests/server-runtime/build/paper-benchmark/paper-benchmark.md`.
  - Expected: the report exists; TPS stays about 20 outside the artificial
    lag phase; companion time per tick below 0.5 ms outside the stress
    phases; the server log shows no errors. Results are recorded in
    [the SC4.1 benchmark](../benchmarks/unified-server-paper-sc4-1.md).
  - Observations / evidence:

### Server administration (SC7) — High priority

Automated coverage: [architecture §13](../architecture/unified-server-companion.md#13-sc7-server-administration-and-diagnostics-2026-12-10)
(library and Paper unit tests; Fabric commands through the real dispatcher
of the headless game-test server). The Paper commands have not run on a
real Paper server. These cases may run on the PO's own Paper server only
after the PO authorises that deployment and makes the backup in the
[release plan §6.1](../development/release-plan.md#61-backup-and-rollback-procedure-draft-proposed);
the commands are read-only.

AT3 (2026-12-12): autonomous network scenarios and their current verdicts are in the
[AT3 network coverage](at2-acceptance-coverage.md#at3-network-coverage). AT3.1 (2026-12-12):
with the PO's `fabric-26.3` and `paper-26.3` fixtures the dedicated-server cases ran and pass
(Fabric in its own JVM with a real restart). These are autonomous results; the manual statuses
below are unchanged until the PO reports them.

- [ ] **SC7-01 — Paper console diagnostics** · High · Status: Pending
  - Preconditions: a Paper 26.3 server you started yourself (EULA accepted
    by you), `unified-server-*-paper.jar` (or the universal `unified-server-<version>.jar`) from `dist/server/` in
    `plugins/`; no client needed.
  - Steps: (1) check the start-up log; (2) in the console run
    `unified help`, `unified status`, `unified validate`, `unified stats`;
    (3) press Tab after `unified ` and after `unified st`.
  - Expected: (1) one line `Unified Server Paper <version> enabled:
    protocol 1, channel unified:companion, capabilities
    unified:trial_spawner_cooldown (schema 1)` and one naming
    `/unified and /unifiedserver:unified (permission unified.admin)`;
    (2) `status` shows Paper's version, Minecraft 26.3, both channel
    directions registered, 0 sessions; `validate` ends `0 FAIL` and the
    "Local checks only" line; `stats` shows zeros; (3) subcommands are
    completed. No error in the log.
  - Observations / evidence:
- [ ] **SC7-02 — Paper permission and player states** · High · Status: Pending
  - Preconditions: the SC7-01 server; one client with Unified (QoL) and,
    if possible, one vanilla client; one non-operator account.
  - Steps: (1) as a non-operator, type `/unified status`; (2) `op` that
    player, run `/unified player <name>` for the Unified client, then for
    the vanilla client, then for a name not online; (3) look at a cooling
    trial spawner with the Unified client, then run `/unified stats`.
  - Expected: (1) the command is unknown or refused, nothing reported;
    (2) Unified client: `negotiated Unified session`, `Protocol: 1`,
    `Granted capabilities: unified:trial_spawner_cooldown (schema 1)`;
    vanilla: `no Unified session`; absent name: `No online player named …`;
    no UUID or payload anywhere; (3) queries and answers increase. A
    negotiated session here is the first real-network evidence for SC4-01;
    record it there too.
  - Observations / evidence:
- [ ] **SC7-03 — Fabric server diagnostics** · Medium · Status: Pending
  - Preconditions: a Fabric dedicated test server (EULA accepted by you)
    or a singleplayer world with cheats, Unified Server Fabric from
    `dist/server/`.
  - Steps: run `/unified status`, `/unified validate`,
    `/unified player <your name>`, and `/unified_server:unified stats`.
  - Expected: `validate` ends `0 FAIL`; in singleplayer with Unified,
    `player` shows a negotiated session; both labels work.
  - Observations / evidence:
- [ ] **SC7-04 — Disabled companion and label conflict** · Medium · Status: Pending
  - Preconditions: the SC7-01 server.
  - Steps: (1) set `"enabled": false` in `plugins/UnifiedServer/config.json`,
    restart, run `unified status` and `unified validate`; (2) if a plugin
    providing `/unified` is available, install it and restart.
  - Expected: (1) the start-up line says `disabled by config.json`;
    `status` shows it disabled with no channel; `validate` warns and has
    no FAIL; (2) a warning names `/unifiedserver:unified`, which works.
    Restore the configuration afterwards.
  - Observations / evidence:

### Integrated-server data and Shulker summary (SC8) — High priority

Automated coverage: [architecture §14.6](../architecture/unified-server-companion.md#146-tests-and-results-2026-12-11)
(protocol, Fabric server game tests, Paper unit tests, Target Info game
test, production-JAR runtime scenarios in singleplayer). Not automated: a
real LAN guest and real-network servers. Use a new, isolated test world,
never a personal one.

AT3 (2026-12-12): autonomous network scenarios and their current verdicts are in the
[AT3 network coverage](at2-acceptance-coverage.md#at3-network-coverage). AT3.1 (2026-12-12):
with the PO's `fabric-26.3` and `paper-26.3` fixtures the dedicated-server cases ran and pass
(Fabric in its own JVM with a real restart). These are autonomous results; the manual statuses
below are unchanged until the PO reports them.

- [ ] **SC8-01 — Singleplayer with Unified Client alone** · High · Status: Pending
  - Preconditions: the production client JAR only (no Unified Server
    Fabric), Target Info on, a new creative world.
  - Steps: (1) place a Shulker Box, put in 16 dirt and two stacks of stone
    without closing other screens, close it, break nothing; place a second
    box filled by `/item replace` (never opened); (2) look at each box;
    (3) switch Shulker Preview's "Content icon" to Predominant item;
    (4) while looking at a box, let a hopper fill it; (5) place a trial
    spawner in cooldown (normal and ominous) and look at it; (6) open the
    pause menu and close it; leave and rejoin the world.
  - Expected: (2) both boxes show the icon, the two bars on the box icon and
    "Contents: N/27 slots · M items", also the never-opened one; no
    "Contents as last seen"; (3) the icon becomes the predominant item;
    (4) the line and bars follow within about a second; (5) the exact
    cooldown ("Cooldown ends in m:ss"); (6) everything returns after
    rejoining; no error in the log.
  - Observations / evidence:
- [ ] **SC8-02 — Singleplayer with Unified Server Fabric too** · Medium · Status: Pending
  - Preconditions: the client JAR and `dist/server/unified-server-*-fabric.jar` (or the universal `unified-server-<version>.jar`)
    in the same instance; a new world with cheats.
  - Steps: repeat SC8-01 steps 2 and 5; run `/unified status` and
    `/unified validate`.
  - Expected: the same results; `status` shows `shulker_summary off for
    remote players; on for this integrated server's host`; `validate` shows
    `Companion core` PASS and `0 FAIL`; the log has one Unified Server Fabric
    start-up line and no duplicate-channel error.
  - Observations / evidence:
- [ ] **SC8-03 — LAN host and LAN guest** · High · Status: Pending
  - Preconditions: two clients with Unified Client only; the host opens a
    new world to LAN.
  - Steps: (1) both look at the same Shulker Box and a cooling trial
    spawner; (2) the guest opens and closes the box, then looks again.
  - Expected: (1) the host sees the authoritative summary and exact
    cooldown; the guest sees no summary and only "Cooling down"
    (client-only: the host's companion is never offered to guests);
    (2) the guest sees "Contents as last seen".
  - Observations / evidence:
- [ ] **SC8-04 — Remote Fabric server, opt-in** · High · Status: Pending
  - Preconditions: a Fabric dedicated test server you started yourself
    (EULA accepted by you), Unified Server Fabric; one client with Unified.
  - Steps: (1) with the default `config/unified-server.json`, look at a
    filled box; (2) set `"shulker_summary": true` under `providers`,
    restart, check the log, look again; (3) lock a box with
    `/data merge block <pos> {lock:{items:"minecraft:diamond"}}`, open it
    before locking if needed, and look at it.
  - Expected: (1) no summary (last-seen only after opening), `/unified
    status` says `off (default; opt-in)`; (2) a start-up warning says
    third-party protection is not checked, the summary appears; (3) no
    contents at all, not even last seen.
  - Observations / evidence:
- [ ] **SC8-05 — Remote Paper server, opt-in** · High · Status: Pending
  - Preconditions: a Paper 26.3 test server you started yourself (EULA
    accepted by you), Unified Server Paper.
  - Steps: SC8-04 steps 1 and 2 with `plugins/UnifiedServer/config.json`;
    then a box near the world spawn as a non-operator (spawn protection on).
  - Expected: as SC8-04; the box inside the spawn-protection radius shows no
    contents to the non-operator.
  - Observations / evidence:
- [ ] **SC8.1-01 — BUG-SC8-01 regression: remote Paper answers** · High · Status: Pending
  - Preconditions: the PO's Paper test server (or any Paper 26.3 server you
    started yourself, EULA accepted by you) with the **SC8.1**
    `unified-server-paper` JAR and `providers.shulker_summary` true; a client
    with the **SC8.1** Unified Client JAR (check both SHA-256 values against
    the SC8.1 report). Repeat once with the SC8 client JAR (`40dae93c…`
    server unchanged is not enough: install the SC8.1 Paper JAR).
  - Steps: (1) join; check the client log for "Unified Server companion
    available (protocol 1)"; (2) look at a full Shulker Box for five
    seconds, then at a cooling trial spawner; (3) `/unified stats` and
    `/unified player <you>`; (4) look at grass, stone and a pig for ten
    seconds and run `/unified stats` again.
  - Expected: (1) the line appears; (2) the representative item, both bars
    and "Contents: 27/27 slots · 1728 items" without opening the box, then
    the exact cooldown; (3) queries and answers above zero, the session with
    both capabilities; (4) the query counter unchanged. With the SC8 client
    JAR the same results (the server delivers the held WELCOME).
  - Observations / evidence:
    - PO report (2026-12-11, RM1 brief): Shulker Summary worked on the real
      Paper server after SC8.1. The report covers the summary only. Keep the
      rest of the regression case pending.
- [ ] **SC8-06 — Fallback and Target Info off** · Medium · Status: Pending
  - Preconditions: a vanilla or companion-less server, then singleplayer.
  - Steps: (1) on the server, open and close a box and look at it; (2) in
    singleplayer, turn Target Info off and look at a box, then on again.
  - Expected: (1) "Contents as last seen" as before SC8; (2) nothing drawn
    while off; the summary returns when on.
  - Observations / evidence:

### Live server configuration (SC9.1) — High priority

Automated coverage: [architecture §15.4](../architecture/unified-server-companion.md#154-tests-and-results-2026-12-11)
(library unit tests, Paper unit tests with fakes, headless Fabric game
tests). Not automated: a real client over the network, a real Paper
server, permission plugins. Use test servers you started yourself (EULA
accepted by you), never a personal server without a backup.

AT3 (2026-12-12): autonomous network scenarios and their current verdicts are in the
[AT3 network coverage](at2-acceptance-coverage.md#at3-network-coverage). AT3.1 (2026-12-12):
with the PO's `fabric-26.3` and `paper-26.3` fixtures the dedicated-server cases ran and pass
(Fabric in its own JVM with a real restart). These are autonomous results; the manual statuses
below are unchanged until the PO reports them.

- [ ] **SC9.1-01 — Fabric: change, reload and audit** · High · Status: Pending
  - Preconditions: a Fabric dedicated test server with Unified Server Fabric;
    one client with Unified, connected; you are operator level 4 (or the
    console).
  - Steps: (1) `/unified config`; (2) `/unified config set
    providers.shulker_summary true`; (3) `/unified config set limits.burst
    99`; (4) edit `config/unified-server.json` by hand (add
    `"note": "mine"`, set `limits.requests_per_second` to 2), then
    `/unified reload`; (5) reconnect and look at a filled Shulker Box;
    (6) as a level-3 operator, try `/unified config set limits.burst 4`.
  - Expected: (1) eight keys grouped by section and the revision; (2)
    `Config updated (revision 2)`, `false -> true`, the security note and
    reconnect guidance; one `INFO` audit
    line in the server log naming you; `config/unified-server.json.bak`
    exists; (3) refused with the range, nothing changes; (4) one change
    listed, "Kept note (not used by this version)", the file still has the
    note; (5) the summary appears; (6) `set` is not offered and the command
    is refused.
  - Observations / evidence:
- [ ] **SC9.1-02 — Fabric: disable and enable live** · High · Status: Pending
  - Preconditions: as SC9.1-01, with the client looking at a cooling trial
    spawner (exact cooldown shown).
  - Steps: (1) `/unified config set enabled false`; (2) look at the spawner;
    (3) `/unified config set enabled true`; (4) look again without
    reconnecting; (5) reconnect.
  - Expected: (1) "All sessions ended (BYE)"; (2) only the client-only
    "Cooling down"; no error or kick; (3) "Connected players must reconnect"; (4) record whether the exact cooldown returns without
    reconnecting (not claimed; observation only); (5) the exact cooldown
    returns; the server log has no error.
  - Observations / evidence:
- [ ] **SC9.1-03 — Paper: live enable, provider off and limits** · High · Status: Pending
  - Preconditions: a Paper 26.3 test server with Unified Server Paper and
    `"enabled": false`; one client with Unified.
  - Steps: (1) join; (2) from the console `unified config set enabled
    true`; (3) look at a cooling trial spawner, then reconnect and look
    again; (4) `unified config set providers.trial_spawner_cooldown false`
    and look again; (5) `unified config set limits.requests_per_second 1`
    and look at several targets quickly; (6) `unified config set enabled
    false`.
  - Expected: (2) succeeds without a restart; (3) client-only before the
    reconnect, the exact cooldown after it; (4) back to "Cooling down"
    without a reconnect; (5) no error, answers may be slower (BUSY);
    (6) the session ends; `unified status` says disabled; no plugin error in
    the log.
  - Observations / evidence:
- [ ] **SC9.1-04 — Paper: `unified.admin.config` with a permission plugin** · Medium · Status: Pending
  - Preconditions: SC9.1-03's server with LuckPerms (or another permission
    plugin); a player who is operator.
  - Steps: (1) as the operator, `/unified config set limits.burst 4`;
    (2) grant `unified.admin.config` to that player and repeat; (3) revoke
    it while the player stays online and repeat with another value.
  - Expected: (1) refused, `set` not offered; (2) applied, one audit line
    naming the player; (3) refused again without reconnecting. Revoke the
    grant afterwards.
  - Observations / evidence:
- [ ] **SC9.1-05 — File safety** · Medium · Status: Pending
  - Preconditions: either server; a copy of the configuration file kept
    aside.
  - Steps: (1) make the file read-only (or its folder), then `config set`
    any key; (2) restore permissions; write invalid JSON into the file and
    run `reload` and `config set`; (3) restore the copy and `reload`.
  - Expected: (1) "not saved", the running value unchanged, no `.tmp` left;
    (2) both refused with the reason, the running configuration unchanged,
    the file untouched; (3) `No changes` or the expected changes.
  - Observations / evidence:
- [ ] **SC9.1-06 — Fabric and Paper chat readability (SC9.1.1)** · Medium · Status: Pending
  - Preconditions: a connected administrator and console access on each test server.
  - Steps: in chat and in the console, run `/unified config`,
    `/unified config get limits.burst`, `/unified config set limits.burst <value>`
    with a different valid value, and `/unified reload`. Restore the original value.
  - Expected: four sections in consistent order, bold headings in chat, and
    readable rows at the default chat width. The console shows the same text
    with clear section boundaries. The single-key view shows the full key and
    bounds. Set shows old and new values, and reload shows its outcome.
    Each success summary shows the revision.
  - Observations / evidence:

## Unified Settings (Library)

### Multi-loader foundation (MDA1c) — High priority

Automated runs passed on 2026-12-08 (integration §24.4); these are the checks
only a person can make. NeoForge cases use a disposable NeoForge 26.3.0.119
test instance (Kotlin for Forge not needed since R2.4) and the development test mod
(`tests/packaged/settings.sh install neoforge`, then add the JARs by hand),
because no NeoForge Unified mod exists yet.

- [ ] **SET-ML-01 — Fabric: nothing changed for players** · High · Status: Pending
  - Since R1 this is covered by R1-02 when run with the client JAR; kept for the record.
  - Preconditions: the usual Fabric test instance with QoL and Optimizations built after `bdeedaa`, and an existing `config/unified_settings/config.json` with a remembered feature and the experimental gate on.
  - Steps: open Options → Unified Settings…; press U in a world and on the title screen; change and cancel a QoL setting; turn experimental features off and on.
  - Expected: the same button, key, screen, remembered feature, gate and saved values as before the split; no reset of any choice.
  - Observations / evidence:
- [ ] **SET-ML-02 — NeoForge: Options button and workspace look** · High · Status: Pending
  - Preconditions: NeoForge test instance as above.
  - Steps: open Options at GUI scales 1–4 and in a small and a large window; press Unified Settings…; navigate Home, the test module and back.
  - Expected: one button that overlaps nothing at every scale; the workspace looks as on Fabric.
  - Observations / evidence:
- [ ] **SET-ML-03 — NeoForge: key in a world and in Controls** · Medium · Status: Pending
  - Preconditions: NeoForge test instance; a disposable world.
  - Steps: Controls lists "Open Unified Settings" under "Unified"; rebind it; press it in the world, then on the title screen.
  - Expected: the workspace opens in both places with the rebound key; the binding survives a restart.
  - Observations / evidence:

### Settings access (FR1.1) — High priority

Implemented 2026-12-11 ([integration §29](../architecture/unified-settings-integration.md#29-settings-accessibility-and-mod-menu-fr11-implemented-2026-12-11)). A dedicated test instance; never the PO's own instances.

- [ ] **SA-01 — Options button placement** · High · Status: Pending
  - Steps: open Options from the title screen and from the pause menu at 1920×1080 (GUI scale auto, 2, 3 and 4), on the 3440×1440 ultrawide, and in a small window (about 854×480); resize the window while Options is open.
  - Expected: one "Unified Settings…" button, centered between FOV/Online and the grid, as wide as both columns, never clipped or overlapping; it moves with the layout on resize.
  - Observations / evidence:
- [ ] **SA-02 — Options button keyboard and language** · Medium · Status: Pending
  - Steps: in Options press Tab until the button is focused, then Enter; press Back. Repeat in Português (Brasil).
  - Expected: Tab reaches it after Online and before Skin Customization; Enter opens Unified Settings and Back returns to Options; the label reads "Configurações do Unified…" in Portuguese.
  - Observations / evidence:
- [ ] **SA-04 — Sidebar expansion remembered** · Medium · Status: Pending
  - Steps: in Unified Settings collapse Unified: QoL, open HUD & Information and Audio, close Inventory; close and reopen (U, Options and, if installed, Mod Menu); restart Minecraft and reopen; search "shulker", choose the result, clear the search, close and reopen; switch "When Unified Settings opens" to Last feature with QoL collapsed and reopen.
  - Expected: every reopen and the restart show the groups as you left them; Home opens nothing by itself; the search does not change what is remembered; in Last feature mode the restored feature's group is open while the collapsed choice comes back on Home.
  - Observations / evidence:
- [ ] **SA-03 — Mod Menu Configure button** · High · Status: Pending
  - Preconditions: Mod Menu 21.0.3 from Modrinth added to the test instance.
  - Steps: Mods → select Unified → Configure; press Back; Configure again and press Escape; then open Options → Unified Settings…; finally remove Mod Menu and start the game again.
  - Expected: Configure opens Unified Settings; Back and Escape return to the Mod Menu list; the Options button is still there and returns to Options; without Mod Menu the game starts normally and nothing about Mod Menu is logged.
  - Observations / evidence:

### Documentation links (RM2) — Medium priority

Implemented 2026-12-13 ([Settings UX §22](../qol/design/settings-ux-v1.md#22-rm2-documentation-links-implemented-2026-12-13)). The game test checks the confirmation screen's URL but never opens a browser.

- [ ] **RM2-01 — Links open the right page** · Medium · Status: Pending
  - Steps: in Unified Settings select Target Info, press Documentation, then "Open in browser"; on Home press Changelog and open it; switch the game to Português (Brasil) and repeat; press Copy once and paste the address.
  - Expected: the browser opens `…/Unified/en-US/features/target_info/` and `…/en-US/changelog/` (pt-BR after switching); the copied text is the same address; back in the game Unified Settings shows the same feature; nothing opens without confirming.
  - Observations / evidence:

## Test infrastructure (AT4)

### Background execution and resource governor (AT4) — High priority

Added 2026-12-14 ([AT4](../architecture/autonomous-acceptance.md#at4-fast-acceptance-resource-governor-and-background-isolation-implemented-2026-12-14-awaiting-po-review)). Only the PO can judge the effect on their own use.

- [ ] **AT4-01 — Tests while you work or play** · High · Status: Pending
  - Steps: start `python3 tests/acceptance/runner.py --profile fast` from a terminal, then keep typing in another application and later play a game of your own on the primary monitor while scenarios run.
  - Expected: no test window ever takes the keyboard or the mouse; typing and the game keep focus throughout; the runner holds scenarios back (`waiting for resources`) when your game loads the CPU or GPU; your game stays playable. Note any stutter you notice and when.
  - Observations / evidence:

### Acceptance progress and live status (AT4.2) — Medium priority

Added 2026-12-21 ([AT4.2](../architecture/autonomous-acceptance.md#at42-acceptance-observability-and-progress-tracking-2026-12-21)). Automated tests and real runs cover the counters, records and cleanup; only the PO can judge whether the display answers their questions during a long session. Deferred with the consolidated PO QA.

- [ ] **AT4.2-01 — Follow a long run from your terminal** · Medium · Status: Pending
  - Steps: in a terminal at least 100 columns wide run `python3 tests/acceptance/runner.py --profile fast --feature shulker_access`; read the plan it prints first; watch the block at the bottom of the terminal until the run ends; meanwhile, in a second terminal, run `python3 tests/acceptance/status.py show`; resize the first terminal narrower once.
  - Expected: before anything builds you can tell how many scenarios and Minecraft launches will run; while it runs you can tell at a glance what is in gameplay, what waits for resources and why, how long it has run and roughly how long is left (or that the estimate is unavailable); the block stays readable after the resize; the second terminal shows the same state; the run ends with one final line and the terminal is left clean.
  - Observations / evidence:

## Unified Client (consolidation)

### One client JAR (R1) — High priority

R1 replaced `unified-qol-*.jar`, `unified-optimizations-*.jar` and the nested
Unified Settings library with `unified-client-*.jar` (mod `unified_client`).
Automated evidence (2026-12-08, CachyOS, disposable instances only): unit
tests, the Fabric client game tests, the Settings game test with the
production JAR, and packaged installs (fresh, upgrade from three-JAR
configuration files, old JAR left installed, missing Fabric API or Kotlin);
see the [consolidation discovery §20](../discovery/unified-consolidation-java-rust.md#20-r1-implementation-record).
What only a person can check is the PO's own long-lived instance, which no
test touched.

- [ ] **R1-01 — Upgrade the PO's own instance** · High · Status: Pending
  - Preconditions: the PO's usual Fabric instance (Windows 11 and/or CachyOS) with the former QoL and Optimizations JARs and existing choices; a backup of its `config/` folder and `options.txt`.
  - Steps: close the game; remove `unified-qol-*.jar` and `unified-optimizations-*.jar`; add `dist/unified-client-<version>.jar`; keep Fabric API and Fabric Language Kotlin; start the game.
  - Expected: the game starts; the mod list (Mod Menu, if installed) shows one mod "Unified" and no "Unified: QoL", "Unified: Optimizations" or "Unified Settings (Library)".
  - Observations / evidence:
- [ ] **R1-02 — Every choice kept** · High · Status: Pending
  - Preconditions: R1-01 done.
  - Steps: open Unified Settings with `U` and with Options → Unified Settings…; walk every QoL and Optimizations feature; check Home (opening behavior, experimental features); check Controls for the Unified keys.
  - Expected: every switch, setting, experimental choice and key binding is exactly as before the upgrade; the remembered feature opens if the opening behavior was "last feature".
  - Observations / evidence:
- [ ] **R1-03 — Daily features unchanged** · High · Status: Pending
  - Preconditions: R1-01 done; a disposable world or server.
  - Steps: use the features used day to day (for example Zoom, Food HUD, Target Info, Inventory Search, Chat Heads, FastQuit when leaving a world).
  - Expected: the same behavior as with the three JARs; no new warning in `logs/latest.log`.
  - Observations / evidence:
- [ ] **R1-04 — Old JAR left installed** · Medium · Status: Pending
  - Preconditions: a **dedicated test instance** (not the PO's real one), set up as in R1-01.
  - Steps: copy an old `unified-qol-*.jar` next to the client JAR; start the game; then remove it and start again.
  - Expected: Fabric's "Incompatible mods found" screen names Unified: QoL and the game does not load; no file is deleted or changed; after removing the old JAR the game starts normally.
  - Observations / evidence:
- [ ] **R1-05 — Server companion with the new client** · Medium · Status: Pending
  - Preconditions: a Fabric server with Unified Server Fabric (or Paper with Unified Server Paper) whose Minecraft EULA the PO accepted; a Trial Spawner in cooldown. Blocked until then, like SC3/SC4.
  - Steps: join with the client and look at the spawner.
  - Expected: Target Info shows the exact cooldown, as with the former QoL JAR (the protocol is unchanged).
  - Observations / evidence:

### Optimizations in Java (R2.1) — Medium priority

R2.1 rewrote Fast IP Ping, FastQuit and the Optimizations settings panel in
Java with the same behavior. Automated evidence (2026-12-08): the translated
unit tests, the `fastipping` and `fastquit` game tests, the Settings game test
and packaged installs. The existing FQ and FIP cases passed on the Kotlin
build; these two checks confirm the Java build in normal use.

- [ ] **R21-01 — FastQuit with the Java build** · Medium · Status: Pending
  - Preconditions: a client JAR built at or after the R2.1 commit; a disposable singleplayer world.
  - Steps: leave the world; reopen it immediately; leave again and close the game at once.
  - Expected: the menu returns at once with the "saving" toast and then "saved"; reopening waits for the save; closing the game waits for it; the world opens intact afterwards.
  - Observations / evidence:
- [ ] **R21-02 — Fast IP Ping and the settings panel with the Java build** · Medium · Status: Pending
  - Preconditions: same build; a LAN or Tailscale server entered by IP in the server list.
  - Steps: refresh the server list; open Unified Settings → Optimizations; turn each feature off and on.
  - Expected: the server shows its ping as before; the panel shows the same texts, status and switch; choices are saved to `config/unified_optimizations/config.json`.
  - Observations / evidence:

### QoL in Java (R2.2) — Medium priority

R2.2 rewrote QoL's remaining Kotlin (search core, shared inventory layout,
Inventory Search and Inventory Tabs geometry, Enhanced Statistics model and
views, settings-descriptor checks) in Java with the same behavior.
Automated evidence (2026-12-08): the 429 QoL unit tests plus a migration
regression test, every client game test, the Settings and companion game
tests and packaged installs with a pre-R2.2 configuration. These checks
confirm the Java build in normal use, in the PO's own instance.

- [ ] **R22-01 — Inventory Search and the shared layout with the Java build** · Medium · Status: Pending
  - Preconditions: a client JAR built at or after the R2.2 commit; an existing configuration from an earlier build.
  - Steps: open a chest, a double chest, a furnace and the player inventory (with and without the recipe book) at GUI scales 2 and 4; type a query, use Ctrl+F, clear it.
  - Expected: the search field (or its icon) sits where it did before, never over another widget; matching slots stay bright and others dim exactly as before; the configuration file is unchanged apart from choices you make.
  - Observations / evidence:
- [ ] **R22-02 — Inventory Tabs (experimental) with the Java build** · Medium · Status: Pending
  - Preconditions: same build; experimental features enabled in Unified Settings, Inventory Tabs on; several containers in reach.
  - Steps: open a container; switch tabs; page with Previous and Next at a narrow GUI; try a switch with an item on the cursor and while sneaking.
  - Expected: same tab order, rows and paging as before; the refusal messages appear as before; with experimental features off the tabs do not appear at all.
  - Observations / evidence:
- [ ] **R22-03 — Enhanced Statistics with the Java build** · Medium · Status: Pending
  - Preconditions: same build; a world with statistics; a configuration where the statistics screen was used before R2.2.
  - Steps: open Statistics; check each tab's remembered sort, direction, group and hide-zeros; change them, close and reopen the game; search by name and id.
  - Expected: the remembered views from the older build are read as before; totals, units, number formats (en_us and pt_br) and sort orders are unchanged; the new choices are remembered.
  - Observations / evidence:

### Settings in Java (R2.3) — Medium priority

R2.3 rewrote the Settings system (workspace, Home, search, experimental
gate, preferences file, key and Options button) in Java with the same
behavior. Automated evidence (2026-12-09): 44 Settings unit tests, every
client game test, the Settings runtime tests on Fabric and NeoForge, and
packaged installs with configuration files written by the Kotlin build.
These checks confirm the Java build in normal use, in the PO's own instance.

- [ ] **R23-01 — Settings workspace with the Java build** · Medium · Status: Pending
  - Preconditions: a client JAR built at or after the R2.3 commit; an existing `config/unified_settings/config.json` from an earlier build.
  - Steps: press U in a world and on the title screen; open Settings from Options with the button; browse Home, both modules and several categories; search with accents, with a pasted no-break space and with no match; clear the search.
  - Expected: the workspace opens where it did before (Home, or the remembered feature if "Open on last feature" was chosen); layout, texts (en_us and pt_br), search results and the Options button position are unchanged.
  - Observations / evidence:
- [ ] **R23-02 — Settings choices and the experimental gate with the Java build** · Medium · Status: Pending
  - Preconditions: same build.
  - Steps: change the opening behavior; toggle a QoL feature and Fast IP Ping, apply and cancel; enable and disable experimental features; close and reopen the game.
  - Expected: every choice is remembered as before; cancel discards changes; Inventory Tabs appears only with experimental features on; `config/unified_settings/config.json` keeps its layout and any unknown key.
  - Observations / evidence:

### No Kotlin runtime (R2.4) — Medium priority

R2.4 removed Fabric Language Kotlin and Kotlin for Forge as requirements.
Automated evidence (2026-12-09, CachyOS, disposable instances): every client
game test on a development classpath without Kotlin, the Settings runtime
tests, and packaged Fabric and NeoForge installs without Kotlin, with Kotlin
installed alongside, and with a configuration from earlier builds. What only
a person can check is the PO's own instance.

- [ ] **R24-01 — The PO's instance without Fabric Language Kotlin** · Medium · Status: Pending
  - Preconditions: the PO's usual Fabric instance with a client JAR built at or after the R2.4 commit and existing choices; a backup of `config/` and `options.txt`; no other installed mod that needs Fabric Language Kotlin.
  - Steps: close the game; remove Fabric Language Kotlin from `mods/`; start the game; open Unified Settings (U and the Options button); use a few features in a world; quit.
  - Expected: the game starts without a dependency error; every choice, the remembered Settings feature, the experimental gate and key bindings are as before; the game closes cleanly.
  - Observations / evidence:
- [ ] **R24-02 — Next to a mod that needs Fabric Language Kotlin** · Low · Status: Pending
  - Preconditions: a disposable Fabric instance with Unified, Fabric API, Fabric Language Kotlin and any mod that requires it.
  - Steps: start the game; open Unified Settings; quit.
  - Expected: both mods load; Unified behaves as without Fabric Language Kotlin.
  - Observations / evidence:

## Unified Search (`unified_search`, US2)

Written by US0 (2026-12-10) from the
[specification](../qol/specifications/unified-search-v1.md) §12–§16;
runnable since US2 (2026-12-10) with a client JAR built at or after the US2
commit; US-05 needs an RV3 build (2026-12-22). Automated corpus and
game tests (`runGameTestUnifiedsearch`, packaged smoke) are not manual QA.
Disposable worlds and test instances only; Unified Search is on by default
(Unified Settings → Unified: QoL → Inventory → Unified Search; Search → Unified Search since US2.2).

- [ ] **US-01 — Creative search in Portuguese** · High · Status: Pending
  - Preconditions: creative world; language Português (Brasil); Unified Search on.
  - Steps: search `elytra`, `elitro`, `elyrta`, `isqueiro`, `picareta diamante`, `minecraft:elytra`, `#minecraft:logs`.
  - Expected: Élitros found by the first four plus the identifier query; Flint and Steel (Pederneira) by `isqueiro`; Diamond Pickaxe by the multi-word query; tag search shows exactly what vanilla shows; native matches listed first. Also try `maca` (apples and Maça), `copper` (copper items, no Hopper) and a typo with a native match (no extra fuzzy items).
  - Observations / evidence:
- [ ] **US-02 — Recipe book keeps availability** · High · Status: Pending
  - Preconditions: survival world with some recipes unknown; crafting table.
  - Steps: in the inventory's 2×2 book and at a crafting table, search an English name of a known and of an unknown recipe, `isqueiro`, and a typo; toggle "craftable only" with and without materials; switch book tabs and pages.
  - Expected: known recipes found by English names and aliases; unknown recipes never shown; 3×3-only recipes not offered in the 2×2 grid; the craftable filter, tabs and page order behave exactly as without Unified.
  - Observations / evidence:
- [ ] **US-03 — Language and resource-pack changes** · Medium · Status: Pending
  - Preconditions: creative world; a resource pack that renames an item in `en_us`.
  - Steps: search in pt_BR; switch to English and back; enable the pack; search the renamed English name.
  - Expected: results follow the current language and the pack's English name; no stale results after each reload.
  - Observations / evidence:
- [ ] **US-04 — Feature off equals vanilla** · High · Status: Pending
  - Preconditions: as US-01.
  - Steps: turn Unified Search off in Unified Settings; repeat US-01's queries.
  - Expected: exactly vanilla results (for example `elytra` finds nothing in pt_BR); turning it back on restores Unified matches without reopening the game.
  - Observations / evidence:
- [ ] **US-05 — JEI or REI present (RV3)** · Medium · Status: Pending. Automated by `RV3-JEI` and `RV3-REI`; this is the PO's look at the experience
  - Preconditions: a disposable instance with JEI **or** REI for the target version; pt_BR.
  - Steps: with REI, first follow the line in Unified Settings → Unified Search. Search `elytra`, `isqueiro`, `elyrta`, `@minecraft isqueiro`, `-pederneira`; switch Unified Search off and on with the text still typed; press `Ctrl+F` over an item; open a double chest with Shulker Boxes at GUI scale 3.
  - Expected: names and aliases found while on, the viewer's own results while off; prefixes and exclusion unchanged; the viewer's search focused and nothing swapped; with JEI the tabs column beside the chest is clickable.
  - Observations / evidence:
- [ ] **US-06 — Compatibility pass** · Medium · Status: Pending
  - Preconditions: the PO's usual client mod list (disposable instance).
  - Steps: open creative search, a recipe book and Inventory Search; type queries.
  - Expected: no crash, no duplicated or missing native results, no log errors from Unified.
  - Observations / evidence:

## Unified Server Settings module and module navigation (SC9.3)

Written 2026-12-14 from the
[administration spec §7](../specifications/unified-server-administration-v1.md#7-unified-server-settings-module-sc93)
and [Settings §31](../architecture/unified-settings-integration.md#31-module-selector-and-contextual-sidebar-sc93-implemented-2026-12-14).
Autonomous coverage: `SettingsWorkspaceGameTest.moduleNavigation` and the
SC9.3 steps of AT3 (`ServerSettingsUiScenario`). These manual cases cover
what the PO sees and feels, not what the automation already asserts.
Disposable servers and test instances only.

- [ ] **SC93-01 — Module tabs feel right** · Medium · Status: Pending
  - Preconditions: Unified Client on 26.3 or 26.4; English, then Português (Brasil).
  - Steps: open Unified Settings; switch modules with the mouse, then with Tab and Left/Right; resize the window small; edit a QoL setting without applying and switch modules.
  - Expected: one module highlighted; the sidebar shows only its categories; each module returns to its own last page; the unsaved edit is still there; labels fit or end in "...".
  - Observations / evidence:
- [ ] **SC93-02 — Administer a real server** · High · Status: Pending
  - Preconditions: a disposable Fabric or Paper server with Unified Server; one operator and one ordinary player.
  - Steps: as the player, open Unified Server → Overview and Configuration; as the operator, change a boolean and a number, Apply, then Undo an unsaved edit and Reload; change a value from the console while an edit is pending, then Apply.
  - Expected: the player sees versions only; the operator sees values and diagnostics; saved values match `/unified config`; the console change is reported as changed by someone else and the edit stays unsaved.
  - Observations / evidence:
- [ ] **SC93-03 — Disable the companion from the page** · Medium · Status: Pending
  - Preconditions: as SC93-02, operator.
  - Steps: set `enabled` off and Apply; then turn it back on from the console and reconnect.
  - Expected: a warning before applying; afterwards the page says the companion was switched off by you and the session ended, never "Saved"; after reconnecting the Overview is connected again.
  - Observations / evidence:

## First release candidate (QA1)

Planned by RM0 (2026-12-10) from the
[release plan](../development/release-plan.md) §3 and §6. QA1 writes the
full checklist (one case per acceptance criterion and per distributed
feature, reusing the feature cases above); the cases below are the ones
that need the PO's own environments. All are **Blocked** until a release
candidate exists. Cases on the PO's personal Paper server additionally need
a separate explicit authorisation; the PO installs and tests, after the
backup of release plan §6.1. Agents never accept the EULA or touch that
server.

- [ ] **QA1-01 — Packaged release candidate on Linux** · High · Status: Blocked (no release candidate: V1, R3, R4, US2 pending)
  - Preconditions: the release candidate JARs from `dist/`; a fresh disposable instance per advertised loader; an upgraded copy of the PO's configuration.
  - Steps: install; start; open Unified Settings; exercise every distributed feature once; check that Inventory Tabs is absent and cannot be enabled (configuration edit, experimental switch); quit.
  - Expected: every distributed feature works; preferences preserved; no Inventory Tabs entry or behavior; no errors in `latest.log`.
  - Observations / evidence:
- [ ] **QA1-02 — Packaged release candidate on Windows 11** · High · Status: Blocked (no release candidate)
  - Preconditions: as QA1-01, on real Windows 11 hardware.
  - Steps: as QA1-01.
  - Expected: as QA1-01.
  - Observations / evidence:
- [ ] **QA1-03 — Companion on the PO's Paper server** · High · Status: Blocked (no release candidate; needs separate PO authorisation)
  - Preconditions: backup and baseline of release plan §6.1 done; the release candidate server JAR; one Unified client and one vanilla client.
  - Steps: install the plugin; start; Unified client joins and looks at a cooling Trial Spawner; vanilla client joins and plays; both disconnect and reconnect; record TPS/MSPT against the baseline; check other plugins' logs.
  - Expected: exact cooldown shown to the Unified client; vanilla client unaffected; capability negotiation and reconnection clean; no plugin conflict; no measurable TPS/MSPT change.
  - Observations / evidence:
- [ ] **QA1-04 — Unified client without a companion** · High · Status: Blocked (no release candidate)
  - Preconditions: the release candidate client; a vanilla or Paper server without the companion.
  - Steps: join; use Target Info on a Trial Spawner and other blocks; use the other features.
  - Expected: client-side behavior only ("Cooling down" without a time); no custom packet sent; nothing breaks.
  - Observations / evidence:
- [ ] **QA1-05 — Companion rollback** · Medium · Status: Blocked (as QA1-03)
  - Preconditions: QA1-03 done.
  - Steps: follow the rollback of release plan §6.1 (stop, remove the JAR and `plugins/UnifiedServer/`, start); join with both clients.
  - Expected: server starts as before; worlds intact; Unified client falls back to client-side Target Info.
  - Observations / evidence:

## Known issues

Problems found during manual QA that do not fail a case. Each points to where
it is documented; none is fixed until the PO schedules it.

| ID | Module | Feature | Issue | Status | Evidence | Details |
| --- | --- | --- | --- | --- | --- | --- |
| KI-IS1 | QoL | Inventory Search | On a large chest, the search field overlaps a button added by Inventory Profiles Next (Windows 11, Minecraft 26.3, Fabric). Search otherwise works; IS-01 to IS-08 stay Passed. | Open, not fixed; MG2 moved the field out of the title row (2026-12-01), to be checked with the mod in IS-09. Possible long-term solution: the [modular layout](../development/technical-backlog.md#a3-known-compatibility-issue-ki-is1) (BL-IS1), not a promise | PO screenshot, Windows 11 session reported 2026-11-30 | [inventory-search-v1 §15.7](../qol/specifications/inventory-search-v1.md#157-known-issues) |

## Decisions pending QA

These stay open until the PO decides; QA results inform them but do not
resolve them.

| ID | Status | Question | Depends on |
| --- | --- | --- | --- |
| Q-FQ1 | [Approved 2026-11-30] | FastQuit on by default for configurations without an explicit choice | FQ-01 to FQ-10 |
| Q-FQ2 | [Proposed] | Keep the rule that every world access waits for a pending save (not only the same world)? | FQ-03, FQ-08 |
| Q-FQ3 | [Proposed] | Keep FastQuit's settings to the on/off switch? | — |
| Q-FIP8 | [Open] | Confirm Fast IP Ping on by default for non-public IPs. | FIP-01 to FIP-07 |
| Q-FIP3 | [Open] | Public IPs stay on the vanilla path: optimizing them would skip the blocklist check of their PTR name. | FIP-06 |
| Q-ES9 | [Approved 2026-11-29] | Enhanced Statistics on by default: yes; QA confirms it | ES-01 to ES-07 |
| Q-IS9 | [Approved 2026-11-28] | Inventory Search on by default: yes; QA confirms it | IS-01 to IS-08 |
| Q-IT11 | [Approved 2026-11-30] | Inventory Tabs on by default: yes; QA confirms it (its own switch; since 2026-12-01 it also needs the experimental gate) | IT-01 to IT-13 |
| Q-EX1 | [Open] | Should Inventory Tabs default to individually OFF, so turning the experimental gate on enables nothing by itself? | IT-13 |
| Q-IT15 | [Open] | Player inventory: the search field left one tab per page; since MG3 (2026-12-02) the tabs have their own row with five tabs per page. Enough, or narrower tabs? | IT-12, IT-14 |
| Q-IT16 | [Open] | No tabs when there is less than 18 px above the container (large chest in small windows). Accept? | IT-12 |

Pending work that is not a QA case (layout, themes, experimental defaults) is
tracked in the [technical backlog](../development/technical-backlog.md).

## Completed

### Target Info: Player List overlap (BUG-TI-01) — High priority

Added 2026-12-14. The PO reproduced the overlap on their own multiplayer
server; the fix and its automated regression (`TI-PLAYERLIST-TCP`) are in
[Target Info §28](../qol/specifications/target-info-v1.md#28-bug-ti-01-target-info-and-the-player-list-implemented-2026-12-14).

- [x] **TI-PL-M1 — Player List on your server** · High · Status: Passed (PO, 2026-12-16, including remapping)
  - Preconditions: the Unified Client build from this change, your own
    multiplayer server.
  - Steps: look at a block so Target Info shows; hold the Player List key;
    release it; then rebind the Player List key in Controls and repeat with
    the new key, and also hold the old key.
  - Expected: Target Info disappears while the Player List is shown and
    comes back as soon as it closes; with the new binding, holding the old
    key alone changes nothing; the rest of the HUD is unaffected.
  - Observations / evidence: PO consolidated regression on 2026-12-16, including remapped bindings.

### Enhanced Debug (ED0–ED2)

Added 2026-12-21; closed 2026-12-22 by the PO's manual validation (21
checks, all PASS: F3 customization, mob counting in a Piglin farm on the
PO's Paper server, compatibility). ED-13 to ED-15 were added to record
checks of that report that had no case. Details in
[spec §9.4](../qol/specifications/enhanced-debug-v1.md#94-manual-qa-po-2026-12-22).

- [x] **ED-01 — Palette readability** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: open F3 with the default entries, in daylight, at night, in the Nether and underwater.
  - Expected: every colored line stays readable; the palette looks restrained, not a rainbow; warnings keep their colors.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Default palette readability: PASS.
- [x] **ED-02 — Swatches in F3 + F6** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: F3 + F6; scroll, search, change modes, switch profiles; GUI scales 1–4 and Auto.
  - Expected: one swatch per text entry, none on renderer toggles; nothing clipped or covered; modes and profiles behave as in vanilla.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): F3 + F6 color selectors and different GUI scales: PASS.
- [x] **ED-03 — Color picker** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: open a swatch; use the sliders, presets and hex field; Done, Cancel, Escape, Reset; Restore palette defaults.
  - Expected: live preview behind the picker; Done keeps, Cancel and Escape discard; Reset returns the palette color; restore asks first.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Preset and hexadecimal color selection; individual and complete palette restoration: PASS.
- [x] **ED-04 — Persistence** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: customize three entries and the entity metric; restart the game.
  - Expected: colors, metric mode and color are kept; vanilla's debug profile is unchanged.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Persistence after restarting: PASS.
- [x] **ED-05 — Disable and enable** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: turn Enhanced Debug off and on in Unified Settings with F3 open.
  - Expected: off: vanilla colors, no swatches, no metric, no label; on: everything back, nothing lost.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Vanilla behavior after disabling Enhanced Debug: PASS.
- [x] **ED-06 — Metric settings section** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: Unified Settings → Enhanced Statistics; use Off / Overlay / Always and the swatch; turn off the Enhanced Statistics screen.
  - Expected: buttons look and behave like F3 + F6; the metric keeps working with the Statistics screen replacement off.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Metric configuration in Enhanced Statistics; Off, Overlay and Always; all three visibility modes: PASS.
- [x] **ED-07 — Entity count in a mob farm** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: look at a crowded farm block (for example piglins or zombified piglins), then at its neighbours.
  - Expected: label and F3 lines match the mobs in the targeted block only; mixed blocks show the total; it follows the target at once.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Counting mobs in a real Piglin farm, mixed mob types, live count updates, exclusion of neighbouring blocks: PASS.
- [x] **ED-09 — Portuguese** · Low · Status: Passed (PO, 2026-12-22)
  - Steps: switch to Português (Brasil); open F3, F3 + F6, the picker and the settings section.
  - Expected: every Unified text translated; entity names localized.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): English and Brazilian Portuguese: PASS.
- [x] **ED-13 — Sodium** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: F3 with Sodium installed.
  - Expected: colors, swatches and metrics work; Sodium's F3 additions stay intact.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Sodium PASS.
- [x] **ED-14 — Food HUD debug information** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: the Food HUD's F3 line next to Enhanced Debug.
  - Expected: the line shows correct food and saturation values.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): Food HUD debug information PASS, on the build before ED2.1 (the line was then a vanilla entry). ED2.1's metric is ED-16.
- [x] **ED-15 — Coexistence with other HUDs** · Medium · Status: Passed (PO, 2026-12-22)
  - Steps: F3, the label and the metrics with the other Unified HUDs visible.
  - Expected: no overlap or interference.
  - Observations / evidence: PO manual validation, 2026-12-22 (21 PASS, 0 FAIL): coexistence with other HUDs PASS.

### Dropped cases

- [ ] **IT-01 — Basic switching** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-02 — Reach and removal** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-03 — Server refusals** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-04 — Screen transition** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-26 — SA3.2: compact Inventory Sort controls** · Medium · Status: Dropped 2026-12-17 (SA3.3)
  - Reason: Inventory Sort is suspended and absent from the client (Q-SA32-1). Replaced by IT-32.
- [ ] **IT-27 — SA3.2: read-only lock** · Medium · Status: Dropped 2026-12-17 (SA3.3)
  - Reason: tabs no longer appear without interactive Shulker Access, so a release client never shows the read-only lock. Replaced by IT-18 and IT-19.
- [ ] **IT-05 — Cursor stack, drag and sneaking** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-06 — Inventory Search together** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-07 — Keyboard and narration** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-08 — JEI / REI layout** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-09 — Paper server with protection** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-10 — Uninstall safety** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-11 — Competing tab mod** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-12 — Horizontal layout, stable order and paging** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-14 — Tabs above Search (MG3 shared layout)** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.
- [ ] **IT-13 — Experimental gate and kept preference** · Medium · Status: Dropped 2026-12-17 (SA3.1)
  - Reason: tested nearby world-container navigation, which SA3.1 removed. Replaced by IT-15 to IT-21.

- [ ] **SET-ML-04 — NeoForge: missing Kotlin for Forge** · Medium · Status: Dropped 2026-12-09 (R2.4)
  - Reason: since R2.4 the interim NeoForge mod does not require Kotlin for Forge, so the expected refusal no longer applies. The opposite (start without it) is checked automatically by `tests/packaged/settings.sh start neoforge no-kotlin` ([integration §28](../architecture/unified-settings-integration.md#28-no-kotlin-runtime-r24-implemented-2026-12-09)). Never run manually; no result recorded.

### Windows 11 manual QA session (PO report, recorded 2026-11-30)

The PO reported these results on Windows 11 (35 Passed, 2 Blocked, 0 Failed;
the Blocked cases FQ-11 and SH-04 stay above). The report gives the result of
each case; it includes no logs, screenshots, timings, build versions or
commits, so none are recorded here.

#### FastQuit (`fast_quit`)

- [x] **FQ-01 — Normal Save and Quit** · High · Status: Passed
  - Preconditions: a new disposable world; FastQuit on.
  - Steps: place and break blocks, change the inventory, fill a chest;
    Save and Quit.
  - Expected: the title screen appears without errors; "World saved" follows.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-02 — Immediate reopening** · High · Status: Passed
  - Preconditions: FQ-01 world; FastQuit on.
  - Steps: make a change, Save and Quit, and immediately open the same world.
  - Expected: "Finishing saving the previous world..." shows until the save
    ends, then the world opens; no session-lock error; the change is present.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-03 — Open another world** · High · Status: Passed
  - Preconditions: two disposable worlds; FastQuit on.
  - Steps: leave world A and immediately open world B.
  - Expected: B opens only after A's save finished (waiting message); both
    worlds keep their changes.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-04 — Exit the game during a background save** · High · Status: Passed
  - Preconditions: a world with explored terrain; FastQuit on.
  - Steps: leave the world and immediately press Quit Game. Repeat, closing
    the window instead.
  - Expected: the game waits for the save, then exits. After restarting, the
    changes are present and `latest.log` has no "Failed to unlock".
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-05 — Data persistence** · High · Status: Passed
  - Preconditions: after FQ-01 to FQ-04.
  - Steps: reopen each world and check the player position, inventory,
    placed and broken blocks, entities (a named or penned animal) and chest
    contents.
  - Expected: everything matches the state before leaving.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-06 — Vanilla comparison** · High · Status: Passed
  - Preconditions: FastQuit off.
  - Steps: Save and Quit; reopen.
  - Expected: vanilla behavior, with the "Saving world" screen until the save
    ends and no FastQuit toast.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-07 — Multiplayer** · High · Status: Passed
  - Preconditions: FastQuit on; the PO's Paper test server.
  - Steps: join, then disconnect.
  - Expected: disconnecting is unchanged (no FastQuit toast, nothing waits).
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-08 — Other world operations while saving** · High · Status: Passed
  - Preconditions: two disposable worlds; FastQuit on.
  - Steps: leave world A and immediately, on world B, do each of: create a
    new world, Edit, Edit → Make Backup, Edit → Optimize World, Delete.
    Repeat the leave before each.
  - Expected: each operation waits for A's save first; no error and no
    concurrent access to a world folder (Q-FQ2).
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-09 — Logs and errors** · High · Status: Passed
  - Preconditions: after FQ-01 to FQ-08.
  - Steps: read `latest.log` from each session.
  - Expected: no save failure, session-lock error, crash, or shutdown work
    abandoned at exit.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FQ-10 — Open to LAN** · Medium · Status: Passed
  - Preconditions: FastQuit on; a second client joined over LAN.
  - Steps: the host does Save and Quit.
  - Expected: the guest is disconnected as in vanilla; the world saves.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

#### Fast IP Ping (`fast_ip_ping`)

- [x] **FIP-01 — Tailscale IPv4** · Medium · Status: Passed
  - Preconditions: the Paper server's Tailscale `100.x.y.z` address.
  - Steps: add it to the server list; refresh.
  - Expected: status, player count and ping are shown.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FIP-02 — MagicDNS hostname** · Medium · Status: Passed
  - Preconditions: the server's Tailscale MagicDNS name.
  - Steps: add it; refresh; join.
  - Expected: resolves and connects normally (host names use the vanilla
    path).
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FIP-03 — LAN IPv4** · Medium · Status: Passed
  - Preconditions: the server's private LAN address (`192.168.x.y` or
    similar).
  - Steps: add it; refresh.
  - Expected: status is shown.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FIP-04 — Feature toggle** · Medium · Status: Passed
  - Steps: with FIP-01 and FIP-03 listed, turn Fast IP Ping off and refresh;
    turn it on and refresh.
  - Expected: status is shown in both states; the change applies without a
    restart.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FIP-05 — Joining is unaffected** · Medium · Status: Passed
  - Steps: join the server by IP and by host name, and via Direct Connect.
  - Expected: joining and playing behave as without the mod.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FIP-06 — Public-IP fallback** · Low · Status: Passed
  - Preconditions: an accessible server on a public IP, if one is available
    (otherwise mark Blocked).
  - Steps: add it by IP; refresh.
  - Expected: status works through the vanilla path (Q-FIP3).
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **FIP-07 — Invalid or unreachable address** · Medium · Status: Passed
  - Steps: add `999.1.1.1`, a private IP with no server, and a closed port.
  - Expected: vanilla's usual connection or resolve error for each; no hang,
    no crash.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

#### Target Info: placed Shulker Box

- [x] **SH-01 — Contents update** · Medium · Status: Passed
  - Steps: open a box, change its contents (a different first or
    predominant item), close it.
  - Expected: the icon updates to the new representative item.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **SH-02 — Block replacement** · Medium · Status: Passed
  - Steps: open and close a box; break it and place another (or the same) box
    at the same position.
  - Expected: the box is unknown again (no icon) until opened.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **SH-03 — Session reset** · Medium · Status: Passed
  - Steps: open and close a box; disconnect and reconnect.
  - Expected: the box is unknown until opened again.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

#### Unified Server wording in Portuguese (L10N1)

- [ ] **L10N-01 — pt_br Unified Server tab on a dedicated server** · Low · Status: Pending
  - PO, 2026-12-16: wording and dedicated Paper UI passed. Account and scale matrix unconfirmed.
  - Preconditions: game language Portuguese (Brasil); a Unified Server Fabric or Paper test server; an operator
    account and a non-operator account.
  - Steps: open Settings → Unified Server with no world, then connected to the server (Overview, Configuration,
    the diagnostics section); as the operator, turn "Unified Server ativado" off and read the warning and results;
    connect to a vanilla server.
  - Expected: every text says "Unified Server" or "módulo do servidor", never "companheiro"; texts fit their
    layout at GUI scales 2 to 4; the meaning matches the English text.
  - Observations / evidence: Automated pt_br screenshots exist for no world and the integrated host only
    (2026-12-15); a dedicated-server connection needs the PO's EULA-accepted fixtures.

#### Enhanced Statistics (`enhanced_statistics`)

- [x] **ES-01 — Vanilla parity and switch** · Medium · Status: Passed
  - Steps: open Statistics (Pause menu) with the feature off, then on; switch
    it in the Unified Settings workspace without restarting.
  - Expected: off, vanilla's screen; on, the same tabs, loading text and Done
    button plus the toolbar; the values match between the two (formatting
    aside: localized numbers and units).
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [ ] **ES-08 — Unified Search in Enhanced Statistics (ES2)** · Medium · Status: Pending
  - PO, 2026-12-16: search passed. Modded entries and large profiles remain unconfirmed.
  - Preconditions: a world with some play; Unified Search on.
  - Steps: in each tab search by an English name while playing in pt_br, an
    item alias ("isqueiro"), a typing mistake ("zombei"), `#logs` on Items and
    `minecraft:` ids; combine with Hide zeros and a sort; switch Unified Search
    off in Settings and repeat; switch Enhanced Statistics off.
  - Expected: Unified on: matches as in
    [the specification](../qol/specifications/enhanced-statistics-v1.md) §16;
    the sort and values never change; Unified off: only name and id words
    match; Enhanced Statistics off: vanilla's screen. Needs a real-play check
    with modded entries and a large profile (the automated run uses synthetic
    statistics and one mod statistic).
  - Observations / evidence: Automated Fast acceptance only (AT2-STATS, Fabric
    26.3 and 26.4, 2026-12-15); no manual report yet.

- [x] **ES-02 — Paper server** · Medium · Status: Passed
  - Preconditions: the Paper test server; some play on it.
  - Steps: open Statistics; search, sort and filter; press the refresh button
    a few times (it re-enables after about 2 seconds); reopen.
  - Expected: values equal those on vanilla's screen; refresh brings new
    values; no error, kick or packet-limit warning; a single "Retrieving
    statistics..." per opening.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **ES-03 — Long-lived player** · Medium · Status: Passed
  - Preconditions: a player with many hours and hundreds of item rows.
  - Steps: open each tab; sort Items by every column (toolbar and column
    icons, twice each); search; check the totals; look for block-only rows
    such as Wall Torch.
  - Expected: no visible delay; totals equal the column sums; the same order
    every time a sort is repeated; "Distance travelled" excludes falling.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **ES-04 — Portuguese** · Medium · Status: Passed
  - Steps: game language pt_br; search with and without accents (for example
    "distancia", "Distância"); read times, distances and large counts.
  - Expected: both find the same rows; every new label is translated; numbers
    use "1.234,5" and units read naturally (s, min, h, d, a; cm, m, km).
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **ES-05 — Keyboard, narrator, small window** · Medium · Status: Passed
  - Steps: navigate only with the keyboard; enable the narrator; repeat at
    GUI scale 4 in a 1280×720 window.
  - Expected: every control is reachable and narrated; nothing overlaps.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **ES-06 — Modded statistics** · Low · Status: Passed
  - Preconditions: a mod that registers custom statistics (if one is available;
    otherwise Blocked).
  - Steps: open General; search for the mod's statistic.
  - Expected: shown in its unit's group, or in Other with the mod's own
    formatting; statistic types added by mods appear as "Type: entry" under
    Other.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **ES-07 — Preferences after a restart** · Low · Status: Passed
  - Steps: choose the Items tab, a column sort and hide zeros; close
    Statistics; restart the game; open Statistics.
  - Expected: it opens on Items with the same sort and filter; the workspace
    shows the remembered values; resetting the feature's settings restores
    the defaults.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

#### Inventory Search (`inventory_search`)

- [x] **IS-01 — Basic search** · Medium · Status: Passed
  - Steps: in a double chest with mixed items, press Ctrl+F and type a name,
    an id (`minecraft:diamond`), an enchantment (`mending`, also on an
    enchanted book) and two words (`diamond sword`); then clear the field.
  - Expected: matches get a gold frame, other items are dimmed but still
    recognizable, empty slots are unchanged; the count inside the field is
    right (red at 0); clearing restores the vanilla look.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **IS-02 — Keys while typing** · High · Status: Passed
  - Steps: with the field focused, type `e`, `1`–`9`, `f`, `q` while hovering
    an item; press Backspace; press Escape, then Escape again. Reopen the
    container.
  - Expected: the keys only type; nothing moves, drops or closes; Backspace
    edits; the first Escape unfocuses, the second closes; the field is empty
    after reopening.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **IS-03 — Clicks unchanged** · High · Status: Passed
  - Steps: with an active query: click, Shift-click, Shift-double-click,
    drag-spread, and click the field while carrying an item.
  - Expected: every action behaves as without the feature; nothing is dropped
    by clicking the field.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **IS-04 — Screens and placement** · Medium · Status: Passed
  - Steps: open the player inventory (recipe book closed and open), a chest, a
    double chest, a barrel, an Ender Chest, a Shulker Box and a hopper, at
    1920×1080 and 1280×720 and at every GUI scale offered; also a double chest
    renamed with a long name.
  - Expected: the field never covers the title, a slot or the recipe book; with
    a long name at a small size a search icon appears instead, and Ctrl+F or a
    click opens it.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **IS-05 — Inventory Mouse Tweaks** · High · Status: Passed
  - Steps: with an active query, use every Mouse Tweaks gesture.
  - Expected: gestures work exactly as without a query.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **IS-06 — Live contents and Paper** · Medium · Status: Passed
  - Preconditions: the Paper test server; a hopper feeding a chest, or a
    second player.
  - Steps: keep a query active while the contents change; also open a plugin
    menu, if one is available.
  - Expected: the highlight follows the change within a moment; no kick or
    error; plugin menus are only highlighted.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **IS-07 — Recipe viewers** · Low · Status: Passed
  - Preconditions: JEI or REI for 26.3 installed (if available; otherwise
    Blocked).
  - Steps: open the inventory and a chest; press Ctrl+F; click the Inventory
    Search field and type.
  - Expected: no overlap with their panels or search field; Ctrl+F goes to
    the recipe viewer, not Inventory Search; both searches usable.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

- [x] **IS-08 — Portuguese and narrator** · Low · Status: Passed
  - Steps: pt_br; search "picareta", "eficiencia" and "afiacao"; enable the
    narrator and focus the field.
  - Expected: accent-insensitive matches; the hint, value and count are
    narrated.
  - Observations / evidence: Passed in the PO's manual QA session on Windows 11, reported to the agent on 2026-11-30. The PO reported the result only; no logs, screenshots or timings were supplied.

## RM3 automation migration (2026-12-11)

**[Approved]** Formal release cases must execute autonomously. Preserve
historical statuses and PO reports. [AT0](../architecture/autonomous-acceptance.md#migration-and-execution-proposed)
proposes mapping each applicable case ID to a runnable scenario, with
machine-readable verdict and linked evidence. An existing manual pass
does not establish cross-version automated coverage. No case status was
changed in this discovery.


### AT1 baseline evidence

The [AT1 case manifest](../../tests/acceptance/cases.json) links the first
automated baseline to existing Settings and Sound Control requirements.
The Settings production smoke checks the covered Options geometry and
legacy key migration in an isolated profile. It does not close the broader
PO profile migration, Mod Menu, or companion cases. The EULA probe checks
prerequisites only. Keep existing case statuses pending full case migration
and evidence review.


### AT2 automation traceability

The [AT2 coverage matrix](at2-acceptance-coverage.md) links each register
ID to its runnable scenario or remaining fixture work, with execution
outcomes and evidence locations. Existing manual statuses and PO reports
are preserved. A successful fixture run can provide partial evidence for
a larger case. Dedicated and Paper network scenarios remain AT3 work.
