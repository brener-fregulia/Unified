# KM2 · Keyboard Map acceptance

Base `e50e56e67d5f6685664f633137b59e9d3bdd5ce9` with KM2 in the
working tree. Java 25, Fabric on desktop-brener. Build one target
at a time, then let AT4.1 capture the launches and schedule them.

```sh
./gradlew --offline --no-configuration-cache --max-workers=2 -Punified.mc="$MC" :client:fabric:check :client:fabric:devFixturesClasses :tests:settings-runtime:classes :tests:server-runtime:classes collectJars verifyDist
python3 tests/acceptance/runner.py --profile fast --feature keyboard_map --feature settings --feature shulker_access --minecraft "$MC"
```

## Scope

- The Fabric development mod registers a Q action alongside Drop and
  an unbound action. The test clicks the popup controls, checks search,
  category, ownership, assigned, free, overlapping and unbound results,
  and compares every mapping before and after inspection. It uses the
  standard Change, Cancel, Confirm, Clear and Reset workflow and checks
  the selected action after a remap to F7 and the saved options.
- The optimized installation also loads the pinned Entity Culling mod.
  An initial run identified its bundled TRansition factory instead of
  its caller. Inspection of the installed JAR showed that the parent
  invokes the factory directly. The corrected resolver requires that
  evidence and the Fabric containment relationship. The test checks
  the actual toggle mapping. No third-party identifiers enter production.
- The Minecraft keyboard handler receives modified W in gameplay and
  modified F in the map. The former exercises press and release of the
  ordinary movement action, the latter focuses search. The integrated
  SA2 case exercises actual mouse gestures. Modifier selectors themselves
  never synthesize input. Physical OS shortcuts, Command on macOS, all
  combinations of simultaneous handlers and arbitrary mod-specific
  contexts are outside these claims. Disjoint contexts are unit tested.
- Results and JUnit XML are local under `build/acceptance/<run>/`.
  Both `AT2-KEYBOARD/screenshots/` and
  `AT2-KEYBOARD+optimized/screenshots/` contain framebuffer PNGs.
  Look for `km2-owner-assigned`, `km2-free`, `km2-ctrl`, `km2-combined`,
  `km2-gesture`, `km2-mouse`, `km2-small-pt`, the shared Q card, unbound
  actions, overlap confirmation and ABNT2. The resize sequence requests
  GUI scales 1–4 at 854×480, 1280×720 and 1920×1080 subject to vanilla
  clamping. The [PO regression](pending-manual-tests.md#keyboard-map--km2)
  passed filtering and modifier inspection on 2026-12-16. Layout and
  narrator checks remain separate.

## Distribution verification · 2026-12-15

Both targets passed `verifyDist` and 735 client tests each, including
46 in the keyboardmap package. The site passed type checking, build and
three tests. The final frozen client JARs matched their target distributions
byte for byte. The 36 Keyboard Map and origin mixin class files matched
the corresponding compiled outputs. Both locale JSON objects matched
the source resources. A separate check found no duplicate resource keys.
The earlier screenshot review caught a label collision between Reset
and Clear filters. The final runs use distinct translations and a test
for that distinction.

| Minecraft | Runner directory | Client SHA-256 |
| --- | --- | --- |
| 26.3 | `run-u8vhn798` | `12035b2e939de896710e37bd5f215c8e4f823a5f6d6990482ce31b44d0e65645` |
| 26.4 | `run-he2lq90z` | `afa5898a1ac3a4048a8dfeacfde74406c73303b644e5c1c7bb76cf1c536831f7` |

## Final Fast results

| Environment | Cases | 26.3 | 26.4 |
| --- | --- | --- | --- |
| Baseline | AT2-KEYBOARD, AT1-SETTINGS, AT2-SHULKER | 3 PASS | 3 PASS |
| Optimized | AT2-KEYBOARD, AT1-SETTINGS, AT2-SETTINGS (two phases), SA2-FABRIC integrated, AT2-SHULKER, AT2-MOUSE | 6 PASS | 6 PASS |

Each run reported eight client and one integrated PASS, zero failures
or blocks in `results.json` and no failures or skips in `junit.xml`.
Each of the four Keyboard Map scenarios captured 35 frames (140 total).
The optimized logs identify Entity Culling 1.12.3 on both targets.
The Fabric key mapping modules in the launch logs are
`2.0.8+3434d6d95d` on 26.3 and `2.1.4+4382210272` on 26.4.
The compact popup fits the Portuguese controls. Long footer summaries
and action lines can be clipped to their widths. Hover Filters for the
summary and the physical input for contextual detail. Desktop narrator
output was not verified (the test logs report missing Flite).
