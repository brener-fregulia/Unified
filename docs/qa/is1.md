# IS1 · Fabric Inventory Sort acceptance

**[Approved 2026-12-14]** [IS1 scope and controls](../qol/specifications/rm3-features.md#inventory-sort).
The implementation tested here is `2543d3fa29ecd9a0d3f80d66748b0847baefc109` on main.
The evidence paths below are local to the PO desktop. Each directory contains
`results.json`, `junit.xml`, and per-case logs, screenshots and verdicts.
Both runs used the local acceptance runner with the prepare step before
parallel launches, at most two scenarios and three Minecraft instances,
the isolated PO fixtures, null audio, 30 FPS and HDMI-A-1 placement.

| Minecraft | Integrated IS1-SORT | TCP AT3-FABRIC-NO-COMPANION | Evidence directory |
| --- | --- | --- | --- |
| 26.3 | PASS | PASS | `build/acceptance/run-4m7xu16v/` |
| 26.4 | PASS | PASS | `build/acceptance/run-qqdsf5ey/` |

## Client artifacts

Frozen copies under each run’s `artifacts/<minecraft>/` match the local
distribution byte for byte. The TCP server ran without Unified Server.

| Verified distribution | SHA-256 |
| --- | --- |
| `dist/unified-client-26.3.0-alpha.1-SNAPSHOT.jar` | `b6ea7e7c036ee3ff5ccc430f223e22556588a1a95cae19c62aa58aaa813f1e6b` |
| `build/26.4/dist/unified-client-26.4.0-alpha.1-SNAPSHOT.jar` | `d1d0cfd13719b2524af3d5b381c8005cd6e454ffb92118878cedf1173039feaf` |

## Checks and limitations

- The integrated fixture configures K and Shift+K. It checks Search focus,
  disabled sorting, individual protection, a real button press with Mouse
  Tweaks active, merging, hotbar exclusion, occupied-cursor refusal by key
  and button, screen closure and furnace refusal. It sorts single, trapped
  and double chests, a barrel, a shulker box and an ender chest. A server
  change during a pickup stops further movement with two dirt on the cursor.
  Comparisons include every menu slot, components, counts and cursor.
- The TCP fixture checks default refusal, explicit consent, all 27 barrel
  slots against the expected stack and server block data, disconnect during
  a second operation and renewed consent on reconnect. The remote fixture
  uses a barrel. The other storage types are exercised in singleplayer.
- Earlier focused runs passed AT2-MOUSE and AT2-INVENTORY-SEARCH on
  26.3 (`run-h90ah5ys`) and 26.4 (`run-jp_q8bjc`). These predate the final
  release-event fix. The former also exposed a failed IS1-SORT assertion
  when releasing a button with a carried stack. The final reruns above
  include the exact regression. A previous 26.4 run demonstrated that
  vanilla claims R for Repeat Recipe or Trade. The default remains unbound.
- Quick checks passed on both targets with Java 25, including 706 Fabric
  tests and 76 common tests per target, packaging and negative packaging
  checks. Core passed 16 tests and the runner passed 35. Website type
  checks, production build and route tests passed.
- No claim of compatibility with arbitrary server plugins or custom menus.
  Delayed corrections are observable only when delivered. Vanilla may
  handle a carried stack on screen close. No forced denial plugin, live
  recipe viewer or Development-only Inventory Tabs session was used.

Reproduce after collecting verified JARs for each target, with the PO
fixtures in place and Java 25 selected.

```sh
python3 tests/acceptance/runner.py --minecraft 26.3 IS1-SORT AT3-FABRIC-NO-COMPANION --timeout 360
python3 tests/acceptance/runner.py --minecraft 26.4 IS1-SORT AT3-FABRIC-NO-COMPANION --timeout 360
```
