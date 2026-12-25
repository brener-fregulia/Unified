# NeoForge client and universal client JAR: evidence

Package 9 of the continuous brief of 2026-12-23. This is development evidence,
not a release qualification or a support claim: RV4 still needs the full
applicable matrix. No benchmarks were run. Manual QA waits for the consolidated
PO regression.

The hashes in sections 1 and 2, and of Forge 26.3, are of the client before SC9.4 moved the shared
server core, which the client nests. The 26.3 client after that change
(SHA-256 `2cbc15b78bdaf9ea1b5cb17898e1c5a16344d8b3dcdda0bc8348e5b88330c5d6`)
passed its packaged start again on NeoForge and Fabric. The NeoForge game
scenarios on the other Minecraft versions were not repeated with it.

The 26.4 server correction changed the nested core once more. The final 26.3
client of 2026-12-24 (SHA-256
`bcbc06dffeb05af93046966692b46fe63a9a94965d15e7502f443cda5ee290f9`) passed the
packaged start on NeoForge and Fabric; the scenarios below ran before it.

On 26.3 these NeoForge scenarios passed again with it: core, restart, newer and
corrupt configuration, Food HUD, Effect HUD, Armor HUD, item tooltip, Chat
Heads, Keyboard Map and Target Info.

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
| 26.4.1 | 26.4.1.5-beta | PASS | PASS | `ceb9ddb31a558b28cbff6cce8bcc2ab1890fa633dd3d4988181277a806099acc` |
| 26.4 | 26.4.0.34-beta | PASS | PASS | `3b7aa81057198f530afa4d90585c7ee6fc29796c5d2681c5ebc94bc2ada38201` |
| 26.2 | 26.2.0.95 | PASS | PASS | `50a32162284ffb622056e94f1ca83f4f09fa3354cadcf84a012aa783cd6a12df` |
| 26.1.2 | 26.1.2.130 | PASS | PASS | `9c92394b30b50fa6a6259baf176d28d7d74d966c332758200b1a84a66d18bb81` |
| 26.1.1 | 26.1.1.15-beta | PASS | PASS | `d13647f76b51988c5a20b712ed824a4f73b15a8347ffd446d4f0184cd8d385a6` |
| 26.1 | 26.1.0.19-beta | PASS | PASS | `ff4a514fb16c968a9dded41e073477691bc7614a597db10015f9d41d8447c260` |

On 26.4 NeoForge draws the names in the F3 + F6 list with its own scrolling
text, as on 26.3. The 26.4 Mixin lacked that alternative; the Mixin check found
it before any launch.

The first 26.4.1 start ended before the game ran: a download from Mojang timed
out. The retry with the same JAR passed.

Game scenarios on NeoForge (the same classes as on Fabric, one game at a time):

| Scenario | 26.4.1 | 26.4 | 26.2 | 26.1.2 | 26.1.1 | 26.1 |
| --- | --- | --- | --- | --- | --- | --- |
| Main | PASS | PASS | PASS | PASS | PASS | PASS |
| Item Tooltip | PASS | PASS | PASS | PASS | PASS | PASS |
| Enhanced Debug | PASS | PASS | PASS | PASS | PASS | PASS |
| Light Overlay | PASS | — | PASS | PASS | — | — |
| Unified Search | PASS | — | PASS | PASS | — | — |
| Keyboard Map | PASS | — | PASS | PASS | — | — |
| Settings | PASS | — | PASS | PASS | — | — |

"—" was not run. The first failures of two scenarios were in the test setup, not in Unified:

- **Settings** stopped on NeoForge's development-only GPU check, as on 26.3
  (vanilla keeps a default skin's texture view across a resource reload). Its
  switch has another name in each Minecraft line; the tests now set all three.
- **Enhanced Debug** on 26.4 and 26.4.1 registered its sample line too late.
  NeoForge opens client registries in a round of their own; the test now
  registers there.

## 3. Forge client (first evidence)

`client/forge` is a separate Forge build with its own adapter over the same
compiled client. The packaged start in an official Forge install passed on
2026-12-24, and again on 2026-12-25 with the JARs from `dist/forge/`:

| Minecraft | Forge | Packaged start | Client SHA-256 |
| --- | --- | --- | --- |
| 26.4.1 | 68.0.2 | PASS | `8252963d31dacd63f32d6931755dc85685ed365bc4dd4fb452427f4898321153` |
| 26.4 | 67.0.8 | PASS | `2e1da1fd34b153001cca080133e4f2e547a9a52abd4f0cb43af27f38e5bbb965` |
| 26.3 | 66.1.13 | PASS | `6b32633493acf2b9b6bbd1f4ae2cc9c3a5549ffffbd8f3209c74a9409461259b` |
| 26.2 | 65.1.10 | PASS | `8216ee578082159b5c7bcc7bbfb5f2a7d5cccd5210d685f024115c87d42d50c0` |
| 26.1.2 | 64.1.8 | PASS | `bc677cdc3f2eabf52436932d9bb28152f4f9a754dfd32ec4bacaadd055dca56b` |
| 26.1.1 | 63.0.2 | PASS | `7680ea332a6cd9dc218df434058050eeca404aa408904be0b8fb0b276120bf04` |
| 26.1 | 62.0.9 | PASS | `d7b018bd52db8005e9b4febdf7274008cb05dd98776ea2a2628a23da33600c99` |

Each start shows that:

- both components and the server settings start, with 19 of 19 features active;
- the Options button opens the workspace, also after a resize;
- the key opens it from the title screen, and Escape returns;
- the existing configuration is kept, with its unknown key;
- a resource reload reaches Unified's search data (2026-12-25, FORGE-001);
- the game shuts down cleanly.

### Game scenarios on Forge 26.3

`client/forge/src/gameTest` packs the shared scenarios as a test mod.
`tests/packaged/settings.sh start forge game-<scenario>` runs one in the official
Forge install, beside the unmodified production JAR.

| Scenario | Result |
| --- | --- |
| Container Access | PASS |
| Item tooltip | PASS, after a corrected expectation: Forge, like NeoForge, shows "limited enchantability" for an enchanting offer without a clue |
| Light Overlay | PASS |
| Food HUD | PASS |
| Shulker Preview | PASS |
| Zoom | PASS |
| Effect HUD | PASS |

2026-12-25, client JAR
`6b32633493acf2b9b6bbd1f4ae2cc9c3a5549ffffbd8f3209c74a9409461259b`:

| Scenario | Result |
| --- | --- |
| Packaged start, now with a resource reload | PASS |
| Inventory Search | PASS after a **product fix** (FORGE-001): the search data was registered after Forge's only reload event, so it never loaded |
| Chat Heads | PASS after a **launcher fix** (FORGE-002): the test launcher gave the player an empty id, and the game then sends the chat as a system message. The product was right |
| Unified Search, Enhanced Statistics, Keyboard Map, Fast Quit | PASS after corrected fixtures (below) |
| Fast IP Ping, Armor HUD, Target Info, Mouse Tweaks | PASS |
| Sound Control, and after a restart | PASS |
| Inventory Tabs | FAIL once beside another game (an even drag split did not happen), then PASS twice on the same bytes, once with nothing else running. Load is the likely cause, not a proven one |
| Enhanced Debug, and after a restart | PASS after the test mod registered its sample F3 line |
| `main`, `restart`, `newer`, `corrupt`, `settings`, `settingsrestart` | Not applicable: they need development features, which a production client refuses |

Corrected fixtures: Forge opens each registry only during its own event, so the
test mod's items and statistics register there. Forge calls a world with a mod's
data experimental, here the test enchantments, and asks once when it is opened
again. The keyboard map names the test mod.

**Not covered:** a companion connection, and any game scenario outside 26.3.
This is not a support claim. Known differences:

- Forge has no event for a client that finished starting, so the first client
  tick stands in for it.
- Forge's drag and release events carry only the button. The adapter adds the
  modifier keys held at that moment.
- Forge does not say which file carries a nested mod, so Unified shows none.

## Test display on the laptop

From about 08:58 the PO's session was locked with its display off, and a new
window never opened there. Later graphical runs used a private headless
KWin with Xwayland, on its own D-Bus session and configuration folder, with
hardware rendering (Radeon, Mesa 26.3.3). Nothing of the PO's session was changed.

The desktop's idle timer suspended the laptop from 09:15 to 09:40 during a
build, which then completed. A temporary systemd "idle" inhibitor, held by a
session process, kept it awake afterwards; no power setting was changed.
