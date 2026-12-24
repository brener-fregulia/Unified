# NeoForge client and universal client JAR: evidence

Package 9 of the continuous brief of 2026-12-23. This is development evidence,
not a release qualification or a support claim: RV4 still needs the full
applicable matrix. No benchmarks were run. Manual QA waits for the consolidated
PO regression.

## 1. Minecraft 26.3, NeoForge 26.3.0.119

One JAR serves Fabric and NeoForge. The shared features are the same classes on
both loaders; `client/neoforge` holds the adapter only, and
`client/universal` assembles the JAR.

| Artifact | SHA-256 of the tested bytes |
| --- | --- |
| `unified-client-26.3.0-alpha.1-SNAPSHOT.jar` (Fabric and NeoForge) | `af3ca741c4333f2edd3d5524ff67050962a1cfa2467ede3abce250aa476f5512` |

### Game scenarios on NeoForge (development launch)

`tests/neoforge-gametest` runs the compiled Fabric scenarios on NeoForge, with a
small test-only facade over the Fabric calls they make.

| When and where | Scenarios | Result |
| --- | --- | --- |
| 2026-12-23, desktop | 21 scenarios, among them core, restart, newer and corrupt configuration, Target Info, Unified Search, Light Overlay, Container Access, Inventory Tabs and Fast Quit | PASS, before the merge with package 8; not repeated |
| 2026-12-24, laptop | Item tooltip, Inventory Search, Keyboard Map, Enhanced Debug, Fast IP Ping, Settings | PASS (item tooltip after a corrected expectation, below) |
| 2026-12-24, laptop | Enhanced Debug restart, Settings restart, with the per-version adapter split | PASS |

**The item tooltip failure was in the test.** With advanced tooltips NeoForge
adds its own detail (`[1 + 7]`) to the damage line. The scenario now expects the
exact line of each loader.

### Packaged start (production launch, official installer)

`tests/packaged/settings.sh` with the bytes above. Focus isolation was active.

| Loader | Scenario | Result |
| --- | --- | --- |
| NeoForge | `client` | PASS, clean shutdown |
| NeoForge | `with-kotlin` (Kotlin for Forge beside Unified) | PASS, clean shutdown |
| Fabric | `client` | PASS |
| Fabric | `upgrade` (configuration of the former three JARs) | PASS |

The packaged runs reach the title screen and the Settings checks. They do not
open a world.

### Fabric regression (acceptance runner, same client bytes)

`run-zu6w61eq`, 2026-12-24, laptop: 16 of 18 selected cases PASS
(configuration, Keyboard Map, Inventory Search, tooltip, Enhanced Debug, Target
Info, Shulker Preview, Container Access, Light Overlay, Inventory Tabs, Fast IP
Ping, Fast Quit, Mod Menu, Sound Control restart, integrated host and
companion). The other two:

- AT2-CONFIG FAIL: a development fixture (`DevKeyMappings`) used Unified's
  hooks before Unified started. Fabric Loader shuffles mod order in
  development, so it failed only in some launches. The fixture uses Fabric's
  own calls again; the product was not changed.
- AT2-SETTINGS FAIL: interrupted by hand to apply that correction.

`run-qg_ejrxm`, commit `2db4165`, same client bytes: both PASS.

### Packaging

`verifyDist` passes and its negative suite rejects all 84 broken copies.
Inventory Sort is absent.

### Not covered

- A NeoForge client on a real dedicated server.
- **JEI and REI integration is not implemented on NeoForge.** The JAR contains
  the Fabric plugin classes, but NeoForge's viewers find plugins by annotation
  and these have none, so nothing loads them. No run had a viewer installed.
- `chatheadscoexist`, `inventorytabsipn` and `modmenu` depend on Fabric mods and
  have no NeoForge run.

## 2. Other Minecraft 26.x targets

"Mixins" is the unit check that every Mixin target exists in that NeoForge
release's Minecraft. "Packaged start" is the `client` scenario of §1.

| Minecraft | NeoForge | Mixins, `verifyDist` and negative suite | Packaged start | Client SHA-256 |
| --- | --- | --- | --- | --- |
| 26.4 | 26.4.0.34-beta | PASS | PASS | `3b7aa81057198f530afa4d90585c7ee6fc29796c5d2681c5ebc94bc2ada38201` |

On 26.4 NeoForge draws the names in the F3 + F6 list with its own scrolling
text, as on 26.3. The 26.4 Mixin lacked that alternative; the Mixin check found
it before any launch.

## Test display on the laptop

From about 08:58 the PO's session was locked with its display off, and a new
window never opened there. Later graphical runs used a private headless
KWin with Xwayland, on its own D-Bus session and configuration folder, with
hardware rendering (Radeon, Mesa 26.3.3). Nothing of the PO's session was changed.
