# EH2 · Effect HUD expiration warning

[Approved 2026-12-15, Effect HUD §12](../qol/specifications/effect-hud-v1.md#12-eh2-expiration-warning-approved-2026-12-15-po-brief).
The local AT4.1 Fast runs used the EH2 working tree on top of
`70177b0e1988ee9b6695900bdb9b5da9d77168ca` (dirty) on desktop-brener.

## Reproduction

Run with Java 25 and MC set to 26.3 and then 26.4.

```sh
./gradlew --offline --no-configuration-cache -Punified.mc="$MC" --max-workers=3 :client:fabric:check :client:fabric:devFixturesClasses :tests:settings-runtime:classes collectJars
python3 tests/acceptance/runner.py --profile fast --feature effect_hud --jobs 3 --minecraft "$MC"
```

Both targets passed verifyDist and 710 client tests each with no skips.
The 25 Effect HUD tests cover configuration (2), duration tracking (12),
settings and rendering (6) and levels (5). They check 1 and 99 ticks,
exclude 100, 101, zero and infinite durations, sample opacity over one
second, and verify default-on loading, saving OFF and reloading it
alongside existing settings and unknown entries.

## Runtime checks

AT2-EFFECT applies short Speed II and Weakness I alongside long Haste III
and infinite Luck. With the warning off both outlines disappear. After
re-enabling and renewing Speed only Weakness warns. Weakness then expires.
A separate short Bad Luck effect is removed explicitly. The fixture also
checks the existing bar, icon visibility, Roman and Arabic levels, GUI
scales, dependency between level and numeral controls, and English and
Brazilian Portuguese strings after a resource reload.

The first 26.3 run (`run-hoz47qt3`) exposed an AT1-SETTINGS assertion
comparing the entire diagnostic record's string representation. Adding the
warning flag changed that representation. Both AT1 variants failed despite
the correct CCLVI and 18 lit pixels. The revised check reads the three
fields and also requires no warning on a fresh 30-second effect.

## Scope and limitations

The exact 100-tick boundary and pulse period are deterministic unit checks.
Real game captures show sampled frames. Vanilla visibility and blink rules
still apply. A HUD replacement that bypasses vanilla's effect drawing also
bypasses this decoration. The inventory effect panel is outside EH2.

## Final Fast results

| Fabric | AT2-EFFECT baseline / optimized | AT1-SETTINGS baseline / optimized | AT2-SETTINGS optimized (two phases) | Local evidence under `build/acceptance/` |
| --- | --- | --- | --- | --- |
| 26.3 | PASS / PASS | PASS / PASS | PASS | `run-urwe1rhp/` |
| 26.4 | PASS / PASS | PASS / PASS | PASS | `run-tk0vhsyn/` |

Each final run recorded five passes, zero failures, skips or blocks in
`results.json` and `junit.xml`. The governor admitted at most three
instances. Frozen client SHA-256 values matched the verified distributions.

- 26.3 `e297e6297a20f32e9fc7e4df29edd44fe98fa25b75a08b2545618005adb08448`
- 26.4 `0b7da2f6288d59d127d38e6930c313956a8d7a50d725f86280742a802be5f4bf`

Each `AT2-EFFECT` and `AT2-EFFECT+optimized` screenshots directory holds 23
captures. In the 854 × 480 frames, samples at (704,12), (754,12), (804,12)
and (804,64) checked the left borders of Speed, Haste, Luck and Weakness.
For all four directories, red exceeded both other channels by over 30
only on Speed and Weakness in `0000_effecthud-eh2-warning.png`, nowhere
in `0001_effecthud-eh2-disabled.png`, only on Weakness in
`0002_effecthud-eh2-renewed.png` and nowhere in `0003_effecthud-eh2-normal.png`.
The fourth point is sky after expiry. In `0019_effecthud-eh2-preview.png`,
only the enhanced Strength sample warns. Frames 0020 and 0021 show the
English and Portuguese controls.
