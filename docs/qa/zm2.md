# ZM2 · Zoom Lock on Fabric

[Zoom §20](../qol/specifications/zoom-v1.md#20-zm2-zoom-lock-approved-2026-12-15-po-brief)
[Approved 2026-12-15]. Local AT4.1 Fast evidence on desktop-brener.
The runner recorded the ZM2 working tree on top of
`59ca70f0ec088c53c855ade29bd2562462b3bbb9` (dirty). The sole change from
the brief's base to that commit was the Codex project configuration.

## Reproduction

For each target, use Java 25 and run the following from the repository root
with MC set to 26.3 or 26.4. The runner freezes the verified distribution
before preparing the scenarios.

```sh
./gradlew --offline --no-configuration-cache -Punified.mc="$MC" --max-workers=3 :client:fabric:check :client:fabric:devFixturesClasses collectJars
python3 tests/acceptance/runner.py --profile fast --feature zoom --jobs 3 --minecraft "$MC"
```

Both builds passed verifyDist and 708 client unit tests each, including 22
Zoom tests. An earlier 26.3 run (`run-uup69t5d`) froze the preceding client
before packaging. Both Zoom cases failed on unknown setting `zoom_lock`.
The runs below used rebuilt distributions with these client SHA-256 values.

| Minecraft | Local directory under `build/acceptance/` | Frozen client SHA-256 |
| --- | --- | --- |
| 26.3 | `run-0nxha6ry` | `d70d4450a631e04525545c64319df09f514f526fa4794516092bbf6884943466` |
| 26.4 | `run-cyt4iqy2` | `c0fd7de80cb303c53ccb129a081693a27dcdce40ec2167bf5383538fa77c6014` |

## Evidence

Each directory contains `results.json`, `junit.xml` and per-case launch logs,
focus checks and framebuffer captures. In each Zoom case, see
`screenshots/0002_zoom-06-locked-f7.png` for the remapped English hint
above a simultaneous server action-bar message and
`screenshots/0008_zoom-07-locked-pt.png` for the Portuguese hint.

The game test uses Minecraft key, mouse and wheel handlers. It checks normal
release, opt-out with fractional input and clamping, 5× retained from 4×,
vanilla slot change at 5×, second press held through zoom-out, idle on
release, fresh 4× activation, unchanged configuration during lock, disable
and re-enable, and leaving the integrated world while locked. World exit
and disconnect occur together. Camera checks cover smooth transitions,
quarter yaw at 4×, perspectives, spyglass and unchanged vanilla options.

| Fabric | AT2-ZOOM | AT2-ZOOM optimized | AT1-SETTINGS | AT1-SETTINGS optimized |
| --- | --- | --- | --- | --- |
| 26.3 | PASS | PASS | PASS | PASS |
| 26.4 | PASS | PASS | PASS | PASS |

Both runs admitted at most two instances concurrently. The optimized
captures on each target were visually checked in both languages. At
70° base FOV, 4× gave 17.5° and the same cursor motion turned the view
about 3.75° instead of 15°.
