# Qualification ledger

What was shown, on which commit and with which artifact. Generated from
[qualification-ledger.json](qualification-ledger.json) by `tests/acceptance/ledger.py render`; do not edit
this page by hand.

**This is not a support claim.** Development completion, automated evidence, manual QA and publication are
separate. Evidence of different commits does not add up to the qualification of a final artifact: that needs
one frozen candidate commit and the full applicable matrix on it.

Runs of a checkout with uncommitted changes are left out, even when they passed. Older evidence, manual QA and
game-test counts are in the [handoff](pre-rel1-handoff.md), [the client record](../qa/r4-neoforge-client.md) and
[the Paper record](../qa/sa4.md). Consolidated manual QA is MANUAL_QA_PENDING for every target (deferred by the PO).
NeoForge is **beta** (upstream has no stable build) for 1.21.2 (21.2.1-beta), 1.21.6 (21.6.20-beta), 1.21.7 (21.7.25-beta),
1.21.9 (21.9.16-beta), 26.1 (26.1.0.19-beta), 26.1.1 (26.1.1.15-beta), 26.4 (26.4.0.34-beta) and 26.4.1 (26.4.1.5-beta);
Q-BETA, 2026-12-30. **REI on NeoForge 26.2 to 26.4.1** runs without Unified Search inside it (Q-REI, 2026-12-30): there
the REI scenario checks REI's own search, Unified's explanation and everything else.
**Fixtures.** Since 2026-12-30 every Fabric and Paper fixture exists. An older BLOCKED entry "missing fixture fabric-…" or
"paper-…" therefore means *not run yet*. The PO created the NeoForge and Forge fixtures on the laptop on 2027-01-01.
**Open defects and test gaps.** `SA3-TCP` failed on Fabric 1.21.10 and 1.21.11 because of BL-SA1, which concerned every installed
Fabric game before 26.1. It is corrected since 2027-01-01 (83640e71) and passes on every Fabric version; BL-SA1 is resolved ([backlog](technical-backlog.md#a15-shulker-access-on-installed-fabric-games-before-261)). Passes of
Shulker Access and Inventory Tabs from before that date on Fabric before 26.1 come from the development launch, which does not show it.
`AT3-FABRIC-MULTIPLAYER` is not applicable on 1.21 and 1.21.1: `AT3-FABRIC-QUIT-PING` makes the same checks there with a server in its own process
(BL-MP1, [backlog](technical-backlog.md#a14-fastquit-and-fast-ip-ping-against-a-dedicated-server-before-1212)). Entries from before 2027-01-01 show the old verdicts.

## Summary

Each cell counts scenarios whose latest verdict is PASS. Failures are named.

| Minecraft | Fabric | NeoForge | Forge | Paper |
| --- | --- | --- | --- | --- |
| 1.21 | build 2<br>client 17<br>TCP 6 (1 n/a)<br>transactions 2<br>viewers 3<br>(10 blocked) | build 2<br>client 1<br>server tests 1<br>TCP 1<br>viewers 2 | build 2<br>client 21<br>server tests 1<br>TCP 1 | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.1 | build 2<br>client 17<br>TCP 6 (**FAIL AT3-FABRIC-MULTIPLAYER**)<br>transactions 2<br>viewers 6<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP (1 blocked)<br>viewers 4 | build 2<br>client 21<br>server tests 1<br>TCP (1 blocked)<br>viewers 1 | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.2 | build 2<br>client 16<br>TCP 7<br>transactions 2<br>viewers 1<br>(10 blocked) | build 2<br>client 1<br>server tests 1<br>TCP 1<br>viewers 1 | — | — |
| 1.21.3 | build 2<br>client 16<br>TCP 7<br>transactions 2<br>viewers 1<br>(10 blocked) | build 2<br>client 16 (**FAIL itemtooltip**)<br>server tests 1<br>TCP 1<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP 1 | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.4 | build 2<br>client 16<br>TCP 6<br>transactions 2<br>viewers 1<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP (1 blocked)<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP (1 blocked) | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.5 | build 2<br>client 14<br>TCP 7<br>transactions 2<br>viewers 1<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP 1<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP 1 | — |
| 1.21.6 | build 2<br>client 16<br>TCP 7<br>transactions 2<br>viewers 1<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP 1<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP 1 | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.7 | build 2<br>client 16<br>TCP 7<br>transactions 2<br>viewers 2<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP 1<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP 1 | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.8 | build 2<br>client 39 (1 blocked)<br>TCP 6<br>transactions 2<br>viewers 2 (3 blocked)<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP (1 blocked)<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP (1 blocked) | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.9 | build 2<br>client 40<br>TCP 7<br>transactions 2<br>viewers 2<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP 1<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP 1 | — |
| 1.21.10 | build 2<br>client 40<br>TCP 6<br>transactions 2<br>viewers 2 (3 blocked)<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP (1 blocked)<br>viewers 1 | build 2<br>client 21<br>server tests 1<br>TCP (1 blocked) | build 2<br>TCP 1<br>(1 blocked) |
| 1.21.11 | build 2<br>client 40<br>TCP 6<br>transactions 2<br>viewers 5<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>TCP (1 blocked)<br>viewers 2 | build 2<br>client 21<br>server tests 1<br>TCP (1 blocked) | build 2<br>TCP 1 |
| 26.1 | build 2<br>client 7<br>TCP 7<br>transactions 2<br>(10 blocked) | build 2<br>client 1<br>server tests 1<br>TCP 1 | build 2<br>client 1<br>server tests 1<br>TCP 1 | — |
| 26.1.1 | build 2<br>client 7<br>TCP 7<br>transactions 2<br>(10 blocked) | build 2<br>client 1<br>server tests 1<br>TCP 1 | build 2<br>client 1<br>server tests 1<br>TCP 1 | — |
| 26.1.2 | build 2<br>client 7<br>TCP 7<br>transactions 2<br>viewers 2<br>(10 blocked) | build 2<br>client 1<br>server tests 1<br>TCP 1<br>viewers 2 | build 2<br>client 1<br>server tests 1<br>TCP 1 | build 2<br>TCP 1 |
| 26.2 | build 2<br>client 7<br>TCP 6<br>transactions 2<br>viewers 2<br>(10 blocked) | build 2<br>client 1<br>server tests 1<br>TCP (1 blocked)<br>viewers 2 | build 2<br>client 1<br>server tests 1<br>TCP (1 blocked) | build 2<br>TCP 1 |
| 26.3 | build 2<br>client 22<br>TCP 1<br>transactions 2<br>viewers 2 | build 2<br>client 1<br>server tests 1<br>TCP 1<br>viewers 2 | build 2<br>client 1<br>server tests 1<br>TCP 1 | build 2<br>TCP 6<br>transactions 3 |
| 26.4 | build 2<br>client 3<br>transactions 1 | build 2<br>client 1<br>server tests 1<br>viewers 2 | build 2<br>client 1<br>server tests 1 | — |
| 26.4.1 | build 2<br>client 3<br>transactions 1<br>viewers 2<br>(10 blocked) | build 2<br>client 22<br>server tests 1<br>viewers 2 | build 2<br>client 1<br>server tests 1 | — |

## Recipe viewers

The pinned official build and the latest verdict of its scenario (native search, input, panels, and the live
search switch where the viewer's API allows one; EMI's does not). *Not run* is no verdict. n/a: no official
build, or one without the API that the integration needs. Loader builds: [compatibility census](../discovery/mv0-compatibility.md).

| Minecraft | Viewer | Fabric | NeoForge | Forge |
| --- | --- | --- | --- | --- |
| 1.21 | REI | 16.0.799: PASS | 16.0.799: PASS | n/a |
| 1.21 | EMI | 1.1.12: PASS | 1.1.12: PASS | n/a |
| 1.21.1 | JEI | 19.76.1.484: PASS | 19.76.1.484: PASS | 19.76.1.484: PASS |
| 1.21.1 | REI | 16.0.799: PASS | 16.0.799: PASS | n/a |
| 1.21.1 | EMI | 1.1.24: PASS | 1.1.24: PASS | n/a |
| 1.21.2 | REI | 17.0.807: PASS | 17.0.807: PASS | n/a |
| 1.21.3 | REI | 17.0.807: PASS | 17.0.807: PASS | n/a |
| 1.21.4 | REI | 18.0.815: PASS | 18.0.815: PASS | n/a |
| 1.21.5 | REI | 19.0.809: PASS | 19.0.809: PASS | n/a |
| 1.21.6 | REI | 20.0.811: PASS | 20.0.811: PASS | n/a |
| 1.21.7 | REI | 20.0.811: PASS | 20.0.811: PASS | n/a |
| 1.21.8 | REI | 20.0.811: PASS | 20.0.811: PASS | n/a |
| 1.21.9 | REI | 21.9.813: PASS | 21.9.813: PASS | n/a |
| 1.21.10 | REI | 21.9.813: PASS | 21.9.813: PASS | n/a |
| 1.21.11 | JEI | 27.55.0.122: PASS | 27.55.0.122: PASS | n/a |
| 1.21.11 | REI | 21.11.816: PASS | 21.11.816: PASS | n/a |
| 26.1 | REI | 26.1.819: *not run* | n/a | n/a |
| 26.1.1 | REI | 26.1.819: *not run* | n/a | n/a |
| 26.1.2 | JEI | 29.54.0.123: PASS | 29.54.0.123: PASS | n/a |
| 26.1.2 | REI | 26.1.819: PASS | 26.1.819: PASS | n/a |
| 26.2 | JEI | 30.48.0.244: PASS | 30.48.0.244: PASS | n/a |
| 26.2 | REI | 26.2.820: PASS | 26.2.820: PASS | n/a |
| 26.3 | JEI | 31.25.0.136: PASS | 31.25.0.136: PASS | n/a |
| 26.3 | REI | 26.3.825: PASS | 26.3.825: PASS | n/a |
| 26.4 | JEI | 32.5.0.18: *not run* | 32.5.0.18: PASS | n/a |
| 26.4 | REI | 26.4.827: *not run* | 26.4.827: PASS | n/a |
| 26.4.1 | JEI | 32.5.0.18: PASS | 32.5.0.18: PASS | n/a |
| 26.4.1 | REI | 26.4.827: PASS | 26.4.827: PASS | n/a |

## Evidence

`run-…` is a runner folder on the desktop (`build/acceptance/`). Artifacts are SHA-256 prefixes; the JSON
file has them in full.

### 1.21

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `c90928d0f544`, `b3bbb42d5636` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `0b149d316f87`, `c90928d0f544` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TARGET, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG | `45141d81` | `371500f43e1d` | run-hejxron3, 2026-12-29 09:31 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-MOUSE | `de9c9705` | `dd77357ba5df` | run-zuzns0a6, 2026-12-29 16:06 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `2fa7b9d8` | `95ee683615b6` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `248315a522d0` | run-371sxcxp, 2027-01-01 18:30 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA | `195e56be` | `248315a522d0`, `1f9f7bdf8004` | run-io1wuhht, 2027-01-01 18:54 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-LAN | `195e56be` | `248315a522d0` | run-smgb9q6z, 2027-01-01 19:19 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-QUIT-PING | `4cbc37a1` | `248315a522d0`, `1f9f7bdf8004` | run-kxbi6gt9, 2027-01-01 15:09 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP; NOT_APPLICABLE: AT3-FABRIC-MULTIPLAYER | `195e56be` | `248315a522d0`, `1f9f7bdf8004` | run-io1wuhht, 2027-01-01 18:54 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `248315a522d0`, `1f9f7bdf8004` | run-vzd8m3gn, 2027-01-01 16:30 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `248315a522d0` | run-io1wuhht, 2027-01-01 18:54 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE, RV3-REI | `a30bd4e5` | `371500f43e1d` | run-fpptxs5e, 2026-12-29 09:54 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-EMI | `de9c9705` | `dd77357ba5df` | run-zuzns0a6, 2026-12-29 16:06 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `4bc3fa49f9df`, `e351c5186d20` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `1ee0ffb23b66`, `4bc3fa49f9df` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | — | development launch, laptop, 2027-01-01 19:36 (BL-SA1), 2027-01-01 19:50 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:43, 2027-01-01 18:44. 52 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `248315a522d0`, `6b2c63972951` | run-xfc8ugxc, 2027-01-01 18:45 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-EMI | `ce7564aa` | — | NeoForge viewers emi, 2026-12-29 14:22. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `95fc5eff` | — | NeoForge viewers rei, 2026-12-29 14:26. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `3933db48` | — | NeoForge viewers rei, 2026-12-29 14:40. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `f83bce71` | — | NeoForge viewers rei, 2026-12-29 14:52. development launch: the commit's compiled classes, not the packaged JAR |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `f3da9b1f7ffa`, `5c8d766edf9e` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `f6ff0dfd95b8`, `5c8d766edf9e` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, inventorytabs | `396dccd2` | `34d650ca1882` | packaged Forge game 34d650ca, 2026-12-29 10:53. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | FAIL: settings; PASS: targetinfo | `44048d4c` | `4202899dd701` | packaged Forge game 4202899d, 2026-12-29 11:35. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhanceddebug, inventorysearch, mousetweaks, soundcontrol, unifiedsearch | `aca2e65b` | `7a180836694b` | packaged Forge game 7a180836, 2026-12-29 17:14. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, containeraccess, effecthud, enhancedstats, fastipping, fastquit, foodhud, itemtooltip, keyboardmap, lightoverlay, settings, shulkerpreview, zoom | `4670df07` | `3ed8dba66a03` | installed game, packaged client, 12-30 14:24, 2026-12-30 14:24 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `82e762c38a53` | installed game, packaged client, laptop, 2027-01-01 22:42 (BL-SA1), 2027-01-01 22:43 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:43, 2027-01-01 18:44. 52 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `248315a522d0`, `c757cb2e236a` | run-xfc8ugxc, 2027-01-01 18:45 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `bb28d426c5c8` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `bb28d426c5c8` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `195e56be` | `248315a522d0`, `7d8f1632c551` | run-io1wuhht, 2027-01-01 18:54 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21 (PO), 2026-12-29 |

### 1.21.1

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `6182cc2c50a1`, `bfaef5d2754d` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `e5297570652f`, `6182cc2c50a1` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT1-SETTINGS, AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG | `acf44042` | `ca7c1c2025ed` | run-hgji2coz, 2026-12-29 08:57 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT1-SETTINGS, AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TARGET, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG | `744afc20` | `aa2d3e5c5b00` | run-dhd2549m, 2026-12-29 09:03 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS | `8106a85e` | `aa2d3e5c5b00` | run-wgpoi8kf, 2026-12-29 09:08 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TOOLTIP, ED-DEBUG; FAIL: AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TARGET, AT2-UNIFIED-SEARCH | `8106a85e` | `aa2d3e5c5b00` | run-mjes23d6, 2026-12-29 09:09 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TABS, AT2-UNIFIED-SEARCH; FAIL: AT2-TARGET | `7e41d84b` | `696e32348e88` | run-ey8s4910, 2026-12-29 09:20 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT2-TARGET | `bed38662` | `696e32348e88` | run-v2st1xm5, 2026-12-29 09:31 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TARGET | `060bd8ad` | `696e32348e88` | run-3mgnh87w, 2026-12-29 09:35 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-MOUSE | `de9c9705` | `a8472750b4e9` | run-jvai_l93, 2026-12-29 16:11 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `c11a1db5` | `3804a0c7bbc6`, `6182cc2c50a1` | run-nj4b8e1x, 2026-12-30 15:25 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `2fa7b9d8` | `e1e9c7e52c07` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `b5795637ba6a` | run-1l60af2h, 2027-01-01 18:23 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-NO-COMPANION, AT3-FABRIC-VANILLA, TI-PLAYERLIST-TCP; FAIL: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-TCP, CA-TCP | `c11a1db5` | `3804a0c7bbc6`, `6182cc2c50a1` | run-nj4b8e1x, 2026-12-30 15:25 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-TCP, CA-TCP; FAIL: AT3-FABRIC-MULTIPLAYER | `334615d8` | `3804a0c7bbc6`, `6182cc2c50a1` | run-7rjo4co_, 2026-12-30 15:34 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-QUIT-PING | `4cbc37a1` | `b5795637ba6a`, `9e5224ce4d2c` | run-qite6npw, 2027-01-01 15:00 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `c11a1db5` | `3804a0c7bbc6` | run-nj4b8e1x, 2026-12-30 15:25 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `b5795637ba6a`, `9e5224ce4d2c` | run-ay63gh40, 2027-01-01 16:25 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI, RV3-JEI-REI, RV3-JEI-REPLACED, RV3-NONE, RV3-REI | `81c8365f` | `bbff2f2557bf` | run-rymmkj33, 2026-12-29 09:44 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI, RV3-NONE, RV3-REI, RV4-EMI | `4c4829be` | `36c8388a0b42` | run-gg29fza8, 2026-12-29 13:18 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.1 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `238af906a40c`, `30445f7e659e` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `c144570d6ae7`, `238af906a40c` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: unifiedsearch, inventorysearch | `21e1339d` | — | NeoForge reload listener fix, 2026-12-29. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: soundcontrol, enhancedstats | `21061c2a` | — | NeoForge Sound Control reruns, 2026-12-29 14:55. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, chatheads, containeraccess, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, inventorytabs, itemtooltip, keyboardmap, lightoverlay, mousetweaks, settings, settingsrestart, shulkerpreview, soundcontrol, targetinfo, unifiedsearch, zoom | `aca2e65b` | `150cf9f166ac` | packaged NeoForge game 150cf9f1, 2026-12-29 17:07. commit the JAR was built from, by the reflog of its checkout |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `13ea4985ed22` | installed game, packaged client, laptop, 2027-01-01 21:50 (BL-SA1), 2027-01-01 22:11 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:40, 2027-01-01 18:44. 52 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-NEOFORGE-TCP | `c11a1db5` | — | run-nj4b8e1x, 2026-12-30 15:25 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-EMI | `f5acb3f4` | — | NeoForge viewers emi, 2026-12-29 13:40. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-EMI | `2397eb2a` | — | NeoForge viewers emi, 2026-12-29 13:40. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `f5acb3f4` | — | NeoForge viewers rei, 2026-12-29 13:44. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `2397eb2a` | — | NeoForge viewers rei, 2026-12-29 13:44. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `f5acb3f4` | — | NeoForge viewers jei, 2026-12-29 13:47. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `2397eb2a` | — | NeoForge viewers jei, 2026-12-29 13:47. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE | `2397eb2a` | — | NeoForge viewers none, 2026-12-29 13:55. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `3198aea8` | — | NeoForge viewers rei, 2026-12-29 14:02. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `d85bdcd0` | — | NeoForge viewers rei, 2026-12-29 14:02. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-EMI | `3198aea8` | — | NeoForge viewers emi, 2026-12-29 14:15. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-EMI | `d6df260f` | — | NeoForge viewers emi, 2026-12-29 14:15. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `3198aea8` | — | NeoForge viewers rei, 2026-12-29 14:15. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `38d0b313` | — | NeoForge viewers rei, 2026-12-29 14:22. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `21e1339d` | — | NeoForge viewers rei, 2026-12-29 14:25. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `3933db48` | — | NeoForge viewers rei, 2026-12-29 14:37. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-EMI, RV4-REI | `c979589e` | `216a3eb5cbb1` | packaged NeoForge game 216a3eb5, 2026-12-29 16:28. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `19469c2ff38c`, `06054d7f0a04` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `f30a78fb6641`, `06054d7f0a04` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, inventorytabs, targetinfo | `c9951c31` | `a8a76888cc13` | packaged Forge game a8a76888, 2026-12-29 10:45. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: settings | `2397eb2a` | `f30a78fb6641` | packaged Forge game f30a78fb, 2026-12-29 13:58. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, itemtooltip, keyboardmap, lightoverlay, soundcontrol, unifiedsearch; FAIL: containeraccess, mousetweaks, shulkerpreview, zoom | `21061c2a` | `d5246b536007` | packaged Forge game d5246b53, 2026-12-29 15:56. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: settings | `aca2e65b` | `d5246b536007` | packaged Forge game d5246b53, 2026-12-29 16:02. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: containeraccess, mousetweaks, shulkerpreview | `f21efe9f` | `c6d90298368d` | packaged Forge game c6d90298, 2026-12-29 16:04. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: zoom | `aca2e65b` | `c6d90298368d` | packaged Forge game c6d90298, 2026-12-29 16:05. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `0323cb7b567c` | installed game, packaged client, laptop, 2027-01-01 22:38 (BL-SA1), 2027-01-01 22:43 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:41, 2027-01-01 18:44. 52 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FORGE-TCP | `c11a1db5` | — | run-nj4b8e1x, 2026-12-30 15:25 |
| forge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `2397eb2a` | `f30a78fb6641` | packaged Forge game f30a78fb, 2026-12-29 13:53. commit the JAR was built from, by the reflog of its checkout |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `6c3e19b3e44f` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `6c3e19b3e44f` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| paper | DEDICATED_TCP_VERIFIED | FAIL: AT3-PAPER-TCP | `c11a1db5` | `3804a0c7bbc6`, `6c3e19b3e44f` | run-nj4b8e1x, 2026-12-30 15:25 |
| paper | DEDICATED_TCP_VERIFIED | FAIL: AT3-PAPER-TCP | `5d6df2ab` | `3804a0c7bbc6`, `8ca5735a5442` | run-d09sf0mo, 2026-12-30 15:40 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `3bbe3c58` | `3804a0c7bbc6`, `8ca5735a5442` | run-y8us9maf, 2026-12-30 15:54 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21.1 (PO), 2026-12-29 |

### 1.21.2

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `8bd57ef3f682`, `c2a2d15a0332` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG; FAIL: AT2-TARGET | `3b5b538c` | `eb7c7a9fa113` | run-ylcezjql, 2026-12-29 09:21 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TARGET | `6b8f87d2` | `eb7c7a9fa113` | run-jybvbm21, 2026-12-29 09:50 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `748e398d` | `f25f5019fa1e` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: SA2-FABRIC, SA3-STORAGE; FAIL: AT2-TABS | `6a4138a0` | `1e2b2143bc62` | run-2vwekrjj, 2027-01-01 18:19 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `1e2b2143bc62` | run-av8cwzc9, 2027-01-01 19:15 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `1e2b2143bc62`, `b77734110009` | run-6kq200qz, 2027-01-01 19:25 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `1e2b2143bc62`, `b77734110009` | run-6kq200qz, 2027-01-01 19:25 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `1e2b2143bc62`, `b77734110009` | run-1llqqy8a, 2027-01-01 16:19 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `1e2b2143bc62` | run-6kq200qz, 2027-01-01 19:25 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-REI | `d82c7ffc` | `eb7c7a9fa113` | run-0n0ep597, 2026-12-29 09:57 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.2 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `74ceb1007d14`, `0156b44fdc47` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `e3021618bf0e` | installed game, packaged client, laptop, 2027-01-01 19:28 (BL-SA1), 2027-01-01 19:50 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:39, 2027-01-01 18:44. 52 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `1e2b2143bc62`, `b100d6e28c55` | run-gz91guu9, 2027-01-01 19:21 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `057645df686b` | packaged NeoForge game 057645df, 2026-12-29 15:46. commit the JAR was built from, by the reflog of its checkout |

### 1.21.3

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `13aae2d0b602`, `c9c2f554a41a` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT1-SETTINGS, AT2-CHAT, AT2-TABS, AT2-TARGET, ED-DEBUG | `95a109b4` | — | run-qqu4sf4m, 2026-12-29 08:28 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT1-SETTINGS | `81c8e753` | — | run-82lrp1u1, 2026-12-29 08:31 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-CHAT, AT2-TOOLTIP, AT2-UNIFIED-SEARCH; FAIL: AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TARGET, ED-DEBUG | `8b06df7e` | `00d2c3d345ca` | run-d57ujvbg, 2026-12-29 08:41 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT2-TARGET | `99153ecb` | `0478d0e6629e` | run-a8uvlb1v, 2026-12-29 08:52 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TARGET | `4e19e093` | `7c343ea9401e` | run-gx8davf1, 2026-12-29 09:35 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-INVENTORY-SEARCH, AT2-TABS, ED-DEBUG | `acdf6b4e` | `332365397ea4` | run-o3aajdt0, 2026-12-29 13:31 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `748e398d` | `fe32dd3784e5` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `c86d9d7058b8` | run-a2cf7fqk, 2027-01-01 18:14 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `c86d9d7058b8`, `b9575b4dc90c` | run-6_ep1up5, 2027-01-01 19:50 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `c86d9d7058b8`, `b9575b4dc90c` | run-6_ep1up5, 2027-01-01 19:50 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `c86d9d7058b8`, `b9575b4dc90c` | run-1uuc15x5, 2027-01-01 16:10 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `c86d9d7058b8` | run-6_ep1up5, 2027-01-01 19:50 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | BLOCKED: RV3-REI | `4e19e093` | — | run-gx8davf1, 2026-12-29 09:35 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV3-REI | `20dd4d1f` | `7c343ea9401e` | run-tr9q1un1, 2026-12-29 09:45 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-REI | `acdf6b4e` | `332365397ea4` | run-o3aajdt0, 2026-12-29 13:31 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.3 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `7b193b612ab3`, `f25df6a600ce` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `2f69a1f14a04` | installed game, packaged client, laptop, 2027-01-01 19:23 (BL-SA1), 2027-01-01 19:50 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: targetinfo, mousetweaks, inventorysearch, unifiedsearch, soundcontrol, chatheads, shulkerpreview, lightoverlay, containeraccess, enhanceddebug, keyboardmap, foodhud, effecthud, armorhud, zoom; FAIL: itemtooltip | `7dec5258` | `2f69a1f14a04` | installed game, packaged client, laptop, 2027-01-01, suite not finished; itemtooltip: wrong expectation in the test, 2027-01-01 23:00 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:37, 2027-01-01 18:44. 52 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `c86d9d7058b8`, `714848071697` | run-dncanl4n, 2027-01-01 19:42 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `e23740d809c7` | packaged NeoForge game e23740d8, 2026-12-29 15:40. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `ab65834f7580`, `a501a087fba3` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, inventorytabs | `9ff237f5` | `c18c44df12a9` | packaged Forge game c18c44df, 2026-12-29 10:59. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: settings | `acdf6b4e` | `d57f201b07cf` | packaged Forge game d57f201b, 2026-12-29 13:47. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, containeraccess, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, itemtooltip, keyboardmap, lightoverlay, mousetweaks, shulkerpreview, soundcontrol, targetinfo, unifiedsearch, zoom | `334615d8` | `ce7d34706102` | installed game, packaged client, 12-30 15:33, 2026-12-30 15:33 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `d33904e70e87` | installed game, packaged client, laptop, 2027-01-01 22:32 (BL-SA1), 2027-01-01 22:43 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:38, 2027-01-01 18:44. 52 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `c86d9d7058b8`, `418cbbe8c0f7` | run-dncanl4n, 2027-01-01 19:42 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `a1cafa09659f` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `195e56be` | `c86d9d7058b8`, `e62cb50271d4` | run-6_ep1up5, 2027-01-01 19:50 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21.3 (PO), 2026-12-29 |

### 1.21.4

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `5f98140b2fe2`, `193c2ff04438` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `92608480db85`, `5f98140b2fe2` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT1-SETTINGS | `63381645` | — | run-0xgx04sx, 2026-12-29 08:33 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-CHAT, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG; FAIL: AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TARGET | `84ffe97c` | `c9d6bab48676` | run-4c3774fw, 2026-12-29 08:36 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-INVENTORY-SEARCH, AT2-TABS; FAIL: AT2-TARGET | `442d90b9` | `b05d949ea485` | run-s422r4_r, 2026-12-29 08:58 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT2-TARGET | `ed3a960c` | `b9aa80b8d590` | run-8sw9oxx1, 2026-12-29 09:09 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TARGET | `fcfedb5e` | `b9aa80b8d590` | run-x7x7nvkr, 2026-12-29 09:20 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS | `2397eb2a` | `92608480db85` | run-updxn5qi, 2026-12-29 13:40 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `c84c39fb` | `8467220eba0b`, `5f98140b2fe2` | run-fk027v91, 2026-12-30 13:28 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | BLOCKED: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST | `17038b5d` | — | run-c11_9qco, 2026-12-30 13:43 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `d736c84b` | `7d8763a88542`, `5f98140b2fe2` | run-cb42f75o, 2026-12-30 13:55 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `1fbf4604320e` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `688dfe190ad1` | run-ruhgyaln, 2027-01-01 18:07 |
| fabric | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `c84c39fb` | — | run-fk027v91, 2026-12-30 13:28 |
| fabric | DEDICATED_TCP_VERIFIED | FAIL: AT3-FABRIC-NO-COMPANION; BLOCKED: AT3-FABRIC-VANILLA | `17038b5d` | `8467220eba0b` | run-c11_9qco, 2026-12-30 13:43 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, CA-TCP, TI-PLAYERLIST-TCP; FAIL: AT3-FABRIC-TCP, AT3-FABRIC-VANILLA | `d736c84b` | `7d8763a88542`, `5f98140b2fe2` | run-cb42f75o, 2026-12-30 13:55 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-TCP, AT3-FABRIC-VANILLA | `0903c3eb` | `7d8763a88542`, `5f98140b2fe2` | run-kkx90nh6, 2026-12-30 14:12 |
| fabric | TRANSACTION_QUALIFIED | BLOCKED: SA3-TCP, SA34-VANILLA | `c84c39fb` | — | run-fk027v91, 2026-12-30 13:28 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `d736c84b` | `7d8763a88542` | run-cb42f75o, 2026-12-30 13:55 |
| fabric | TRANSACTION_QUALIFIED | FAIL: SA3-TCP | `ed6d8465` | `1fbf4604320e`, `ca4f8cf775b7` | run-sq2d4ghu, 2027-01-01 15:57 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `688dfe190ad1`, `ca4f8cf775b7` | run-bf2tnkm8, 2027-01-01 16:05 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-REI | `b134fc1f` | `b9aa80b8d590` | run-sd9ba08_, 2026-12-29 09:45 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.4 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `af8d875aa751`, `cdbcf77ec61c` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `2f96fe0d72dc`, `af8d875aa751` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, chatheads, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, inventorytabs, itemtooltip, keyboardmap, mousetweaks, settings, settingsrestart, shulkerpreview, soundcontrol, unifiedsearch, zoom | `17038b5d` | `af70a8672106` | installed game, packaged client, 12-30 13:43, 2026-12-30 13:43 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: targetinfo | `c84c39fb` | — | installed game, targetinfo 13:38, 2026-12-30 13:56. JAR built at this commit and replaced later by one from 17038b5d, which changed tests only; its hash was not kept |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: containeraccess, lightoverlay | `0903c3eb` | `57cff98d256e` | installed game, packaged client, 12-30 14:13, 2026-12-30 14:13 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `303efc22807d` | installed game, packaged client, laptop, 2027-01-01 21:44 (BL-SA1), 2027-01-01 22:11 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:34, 2027-01-01 18:44. 52 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-NEOFORGE-TCP | `d736c84b` | — | run-cb42f75o, 2026-12-30 13:55 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `af70a8672106` | packaged NeoForge game af70a867, 2026-12-29 15:35. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `fdd2631c8a18`, `c4771c11f40f` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `581ba40ed9aa`, `c4771c11f40f` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads | `602c13c5` | `ed8e5de907fe` | packaged Forge game ed8e5de9, 2026-12-29 10:29. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs, targetinfo | `62f83093` | `ed8e5de907fe` | packaged Forge game ed8e5de9, 2026-12-29 10:40. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, containeraccess, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, itemtooltip, keyboardmap, lightoverlay, mousetweaks, settings, shulkerpreview, soundcontrol, unifiedsearch, zoom | `1961b0a7` | `6f87dcd2f56b` | packaged Forge game 6f87dcd2, 2026-12-29 17:09. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `d48c590f30fd` | installed game, packaged client, laptop, 2027-01-01 22:26 (BL-SA1), 2027-01-01 22:43 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:35, 2027-01-01 18:44. 52 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FORGE-TCP | `d736c84b` | — | run-cb42f75o, 2026-12-30 13:55 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `019d2c91bee6` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `019d2c91bee6` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| paper | DEDICATED_TCP_VERIFIED | FAIL: AT3-PAPER-TCP | `c84c39fb` | `8467220eba0b`, `019d2c91bee6` | run-fk027v91, 2026-12-30 13:28 |
| paper | DEDICATED_TCP_VERIFIED | FAIL: AT3-PAPER-TCP | `17038b5d` | `8467220eba0b`, `019d2c91bee6` | run-c11_9qco, 2026-12-30 13:43 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `d736c84b` | `7d8763a88542`, `019d2c91bee6` | run-cb42f75o, 2026-12-30 13:55 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21.4 (PO), 2026-12-29 |

### 1.21.5

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `0fd64b55690e`, `7070841c92a5` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT2-TABS | `23ee8fd9` | `b2fd05f471fc` | run-qspgx0fw, 2026-12-28 17:14 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS | `63381645` | `090b4dc83519` | run-vc7ppve4, 2026-12-29 08:18 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-INVENTORY-SEARCH, AT2-TARGET, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG | `0e61d05a` | `84eed9f801e8` | run-3k893za5, 2026-12-29 09:54 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `35d9f5cae5b4` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `f38868ab456e` | run-a6t7mzlb, 2027-01-01 18:01 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `f38868ab456e`, `e9443c0e8570` | run-3hpyhj8o, 2027-01-01 20:24 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `f38868ab456e`, `e9443c0e8570` | run-3hpyhj8o, 2027-01-01 20:24 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `ed6d8465` | `0bde2f33e067`, `e9443c0e8570` | run-9jy_p5_3, 2027-01-01 15:49 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `f38868ab456e` | run-3hpyhj8o, 2027-01-01 20:24 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-REI | `0e61d05a` | `84eed9f801e8` | run-3k893za5, 2026-12-29 09:54 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.5 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `bcf9b35488e2`, `0f9f6ad07e81` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: targetinfo, inventorytabs, inventorysearch, unifiedsearch, soundcontrol, chatheads, shulkerpreview, lightoverlay, containeraccess, enhanceddebug, keyboardmap, foodhud, effecthud, armorhud, itemtooltip, zoom, enhancedstats, fastquit, settings, settingsrestart; FAIL: mousetweaks, fastipping | `21061c2a` | — | NeoForge lane-r42, 2026-12-29 14:38. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: soundcontrol | `21061c2a` | — | NeoForge Sound Control reruns, 2026-12-29 14:55. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: mousetweaks | `5b08c8ba` | — | NeoForge 1.21.5 Mouse Tweaks rerun, 2026-12-29 14:56. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: fastipping | `c22c5c62` | `8979623736a6` | packaged NeoForge game 89796237, 2026-12-29 15:27. commit the JAR was built from, by the reflog of its checkout |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `db8d194ce172` | installed game, packaged client, laptop, 2027-01-01 21:39 (BL-SA1), 2027-01-01 22:11 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:33, 2027-01-01 18:44. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `f38868ab456e`, `ed8aae9992c8` | run-f0k6m1df, 2027-01-01 20:15 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `8979623736a6` | packaged NeoForge game 89796237, 2026-12-29 15:29. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `3a8ad3f5c46b`, `fd4e492fbd48` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, enhancedstats, foodhud | `2e02f7a6` | `64d0af586b32` | packaged Forge game 64d0af58, 2026-12-28 16:06. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhanceddebug | `2e02f7a6` | `502c0582b321` | packaged Forge game 502c0582, 2026-12-28 16:10. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: itemtooltip | `c870677b` | `502c0582b321` | packaged Forge game 502c0582, 2026-12-28 16:19. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: containeraccess, inventorysearch, mousetweaks | `7e8bafba` | `502c0582b321` | packaged Forge game 502c0582, 2026-12-28 16:48. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: targetinfo | `d6df260f` | `3a8ad3f5c46b` | packaged Forge game 3a8ad3f5, 2026-12-29 13:59. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, effecthud, fastipping, fastquit, inventorytabs, keyboardmap, lightoverlay, shulkerpreview, unifiedsearch, zoom; FAIL: soundcontrol | `ce7564aa` | `3a8ad3f5c46b` | packaged Forge game 3a8ad3f5, 2026-12-29 14:32. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhancedstats | `087f7a15` | `b351b79d5798` | packaged Forge game b351b79d, 2026-12-29 14:38. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: settings, soundcontrol | `21061c2a` | `b351b79d5798` | packaged Forge game b351b79d, 2026-12-29 15:34. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `7a16fcee97c2` | installed game, packaged client, laptop, 2027-01-01 22:21 (BL-SA1), 2027-01-01 22:43 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:33, 2027-01-01 18:44. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `f38868ab456e`, `59beed2f4cc7` | run-f0k6m1df, 2027-01-01 20:15 |

### 1.21.6

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `4ea50dab1d5a`, `e47277a157aa` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS | `63381645` | `b9ee946036c6` | run-hll6hwe7, 2026-12-29 08:18 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TARGET, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG | `0e61d05a` | `9fdff48b58b0` | run-vzqzol1l, 2026-12-29 09:54 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `1f7641ba2532` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `9816fe48f22d` | run-69_spa3m, 2027-01-01 17:56 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `9816fe48f22d`, `1d7d4d0e963c` | run-8d8cr_sa, 2027-01-01 20:44 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `9816fe48f22d`, `1d7d4d0e963c` | run-8d8cr_sa, 2027-01-01 20:44 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `ed6d8465` | `1f7641ba2532`, `1d7d4d0e963c` | run-jh1bduty, 2027-01-01 15:40 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `9816fe48f22d` | run-8d8cr_sa, 2027-01-01 20:44 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-REI | `0e61d05a` | `9fdff48b58b0` | run-vzqzol1l, 2026-12-29 09:54 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.6 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `99c4df9ff15f`, `d7829621f939` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, chatheads, containeraccess, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, inventorytabs, itemtooltip, keyboardmap, lightoverlay, mousetweaks, settings, settingsrestart, shulkerpreview, soundcontrol, targetinfo, unifiedsearch, zoom | `a2d5f8f2` | `9d6789ed2123` | packaged NeoForge game 9d6789ed, 2026-12-29 16:24. commit the JAR was built from, by the reflog of its checkout |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `b31e10b13429` | installed game, packaged client, laptop, 2027-01-01 21:33 (BL-SA1), 2027-01-01 22:11 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:30, 2027-01-01 18:44. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `9816fe48f22d`, `49769bb8cbf6` | run-wjdwbsqh, 2027-01-01 20:36 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `9d6789ed2123` | packaged NeoForge game 9d6789ed, 2026-12-29 15:24. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `c3d9b7018213`, `4298d0ff2375` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, enhanceddebug, enhancedstats, foodhud, inventorytabs, targetinfo | `80a52473` | `1bfc9fb36bb9` | packaged Forge game 1bfc9fb3, 2026-12-28 15:53. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, containeraccess, effecthud, fastipping, fastquit, inventorysearch, itemtooltip, keyboardmap, lightoverlay, mousetweaks, shulkerpreview, soundcontrol, unifiedsearch, zoom | `ce7564aa` | `c3d9b7018213` | packaged Forge game c3d9b701, 2026-12-29 15:33. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: settings | `a2d5f8f2` | `c3d9b7018213` | packaged Forge game c3d9b701, 2026-12-29 15:37. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `ffd37bc6142f` | installed game, packaged client, laptop, 2027-01-01 22:16 (BL-SA1), 2027-01-01 22:43 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:31, 2027-01-01 18:44. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `9816fe48f22d`, `cff5196ad7fe` | run-wjdwbsqh, 2027-01-01 20:36 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `064d7eb798ec` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `195e56be` | `9816fe48f22d`, `04b5e7f57866` | run-8d8cr_sa, 2027-01-01 20:44 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21.6 (PO), 2026-12-29 |

### 1.21.7

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `5bba01dabf5f`, `f54be0b7c799` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-TABS | `a9b2db82` | `8510d8490446` | run-gummybkx, 2026-12-29 09:32 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-CHAT, AT2-INVENTORY-SEARCH, AT2-TARGET, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, ED-DEBUG | `0e61d05a` | `c79c94cec81b` | run-lc8wtima, 2026-12-29 10:20 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `9ac219020c43` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `312203c05812` | run-yi_4l5rf, 2027-01-01 17:50 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `312203c05812`, `2af6c1f431f1` | run-rq2opgmi, 2027-01-01 21:12 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `312203c05812`, `2af6c1f431f1` | run-rq2opgmi, 2027-01-01 21:12 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `ed6d8465` | `5205f53982b8`, `2af6c1f431f1` | run-g6gfzi1t, 2027-01-01 15:31 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `312203c05812` | run-rq2opgmi, 2027-01-01 21:12 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE, RV3-REI | `a9b2db82` | `8510d8490446` | run-gummybkx, 2026-12-29 09:32 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.7 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `e6ec03ba730f`, `6a9b1c82cf70` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: targetinfo, inventorytabs, mousetweaks, inventorysearch, unifiedsearch, chatheads, shulkerpreview, lightoverlay, containeraccess, enhanceddebug, keyboardmap, soundcontrol, foodhud, effecthud, armorhud, itemtooltip, zoom, fastquit, settings, settingsrestart; FAIL: enhancedstats, fastipping | `ce7564aa` | — | NeoForge lane-q2, 2026-12-29 14:29. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhancedstats | `c979589e` | — | NeoForge statistics reruns, 2026-12-29 15:03. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhancedstats, fastipping | `c22c5c62` | `e3ab88e2df74` | packaged NeoForge game e3ab88e2, 2026-12-29 15:30. commit the JAR was built from, by the reflog of its checkout |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `0079e62c57b9` | installed game, packaged client, laptop, 2027-01-01 21:27 (BL-SA1), 2027-01-01 21:27 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:28, 2027-01-01 18:44. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `312203c05812`, `1bcb7fb443c2` | run-8za9jaxm, 2027-01-01 21:04 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `e3ab88e2df74` | packaged NeoForge game e3ab88e2, 2026-12-29 15:17. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `5bd996022d3f`, `63c9b30fff10` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, containeraccess, effecthud, enhanceddebug, foodhud, inventorysearch, inventorytabs, keyboardmap, lightoverlay, mousetweaks, shulkerpreview, soundcontrol, targetinfo, unifiedsearch | `2518c764` | `bbb4135e0017` | packaged Forge game bbb4135e, 2026-12-29 13:50. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, fastipping, fastquit, itemtooltip, settings, zoom; FAIL: enhancedstats | `1dc53720` | `5bd996022d3f` | packaged Forge game 5bd99602, 2026-12-29 14:29. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhancedstats | `21061c2a` | `b49d5c57a889` | packaged Forge game b49d5c57, 2026-12-29 14:57. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `722c112222a6` | installed game, packaged client, laptop, 2027-01-01 22:11 (BL-SA1), 2027-01-01 22:11 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:29, 2027-01-01 18:44. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `312203c05812`, `71b47f897818` | run-8za9jaxm, 2027-01-01 21:04 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `f3b84121750c` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `195e56be` | `312203c05812`, `cb7d80ac1d86` | run-rq2opgmi, 2027-01-01 21:12 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21.7 (PO), 2026-12-29 |

### 1.21.8

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `0e87f701ffbc`, `07cf95f2a8a0` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `62bc0f2504d8`, `0e87f701ffbc` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT1-SOUND, AT2-ARMOR, AT2-CHAT, AT2-CONFIG-CORRUPT, AT2-EFFECT, AT2-FAST-PING, AT2-FASTQUIT, AT2-FOOD, AT2-INVENTORY-SEARCH, AT2-KEYBOARD, AT2-MODMENU, AT2-MODMENU-PACKAGED, AT2-MOUSE, AT2-SHULKER, AT2-SOUND-RESTART, AT2-TARGET, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, AT2-ZOOM, CH2-CONTROL, ED-DEBUG, IS1-SORT, SA2-FABRIC, SA3-STORAGE; FAIL: AT2-CONFIG, AT2-CONFIG-NEWER, AT2-SETTINGS, AT2-STATS, AT2-TABS, CA-ACCESS, CH2-COEXIST, LO-OVERLAY; BLOCKED: SA33-IPN | `9fbfa715` | `9f80cd5ca1d2` | run-ygzre501, 2026-12-28 14:54 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-CONFIG, AT2-CONFIG-NEWER, AT2-SETTINGS, AT2-STATS, CA-ACCESS, CH2-COEXIST, LO-OVERLAY; FAIL: AT2-TABS | `1818217b` | `d513b469806e` | run-rk4q5p93, 2026-12-28 15:24 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS | `d83c11e6` | `d513b469806e` | run-jumxcs1i, 2026-12-28 15:36 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `1dd1bb12` | `90e61c78299a`, `0e87f701ffbc` | run-eiu9g56q, 2026-12-30 15:11 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `32a3b3e79f4d` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `b8cd026d19a4` | run-o3phesmk, 2027-01-01 17:45 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `1dd1bb12` | `90e61c78299a`, `0e87f701ffbc` | run-eiu9g56q, 2026-12-30 15:11 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `1dd1bb12` | `90e61c78299a` | run-eiu9g56q, 2026-12-30 15:11 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `ed6d8465` | `32a3b3e79f4d`, `cc4a0d5c14a6` | run-djh9vzvt, 2027-01-01 15:21 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE; BLOCKED: RV3-JEI, RV3-JEI-REI, RV3-JEI-REPLACED, RV3-REI | `9fbfa715` | `9f80cd5ca1d2` | run-ygzre501, 2026-12-28 14:54 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE, RV3-REI | `a9b2db82` | `d916b38d2a7b` | run-pber0qh2, 2026-12-29 09:45 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.8 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `6e4e82006943`, `aa96f5d25018` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `afde8c534901`, `6e4e82006943` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, chatheads, containeraccess, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, inventorytabs, itemtooltip, keyboardmap, lightoverlay, mousetweaks, settings, settingsrestart, shulkerpreview, soundcontrol, targetinfo, unifiedsearch, zoom | `1172e683` | `fe8a2dc3ef12` | packaged NeoForge game fe8a2dc3, 2026-12-29 16:43. commit the JAR was built from, by the reflog of its checkout |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `6e2d5c158420` | installed game, packaged client, laptop, 2027-01-01 21:21 (BL-SA1), 2027-01-01 21:27 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:25, 2027-01-01 18:44. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-NEOFORGE-TCP | `1dd1bb12` | — | run-eiu9g56q, 2026-12-30 15:11 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `fe8a2dc3ef12` | packaged NeoForge game fe8a2dc3, 2026-12-29 15:10. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `7a27b38cdfb5`, `24b6a6c67892` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `c281ac55427c`, `24b6a6c67892` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: lightoverlay, targetinfo, zoom | `d1126d7d` | `a6da4fb90c56` | packaged Forge game a6da4fb9, 2026-12-28 14:29. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: foodhud, keyboardmap | `d1126d7d` | `c79162a0d99f` | packaged Forge game c79162a0, 2026-12-28 14:33. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: itemtooltip, soundcontrol | `16bd9395` | `5d279350fe41` | packaged Forge game 5d279350, 2026-12-28 14:50. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhanceddebug, shulkerpreview | `998dc86f` | `5d279350fe41` | packaged Forge game 5d279350, 2026-12-28 14:54. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, inventorytabs | `9fbfa715` | `5d279350fe41` | packaged Forge game 5d279350, 2026-12-28 14:59. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: effecthud, fastquit, unifiedsearch | `c031657c` | `5d279350fe41` | packaged Forge game 5d279350, 2026-12-28 15:11. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, fastipping | `1818217b` | `5d279350fe41` | packaged Forge game 5d279350, 2026-12-28 15:15. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: containeraccess, enhancedstats, inventorysearch, mousetweaks | `1818217b` | `e457773ad1bd` | packaged Forge game e457773a, 2026-12-28 15:34. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: settings | `ce7564aa` | `7a27b38cdfb5` | packaged Forge game 7a27b38c, 2026-12-29 15:48. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `23a34dd84ba2` | installed game, packaged client, laptop, 2027-01-01 22:05 (BL-SA1), 2027-01-01 22:11 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `195e56be` | — | server game tests, laptop, 2027-01-01 18:27, 2027-01-01 18:44. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FORGE-TCP | `1dd1bb12` | — | run-eiu9g56q, 2026-12-30 15:11 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `18e0fac5479a` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `18e0fac5479a` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `1dd1bb12` | `90e61c78299a`, `18e0fac5479a` | run-eiu9g56q, 2026-12-30 15:11 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21.8 (PO), 2026-12-29 |

### 1.21.9

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `21955035fcdf`, `0ec5f2b5fbac` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-CHAT, AT2-FASTQUIT, AT2-FOOD, AT2-INVENTORY-SEARCH, AT2-KEYBOARD, AT2-SHULKER, AT2-TARGET, AT3-INTEGRATED-HOST, LO-OVERLAY; FAIL: ED-DEBUG | `0b0e1ea5` | `2a0e117d0a9c` | run-1nqj8iap, 2026-12-28 10:36 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SOUND, AT2-ARMOR, AT2-CONFIG, AT2-CONFIG-CORRUPT, AT2-CONFIG-NEWER, AT2-EFFECT, AT2-FAST-PING, AT2-MODMENU, AT2-MODMENU-PACKAGED, AT2-MOUSE, AT2-SETTINGS, AT2-SOUND-RESTART, AT2-STATS, AT2-TABS, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, AT2-ZOOM, CA-ACCESS, CH2-COEXIST, CH2-CONTROL, ED-DEBUG, IS1-SORT, LO-OVERLAY, SA2-FABRIC, SA3-STORAGE, SA33-IPN | `b0569ebd` | `2a0e117d0a9c` | run-46em3kle, 2026-12-28 11:03 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-VANILLA, AT3-LAN | `604e953c` | `2a0e117d0a9c`, `eb9010e8e27c` | run-phyb4hno, 2026-12-28 11:23 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `7e783320aca4` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `0c33d0559c0b` | run-8_bqpi4_, 2027-01-01 17:41 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `0c33d0559c0b`, `2d868183606f` | run-jdfdrxxh, 2027-01-01 21:43 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `0c33d0559c0b`, `2d868183606f` | run-jdfdrxxh, 2027-01-01 21:43 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `ed6d8465` | `9c87e6044a2f`, `2d868183606f` | run-t9vbclg7, 2027-01-01 15:08 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `0c33d0559c0b` | run-jdfdrxxh, 2027-01-01 21:43 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-REI | `0b0e1ea5` | `2a0e117d0a9c` | run-1nqj8iap, 2026-12-28 10:36 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE | `b0569ebd` | `2a0e117d0a9c` | run-46em3kle, 2026-12-28 11:03 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.9 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `d814a418de21`, `dbe833d09ee4` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: targetinfo, inventorytabs, mousetweaks, inventorysearch, unifiedsearch, chatheads, shulkerpreview, lightoverlay, containeraccess, enhanceddebug, keyboardmap, soundcontrol, foodhud, effecthud, armorhud, itemtooltip, zoom, fastquit, fastipping, settings, settingsrestart; FAIL: enhancedstats | `ce7564aa` | — | NeoForge lane-p2, 2026-12-29 14:41. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhancedstats | `c979589e` | — | NeoForge statistics reruns, 2026-12-29 15:03. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: fastipping | `c22c5c62` | `b3da462e8d59` | packaged NeoForge game b3da462e, 2026-12-29 15:24. commit the JAR was built from, by the reflog of its checkout |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `8ae63d6efe2c` | installed game, packaged client, laptop, 2027-01-01 21:13 (BL-SA1), 2027-01-01 21:27 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:22, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `0c33d0559c0b`, `4834d0d87e13` | run-r38a6w23, 2027-01-01 21:31 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `b3da462e8d59` | packaged NeoForge game b3da462e, 2026-12-29 15:04. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `2d8bfd34da43`, `973655f28f82` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: lightoverlay | `6b1c9ad0` | `e6aa0679e941` | packaged Forge game e6aa0679, 2026-12-28 17:12. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, inventorysearch, inventorytabs, lightoverlay, mousetweaks, shulkerpreview, targetinfo, unifiedsearch | `2518c764` | `c3066e9fd34a` | packaged Forge game c3066e9f, 2026-12-29 13:50. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, containeraccess, effecthud, enhanceddebug, fastquit, foodhud, itemtooltip, keyboardmap, settings, soundcontrol, zoom; FAIL: enhancedstats, fastipping | `1dc53720` | `023310803d68` | packaged Forge game 02331080, 2026-12-29 14:41. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhancedstats | `21061c2a` | `269d0e612b7c` | packaged Forge game 269d0e61, 2026-12-29 14:53. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: fastipping | `c979589e` | `269d0e612b7c` | packaged Forge game 269d0e61, 2026-12-29 14:59. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `7bde3c0c5888` | installed game, packaged client, laptop, 2027-01-01 22:00 (BL-SA1), 2027-01-01 22:11 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:23, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `0c33d0559c0b`, `83e0ff3b79a8` | run-r38a6w23, 2027-01-01 21:31 |

### 1.21.10

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `d683231bac8e`, `91b17d9872c3` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-CHAT; FAIL: AT2-FOOD, AT2-TARGET | `0f0b9fca` | `83d77e371c22` | run-ha6mrb_q, 2026-12-28 09:39 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-FOOD, AT2-TARGET | `f80eb053` | `83d77e371c22` | run-ook4hyor, 2026-12-28 09:49 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT1-SOUND, AT2-ARMOR, AT2-CHAT, AT2-CONFIG-CORRUPT, AT2-CONFIG-NEWER, AT2-EFFECT, AT2-FAST-PING, AT2-FASTQUIT, AT2-FOOD, AT2-INVENTORY-SEARCH, AT2-KEYBOARD, AT2-MODMENU, AT2-MODMENU-PACKAGED, AT2-MOUSE, AT2-SETTINGS, AT2-SHULKER, AT2-SOUND-RESTART, AT2-STATS, AT2-TABS, AT2-TARGET, AT2-UNIFIED-SEARCH, AT2-ZOOM, CA-ACCESS, IS1-SORT, LO-OVERLAY, SA2-FABRIC, SA3-STORAGE; FAIL: AT2-TOOLTIP; BLOCKED: CH2-COEXIST, CH2-CONTROL, SA33-IPN | `30f58435` | `83d77e371c22` | run-tfhqx2y1, 2026-12-28 10:08 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: CH2-COEXIST, CH2-CONTROL, SA33-IPN | `0b0e1ea5` | `83d77e371c22` | run-fuerqzf2, 2026-12-28 10:30 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TOOLTIP | `18d10d63` | `83d77e371c22` | run-_vsjj0yy, 2026-12-28 10:37 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-CONFIG, AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA; FAIL: ED-DEBUG | `18d10d63` | `83d77e371c22`, `d68e4f03bca3` | run-kbupd4n6, 2026-12-28 10:45 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-INVENTORY-SEARCH, AT2-TABS, AT2-TARGET, ED-DEBUG, LO-OVERLAY | `d3106fb2` | `83d77e371c22` | run-c13wroex, 2026-12-28 10:49 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-LAN | `604e953c` | `83d77e371c22` | run-ypn3taj9, 2026-12-28 11:26 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `7dcee50f` | `cbdeacf0cc9f`, `d683231bac8e` | run-vgoutfjy, 2026-12-30 14:56 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `5f197b4356da` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `2c334ed2edc1` | run-lclocf62, 2027-01-01 17:36 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `7dcee50f` | `cbdeacf0cc9f`, `d683231bac8e` | run-vgoutfjy, 2026-12-30 14:56 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `7dcee50f` | `cbdeacf0cc9f` | run-vgoutfjy, 2026-12-30 14:56 |
| fabric | TRANSACTION_QUALIFIED | FAIL: SA3-TCP | `6e9a8d8c` | `cbdeacf0cc9f`, `d683231bac8e` | run-e1qj3eoc, 2026-12-30 16:00 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `ed6d8465` | `486e62378640`, `978ac9b8726c` | run-g17tsr3o, 2027-01-01 14:55 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE; BLOCKED: RV3-JEI, RV3-JEI-REI, RV3-JEI-REPLACED | `30f58435` | `83d77e371c22` | run-tfhqx2y1, 2026-12-28 10:08 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-NONE, RV3-REI | `c5ac8ddf` | `83d77e371c22` | run-my9hua48, 2026-12-28 10:18 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.10 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `14b1b89eab9b`, `2109bc94d39f` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, chatheads, containeraccess, effecthud, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, itemtooltip, keyboardmap, lightoverlay, mousetweaks, settings, settingsrestart, shulkerpreview, soundcontrol, unifiedsearch, zoom; FAIL: enhanceddebug | `8ef8904e` | `5d9696980ab4` | installed game, packaged client, 12-30 13:46, 2026-12-30 13:46 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhanceddebug, inventorytabs, targetinfo | `4670df07` | `5d9696980ab4` | installed game, packaged client, 12-30 14:15, 2026-12-30 14:15 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `7daedd419bca` | installed game, packaged client, laptop, 2027-01-01 21:07 (BL-SA1), 2027-01-01 21:27 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:19, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-NEOFORGE-TCP | `7dcee50f` | — | run-vgoutfjy, 2026-12-30 14:56 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c979589e` | `6529f6d45efc` | packaged NeoForge game 6529f6d4, 2026-12-29 15:00. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `6a4782c47bdc`, `7d5e78c6fb1c` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, enhanceddebug, inventorytabs | `9725885f` | `a5265c984de9` | packaged Forge game a5265c98, 2026-12-29 11:15. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, containeraccess, effecthud, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, itemtooltip, keyboardmap, lightoverlay, mousetweaks, settings, shulkerpreview, soundcontrol, targetinfo, unifiedsearch, zoom | `9953687b` | `a920d0ee26cd` | packaged Forge game a920d0ee, 2026-12-29 17:15. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `e19f805973f4` | installed game, packaged client, laptop, 2027-01-01 21:55 (BL-SA1), 2027-01-01 22:11 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:20, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FORGE-TCP | `7dcee50f` | — | run-vgoutfjy, 2026-12-30 14:56 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `95e89b217cbe` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `7dcee50f` | `cbdeacf0cc9f`, `95e89b217cbe` | run-vgoutfjy, 2026-12-30 14:56 |
| paper | BLOCKED | BLOCKED: AT3-PAPER-TCP | `53a015b3` | — | missing fixture paper-1.21.10 (PO), 2026-12-29 |

### 1.21.11

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `f5a42f84d335`, `9aff50704214` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `26c6bf5a7254`, `f5a42f84d335` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-INVENTORY-SEARCH, CH2-COEXIST, IS1-SORT; FAIL: AT2-CHAT, AT2-TARGET, AT3-LAN | `051fb631` | `843374fbe377` | run-zpsut7_n, 2026-12-27 12:33 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | FAIL: AT2-TARGET | `051fb631` | — | run-bs98bi8d, 2026-12-27 13:03 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-CHAT; FAIL: AT2-TARGET | `e628c891` | `843374fbe377` | run-iv01jzl3, 2026-12-28 08:33 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TARGET, AT3-LAN | `f2dc223a` | `843374fbe377` | run-tb9zr7k_, 2026-12-28 08:45 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `c744d8bc` | `843374fbe377`, `fd3a6e86cf4b` | run-9ixx9610, 2026-12-28 08:52 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT1-SOUND, AT2-ARMOR, AT2-CHAT, AT2-CONFIG, AT2-CONFIG-CORRUPT, AT2-CONFIG-NEWER, AT2-EFFECT, AT2-FAST-PING, AT2-FASTQUIT, AT2-FOOD, AT2-INVENTORY-SEARCH, AT2-KEYBOARD, AT2-MODMENU, AT2-MODMENU-PACKAGED, AT2-MOUSE, AT2-SETTINGS, AT2-SHULKER, AT2-SOUND-RESTART, AT2-STATS, AT2-TABS, AT2-TARGET, AT2-TOOLTIP, AT2-UNIFIED-SEARCH, AT2-ZOOM, CA-ACCESS, CH2-COEXIST, CH2-CONTROL, ED-DEBUG, IS1-SORT, LO-OVERLAY, SA2-FABRIC, SA3-STORAGE, SA33-IPN | `c744d8bc` | `843374fbe377` | run-6fm5uyqc, 2026-12-28 09:08 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-FASTQUIT, AT2-SETTINGS, AT2-SOUND-RESTART, AT2-TOOLTIP, AT3-INTEGRATED-HOST, ED-DEBUG, LO-OVERLAY | `0880fdbf` | `7d0bb78a0806` | run-ko_swnlx, 2026-12-28 10:20 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TOOLTIP | `18d10d63` | `7d0bb78a0806` | run-nrs7_4tu, 2026-12-28 10:41 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: CA-ACCESS | `75faf6b3` | `7d0bb78a0806` | run-rx6dpqui, 2026-12-28 10:46 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `c84c39fb` | `1f8d9d3b752d`, `f5a42f84d335` | run-mqtj5kff, 2026-12-30 13:35 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA | `4670df07` | — | run-c14q1zry, 2026-12-30 14:44. a power cut ended the run without results.json; the verdicts are from its log |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-LAN | `1d12fc6f` | `1ec15234ce09` | run-pzv34_bz, 2026-12-30 14:44 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `83640e71` | `8ebcaac33f86` | installed Fabric game, settings.sh, 2027-01-01 (BL-SA1), 2027-01-01 13:19. Single player, one JVM; no server. |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `1d9e61516bfc` | run-vydm8gu3, 2027-01-01 17:31 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: installed Sa2Fabric, installed Sa3Storage | `7dec5258` | `1d9e61516bfc` | installed Fabric game, settings.sh, laptop, 2027-01-01 (BL-SA1), 2027-01-01 17:50. Single player, one JVM; no server. |
| fabric | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `c744d8bc` | — | run-9ixx9610, 2026-12-28 08:52 |
| fabric | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `c84c39fb` | — | run-mqtj5kff, 2026-12-30 13:35 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: TI-PLAYERLIST-TCP; FAIL: AT3-FABRIC-TCP | `4670df07` | — | run-c14q1zry, 2026-12-30 14:44. a power cut ended the run without results.json, so the verdicts are from its log; the failure is the BUSY answer fixed in 6996ce77 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP | `1d12fc6f` | `1ec15234ce09`, `f5a42f84d335` | run-pzv34_bz, 2026-12-30 14:44 |
| fabric | TRANSACTION_QUALIFIED | BLOCKED: SA3-TCP, SA34-VANILLA | `c744d8bc` | — | run-9ixx9610, 2026-12-28 08:52 |
| fabric | TRANSACTION_QUALIFIED | BLOCKED: SA34-VANILLA | `c84c39fb` | — | run-mqtj5kff, 2026-12-30 13:35 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `4670df07` | — | run-c14q1zry, 2026-12-30 14:44. a power cut ended the run without results.json; the verdict is from its log |
| fabric | TRANSACTION_QUALIFIED | FAIL: SA3-TCP | `8ce987ef` | `1ec15234ce09`, `f5a42f84d335` | run-hl1jmnhg, 2026-12-30 15:59 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `ed6d8465` | `c32fac45ec43`, `64792a6425e6` | run-nr7irri_, 2027-01-01 14:49 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI-REI, RV3-REI | `051fb631` | `843374fbe377` | run-zpsut7_n, 2026-12-27 12:33 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV3-JEI-REI, RV3-REI | `051fb631` | `843374fbe377` | run-bs98bi8d, 2026-12-27 13:03 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI, RV3-JEI-REI, RV3-JEI-REPLACED, RV3-NONE, RV3-REI | `c744d8bc` | `843374fbe377` | run-6fm5uyqc, 2026-12-28 09:08 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI | `0880fdbf` | `7d0bb78a0806` | run-ko_swnlx, 2026-12-28 10:20 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-1.21.11 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `af9eca6240bd`, `d1d3deba406e` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `0dee2f89e693`, `af9eca6240bd` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs, mousetweaks | `6996ce77` | `07ce16483e72` | installed game, packaged client, 12-30 14:32, 2026-12-30 14:32 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, chatheads, containeraccess, effecthud, enhanceddebug, enhancedstats, fastipping, fastquit, foodhud, inventorysearch, itemtooltip, keyboardmap, lightoverlay, settings, settingsrestart, shulkerpreview, soundcontrol, targetinfo, unifiedsearch, zoom | `1d12fc6f` | `07ce16483e72` | installed game, packaged client, 12-30 14:44, 2026-12-30 14:44 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `15635cda7f5c` | installed game, packaged client, laptop, 2027-01-01 21:02 (BL-SA1), 2027-01-01 21:27 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:04, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-NEOFORGE-TCP | `1d12fc6f` | — | run-pzv34_bz, 2026-12-30 14:44 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `bb7f4f0f` | — | NeoForge viewers jei, 2026-12-29 14:39. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `f83bce71` | `5c93818a99c5` | packaged NeoForge game 5c93818a, 2026-12-29 14:47. commit the JAR was built from, by the reflog of its checkout |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `c979589e` | `5c93818a99c5` | packaged NeoForge game 5c93818a, 2026-12-29 15:55. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `c552927a4802`, `55d029706259` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `08bb951061a2`, `55d029706259` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `69b14875` | `64dcc05f33ec` | packaged Forge game 64dcc05f, 2026-12-28 13:56. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, effecthud, itemtooltip, zoom | `3bbe3c58` | `9956de5a79ca` | installed game, packaged client, 12-30 15:55, 2026-12-30 15:55 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: enhancedstats, fastipping, fastquit | `8ce987ef` | `9956de5a79ca` | installed game, packaged client, 12-30 15:59, 2026-12-30 15:59 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: chatheads, containeraccess, enhanceddebug, foodhud, inventorysearch, inventorytabs, keyboardmap, lightoverlay, mousetweaks, settings, shulkerpreview, soundcontrol, targetinfo, unifiedsearch | `7dec5258` | `a6ed47ab3f1f` | installed game, packaged client, laptop, 2027-01-01 18:23, 2027-01-01 18:24 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:05, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FORGE-TCP | `1d12fc6f` | — | run-pzv34_bz, 2026-12-30 14:44 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `cfd664410148` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `cfd664410148` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `c744d8bc` | `843374fbe377`, `58e4f14129e6` | run-9ixx9610, 2026-12-28 08:52 |
| paper | DEDICATED_TCP_VERIFIED | FAIL: AT3-PAPER-TCP | `c84c39fb` | `1f8d9d3b752d`, `cfd664410148` | run-mqtj5kff, 2026-12-30 13:35 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `1d12fc6f` | `1ec15234ce09`, `cfd664410148` | run-pzv34_bz, 2026-12-30 14:44 |

### 26.1

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `13f43be97cc4`, `04f54f37a075`, `520d157ad8da` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `dd5efa07ddcb` | run-ftmylk8_, 2027-01-01 18:35 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `dd5efa07ddcb`, `a2fc3395ee11` | run-zzadeklb, 2027-01-01 22:05 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `dd5efa07ddcb`, `a2fc3395ee11` | run-zzadeklb, 2027-01-01 22:05 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `dd5efa07ddcb`, `a2fc3395ee11` | run-5ucazi78, 2027-01-01 16:35 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `dd5efa07ddcb` | run-zzadeklb, 2027-01-01 22:05 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-26.1 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `04f54f37a075`, `520d157ad8da` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `dd5efa07ddcb` | installed game, packaged client, laptop, 2027-01-01 20:40 (BL-SA1), 2027-01-01 20:44 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:17, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `dd5efa07ddcb`, `a2fc3395ee11` | run-npubbssv, 2027-01-01 21:57 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `ca0b968b6f69`, `548e1879fefa` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `02c0a1d176c7` | installed game, packaged client, laptop, 2027-01-01 20:44 (BL-SA1), 2027-01-01 20:44 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:18, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `dd5efa07ddcb`, `9b6001f2680a` | run-npubbssv, 2027-01-01 21:57 |

### 26.1.1

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `4f699762a46b`, `ca41ab40ec89`, `c70f9613d8e7` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `3ce54a5076f9` | run-sg8dszm8, 2027-01-01 18:40 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `3ce54a5076f9`, `d87516a82084` | run-9xirignf, 2027-01-01 22:26 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `3ce54a5076f9`, `d87516a82084` | run-9xirignf, 2027-01-01 22:26 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `3ce54a5076f9`, `d87516a82084` | run-cc0o2if7, 2027-01-01 16:39 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `3ce54a5076f9` | run-9xirignf, 2027-01-01 22:26 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-26.1.1 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `ca41ab40ec89`, `c70f9613d8e7` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `3ce54a5076f9` | installed game, packaged client, laptop, 2027-01-01 20:29 (BL-SA1), 2027-01-01 20:44 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:14, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `3ce54a5076f9`, `d87516a82084` | run-gb9eyw9a, 2027-01-01 22:18 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `7e439229c66b`, `c29f38a9723d` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `84755a96cb02` | installed game, packaged client, laptop, 2027-01-01 20:34 (BL-SA1), 2027-01-01 20:44 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:15, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `3ce54a5076f9`, `19f8b42c4303` | run-gb9eyw9a, 2027-01-01 22:18 |

### 26.1.2

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `13f04c5a989b`, `933f45c12d16`, `5fa3edd59cc4` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `5d7b8b577f30` | run-sluscd80, 2027-01-01 18:46 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `195e56be` | `5d7b8b577f30`, `c3d36973b7f6` | run-v4zv8dz8, 2027-01-01 22:44 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-QUIT-PING, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `195e56be` | `5d7b8b577f30`, `c3d36973b7f6` | run-v4zv8dz8, 2027-01-01 22:44 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `bc244609` | `9e162d5ee5dc`, `64d71f955fcc` | run-kw2fstf7, 2026-12-30 16:08 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `5d7b8b577f30`, `c3d36973b7f6` | run-czt1z2sf, 2027-01-01 16:44 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `195e56be` | `5d7b8b577f30` | run-v4zv8dz8, 2027-01-01 22:44 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI, RV3-REI | `6d7d5a29` | `4ceecb3d58d4` | run-c1m12qm7, 2026-12-29 16:53 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-26.1.2 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `933f45c12d16`, `5fa3edd59cc4` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `5d7b8b577f30` | installed game, packaged client, laptop, 2027-01-01 20:08 (BL-SA1), 2027-01-01 20:14 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:13, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `195e56be` | `5d7b8b577f30`, `c3d36973b7f6` | run-24qhk3mh, 2027-01-01 22:36 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI, RV4-REI | `c979589e` | `4ceecb3d58d4` | packaged NeoForge game 4ceecb3d, 2026-12-29 16:23. commit the JAR was built from, by the reflog of its checkout |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `7f8fce330033`, `1dd0050a6b2d` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `3b6047dd430a` | installed game, packaged client, laptop, 2027-01-01 20:23 (BL-SA1), 2027-01-01 20:44 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:13, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `195e56be` | `5d7b8b577f30`, `b0036d65d33e` | run-24qhk3mh, 2027-01-01 22:36 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `24a78141a45a` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | DEDICATED_TCP_VERIFIED | FAIL: AT3-PAPER-TCP | `f2dc223a` | `4568b3a11dd4`, `6fdbc9a69d65` | run-1k95vkah, 2026-12-28 08:50 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `32cb7d55` | `4568b3a11dd4`, `6fdbc9a69d65` | run-sjgka0ab, 2026-12-28 08:58 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `195e56be` | `5d7b8b577f30`, `c3d36973b7f6` | run-v4zv8dz8, 2027-01-01 22:44 |

### 26.2

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `4f6462c98eb1`, `e96e1dd6c60b`, `1bc5986c5d89` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST, AT3-INTEGRATED-VANILLA, AT3-LAN | `d4ab5a4c` | `af5c3eabdd23`, `80a87b2a8eff` | run-i6l962wd, 2026-12-30 15:41 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `71c004d06be0` | run-nl0a080r, 2027-01-01 18:52 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, TI-PLAYERLIST-TCP | `d4ab5a4c` | `af5c3eabdd23`, `80a87b2a8eff` | run-i6l962wd, 2026-12-30 15:41 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `d4ab5a4c` | `af5c3eabdd23` | run-i6l962wd, 2026-12-30 15:41 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `6e9a8d8c` | `af5c3eabdd23`, `80a87b2a8eff` | run-khi2ha5e, 2026-12-30 16:01 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `71c004d06be0`, `75601216bc5f` | run-p9hlig5a, 2027-01-01 16:48 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI, RV3-REI | `6d7d5a29` | `5857827e4aff` | run-b48hvr2u, 2026-12-29 16:46 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-26.2 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `e96e1dd6c60b`, `1bc5986c5d89` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `71c004d06be0` | installed game, packaged client, laptop, 2027-01-01 20:01 (BL-SA1), 2027-01-01 20:14 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:11, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-NEOFORGE-TCP | `d4ab5a4c` | — | run-i6l962wd, 2026-12-30 15:41 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `c979589e` | `5857827e4aff` | packaged NeoForge game 5857827e, 2026-12-29 16:13. commit the JAR was built from, by the reflog of its checkout |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `c84c39fb` | `5857827e4aff` | installed game, REI 26.2.820, 2026-12-30 13:56. REI's own menu ends the game (IllegalAccessError on GuiGraphicsExtractor.ScissorStack), before Unified left its search alone (e3d5e3a3) |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `884b2af1` | `af5c3eabdd23` | installed game, packaged client, 12-30 15:30, 2026-12-30 15:30 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `94878b80e768`, `e83bcb31a1bd` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | FAIL: inventorytabs | `7dec5258` | `534907539e1b` | installed game, packaged client, laptop, 2027-01-01 20:02 (BL-SA1), 2027-01-01 20:14 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `534907539e1b` | installed game, packaged client, laptop, 2027-01-01 20:18 (BL-SA1), 2027-01-01 20:44 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:11, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | BLOCKED: AT3-FORGE-TCP | `d4ab5a4c` | — | run-i6l962wd, 2026-12-30 15:41 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `dda96aaaffd9` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP | `d4ab5a4c` | `af5c3eabdd23`, `80a87b2a8eff` | run-i6l962wd, 2026-12-30 15:41 |

### 26.3

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `59f394b48b4c`, `365e28da8c9b`, `876afca2022e` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT2-CHAT, AT2-TARGET, AT3-LAN, MV2-CONFIG, SA2-FABRIC | `705ce146` | `d63b724636b7`, `09aa9ba1332f` | run-7xgq4_le, 2026-12-28 09:20 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-FASTQUIT, AT2-INVENTORY-SEARCH, AT2-KEYBOARD, AT2-SETTINGS, AT2-SOUND-RESTART, AT2-TARGET, AT2-TOOLTIP, AT3-INTEGRATED-HOST, ED-DEBUG, LO-OVERLAY | `30f58435` | `383c4d632c78` | run-qmr4ok06, 2026-12-28 10:09 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TOOLTIP | `18d10d63` | — | run-43_z14go, 2026-12-28 10:44 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, AT3-LAN, SA2-FABRIC | `2ed29ce7` | `27849ce5227c` | run-tgdnw5b3, 2026-12-28 14:03 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: SA3-STORAGE | `bfab6723` | `27bfc6a9b24a` | run-kzr4xnho, 2026-12-29 10:32 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT1-SETTINGS, AT1-SOUND, AT2-ARMOR, AT2-EFFECT, AT2-SETTINGS, AT2-UNIFIED-SEARCH | `dcbd4778` | `59f394b48b4c` | run-3sn5jz8y, 2026-12-29 13:51. hosted Linux runner, software graphics, workflow run 52566626025 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT3-INTEGRATED-COMPANION, AT3-INTEGRATED-HOST | `dcbd4778` | `59f394b48b4c`, `876afca2022e` | run-faqq1rww, 2026-12-29 14:02. hosted Linux runner, software graphics, workflow run 52566626025 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `0f7ea71c732a` | run-jnm8oas3, 2027-01-01 18:57 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-TCP | `2ed29ce7` | `27849ce5227c`, `da9f4b0777cb` | run-tgdnw5b3, 2026-12-28 14:03 |
| fabric | DEDICATED_TCP_VERIFIED | PASS: AT3-FABRIC-TCP | `bfab6723` | `27bfc6a9b24a`, `1402f5b36c39` | run-kzr4xnho, 2026-12-29 10:32 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `dde17dc8` | `d63b724636b7`, `86ada680b96a` | run-usamj378, 2026-12-28 10:04 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `2ed29ce7` | `27849ce5227c`, `da9f4b0777cb` | run-tgdnw5b3, 2026-12-28 14:03 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA34-VANILLA | `9725885f` | `27bfc6a9b24a` | run-27cs0fpo, 2026-12-29 11:05 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `9725885f` | `27bfc6a9b24a`, `1402f5b36c39` | run-3hr84q3b, 2026-12-29 11:19 |
| fabric | TRANSACTION_QUALIFIED | FAIL: SA3-TCP | `7c8b5603` | `0f7ea71c732a`, `de06fa9f088a` | run-hf8c5uv4, 2027-01-01 16:52 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `f271b7b6` | `0f7ea71c732a`, `de06fa9f088a` | run-id41k4ip, 2027-01-01 17:08 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI, RV3-REI | `5a9b8d5b` | — | run-bbwejzz2, 2026-12-29 16:30 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `59f394b48b4c`, `876afca2022e` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `0f7ea71c732a` | installed game, packaged client, laptop, 2027-01-01 19:49 (BL-SA1), 2027-01-01 19:50 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:06, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | DEDICATED_TCP_VERIFIED | FAIL: AT3-NEOFORGE-TCP | `9725885f` | `27bfc6a9b24a`, `1402f5b36c39` | run-27cs0fpo, 2026-12-29 11:05 |
| neoforge | DEDICATED_TCP_VERIFIED | PASS: AT3-NEOFORGE-TCP | `9725885f` | `27bfc6a9b24a`, `1402f5b36c39` | run-oleu5fw8, 2026-12-29 11:10 |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `95fc5eff` | — | NeoForge viewers jei, 2026-12-29 14:29. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `95fc5eff` | — | NeoForge viewers rei, 2026-12-29 14:30. development launch: the commit's compiled classes, not the packaged JAR |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `c979589e` | `8188129bf379` | packaged NeoForge game 8188129b, 2026-12-29 15:58. commit the JAR was built from, by the reflog of its checkout |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `e3d5e3a3` | — | packaged NeoForge game, 2026-12-30 13:44, 2026-12-30 15:52. run from the working tree one minute before its changes were committed as this commit |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `1ae8bc1ebb90`, `eb6c851c6d20` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `69b14875` | `dffafcc330e9` | packaged Forge game dffafcc3, 2026-12-28 14:02. commit the JAR was built from, by the reflog of its checkout |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `44031d1af952` | installed game, packaged client, laptop, 2027-01-01 19:56 (BL-SA1), 2027-01-01 20:14 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:06, 2027-01-01 18:24. 53 tests; development launch |
| forge | DEDICATED_TCP_VERIFIED | FAIL: AT3-FORGE-TCP | `9725885f` | `27bfc6a9b24a`, `b759209a92a0` | run-27cs0fpo, 2026-12-29 11:05 |
| forge | DEDICATED_TCP_VERIFIED | PASS: AT3-FORGE-TCP | `9725885f` | `27bfc6a9b24a`, `b759209a92a0` | run-oleu5fw8, 2026-12-29 11:10 |
| paper | BUILD_VERIFIED | PASS: reproducible, verifyDist | `15c4c714` | `6c7f53d2a41f` | two new checkouts, identical bytes, 2026-12-29 13:47 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-LUCKPERMS-278, AT3-PAPER-TCP-278, SA32-PAPER-278, SA4-PAPER-UNQUALIFIED | `dde17dc8` | `d63b724636b7`, `86ada680b96a` | run-e_wdvpp5, 2026-12-28 09:48 |
| paper | DEDICATED_TCP_VERIFIED | PASS: SA4-PAPER-UNQUALIFIED | `bfab6723` | `27bfc6a9b24a`, `1402f5b36c39` | run-kzr4xnho, 2026-12-29 10:32 |
| paper | DEDICATED_TCP_VERIFIED | PASS: AT3-PAPER-TCP, AT3-PAPER-TCP-277, SA4-PAPER-UNQUALIFIED | `1ad6454f` | `4f1cf911779f`, `876afca2022e` | run-5j9w1eq7, 2026-12-29 13:49 |
| paper | DEDICATED_TCP_VERIFIED | FAIL: SA4-PAPER-UNQUALIFIED | `f271b7b6` | `0f7ea71c732a`, `de06fa9f088a` | run-9e5pxd7q, 2027-01-01 17:12 |
| paper | DEDICATED_TCP_VERIFIED | PASS: SA4-PAPER-UNQUALIFIED | `6a4138a0` | `0f7ea71c732a`, `de06fa9f088a` | run-wsxbu5k2, 2027-01-01 17:18 |
| paper | TRANSACTION_QUALIFIED | BLOCKED: SA4-PAPER-TCP-278 | `dde17dc8` | — | run-evckczaw, 2026-12-28 08:50 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP-278 | `dde17dc8` | `d63b724636b7`, `db098f5583a6`, `86ada680b96a` | run-mjzf6ymt, 2026-12-28 08:57 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP-278 | `dde17dc8` | `d63b724636b7`, `db098f5583a6`, `86ada680b96a` | run-he7qgp2z, 2026-12-28 09:08 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP-278 | `dde17dc8` | `d63b724636b7`, `db098f5583a6`, `86ada680b96a` | run-7nicjuqp, 2026-12-28 09:41 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP-277 | `dde17dc8` | `d63b724636b7`, `db098f5583a6`, `86ada680b96a` | run-avpwtr_t, 2026-12-28 09:55 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP | `dde17dc8` | `d63b724636b7`, `db098f5583a6`, `86ada680b96a` | run-h9ii4rsd, 2026-12-28 10:00 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP-278 | `9725885f` | `27bfc6a9b24a`, `db098f5583a6`, `1402f5b36c39` | run-3hr84q3b, 2026-12-29 11:19 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP, SA4-PAPER-TCP-277 | `1ad6454f` | `4f1cf911779f`, `db098f5583a6`, `876afca2022e` | run-5j9w1eq7, 2026-12-29 13:49 |
| paper | TRANSACTION_QUALIFIED | FAIL: SA4-PAPER-TCP | `f271b7b6` | `0f7ea71c732a`, `db098f5583a6`, `de06fa9f088a` | run-9e5pxd7q, 2027-01-01 17:12 |
| paper | TRANSACTION_QUALIFIED | PASS: SA4-PAPER-TCP, SA4-PAPER-TCP-277, SA4-PAPER-TCP-278 | `6a4138a0` | `0f7ea71c732a`, `db098f5583a6`, `de06fa9f088a` | run-wsxbu5k2, 2027-01-01 17:18 |

### 26.4

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `7ba6948c61f1`, `be45348ba8b8`, `5fc4a23c472f` | two builds of an emptied checkout on the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `9df09be1e58d` | run-k4jukyc_, 2027-01-01 19:03 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `9df09be1e58d`, `9a54c874cc05` | run-tl9vwd0c, 2027-01-01 16:55 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `be45348ba8b8`, `5fc4a23c472f` | two builds of an emptied checkout on the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `9df09be1e58d` | installed game, packaged client, laptop, 2027-01-01 19:40 (BL-SA1), 2027-01-01 19:50 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:09, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `c979589e` | `1ca848b12530` | packaged NeoForge game 1ca848b1, 2026-12-29 16:08. commit the JAR was built from, by the reflog of its checkout |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `c84c39fb` | `1ca848b12530` | installed game, REI 26.4.827, 2026-12-30 13:56. REI's own menu ends the game (IllegalAccessError on GuiGraphicsExtractor.ScissorStack), before Unified left its search alone (e3d5e3a3) |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `c11a1db5` | `275144922a57` | installed game, packaged client, 12-30 15:25, 2026-12-30 15:25 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `03c143fed15f`, `9bb318cd5f31` | two builds of an emptied checkout on the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `7dec5258` | `4073ee3a3cf4` | installed game, packaged client, laptop, 2027-01-01 19:45 (BL-SA1), 2027-01-01 19:50 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:10, 2027-01-01 18:24. 53 tests; development launch |

### 26.4.1

| Loader | State | Verdicts | Commit | Artifacts | Evidence |
| --- | --- | --- | --- | --- | --- |
| fabric | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `a399d6885ce4`, `0b347bcc9ee6`, `f4fddacb35a7` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| fabric | CLIENT_ACCEPTANCE_VERIFIED | PASS: AT2-TABS, SA2-FABRIC, SA3-STORAGE | `6a4138a0` | `f28f7cae9f22` | run-mgsa18vj, 2027-01-01 19:09 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `e0c07739` | `cf4706c11a73`, `dc7dbd979787` | run-_7iz3qbe, 2026-12-30 16:05 |
| fabric | TRANSACTION_QUALIFIED | PASS: SA3-TCP | `7c8b5603` | `f28f7cae9f22`, `4b2a1e31b10b` | run-xdqa_a77, 2027-01-01 17:01 |
| fabric | VIEWER_INTEGRATION_QUALIFIED | PASS: RV3-JEI, RV3-REI | `5a9b8d5b` | `c530267f9aed` | run-kzs6co0z, 2026-12-29 16:36 |
| fabric | BLOCKED | BLOCKED: AT3-FABRIC-MULTIPLAYER, AT3-FABRIC-NO-COMPANION, AT3-FABRIC-TCP, AT3-FABRIC-VANILLA, CA-TCP, R4S0-FABRIC, R4S1-FABRIC, SA3-TCP, SA34-VANILLA, TI-PLAYERLIST-TCP | `53a015b3` | — | missing fixture fabric-26.4.1 (PO), 2026-12-29 |
| neoforge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `0b347bcc9ee6`, `f4fddacb35a7` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: containeraccess, fastipping, fastquit, inventorysearch, inventorytabs, lightoverlay, mousetweaks, settings, settingsrestart, soundcontrol, targetinfo, unifiedsearch | `1961b0a7` | `c530267f9aed` | packaged NeoForge game c530267f, 2026-12-29 17:02. commit the JAR was built from, by the reflog of its checkout |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: armorhud, chatheads, effecthud, enhanceddebug, enhancedstats, foodhud, itemtooltip, keyboardmap, shulkerpreview, zoom | `1dd1bb12` | `cf4706c11a73` | installed game, packaged client, 12-30 15:08, 2026-12-30 15:08 |
| neoforge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `f28f7cae9f22` | installed game, packaged client, laptop, 2027-01-01 20:57 (BL-SA1), 2027-01-01 21:27 |
| neoforge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:07, 2027-01-01 18:24. 53 tests; development launch |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-JEI | `c979589e` | `c530267f9aed` | packaged NeoForge game c530267f, 2026-12-29 16:03. commit the JAR was built from, by the reflog of its checkout |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | FAIL: RV4-REI | `c84c39fb` | `c530267f9aed` | installed game, REI 26.4.827, 2026-12-30 13:56. REI's own menu ends the game (IllegalAccessError on GuiGraphicsExtractor.ScissorStack), before Unified left its search alone (e3d5e3a3) |
| neoforge | VIEWER_INTEGRATION_QUALIFIED | PASS: RV4-REI | `1dd1bb12` | `cf4706c11a73` | installed game, packaged client, 12-30 15:08, 2026-12-30 15:08 |
| forge | BUILD_VERIFIED | PASS: reproducible, verifyDist | `1ad6454f` | `c87c83d22d47`, `8edfb262ca95` | hosted run 52567693685 and the desktop, identical bytes, 2026-12-29 |
| forge | CLIENT_ACCEPTANCE_VERIFIED | PASS: inventorytabs | `5fa0a9e3` | `068a4a0529d0` | installed game, packaged client, laptop, 2027-01-01 20:51 (BL-SA1), 2027-01-01 21:27 |
| forge | SERVER_GAME_TEST_VERIFIED | PASS: server game tests | `82afebfd` | — | server game tests, laptop, 2027-01-01 18:08, 2027-01-01 18:24. 53 tests; development launch |
