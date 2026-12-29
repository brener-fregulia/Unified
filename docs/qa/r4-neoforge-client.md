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

`verifyDist` and its negative suite pass on every version (2026-12-25).
Inventory Sort is absent.

### Not covered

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
2026-12-24, and again on 2026-12-25 with the JARs from `dist/forge/`, last with
the channel fix of [section 4](#4-neoforge-and-forge-clients-on-real-servers-2026-12-25):

| Minecraft | Forge | Packaged start | Client SHA-256 |
| --- | --- | --- | --- |
| 26.4.1 | 68.0.2 | PASS | `29b823c8bb1587a7bc19c9fac57ccad116ef3fd586aafad893d33bf0fd6cd659` |
| 26.4 | 67.0.8 | PASS | `d3fe2ac89e07cc6bb46126a039d1feacf1f33aa032bc3fea6fc8d3d6a709b100` |
| 26.3 | 66.1.13 | PASS | `2215825e1353b1d98ad0d368346048bc9647bdf2f42c1d173a691a05ccc793f8` |
| 26.2 | 65.1.10 | PASS | `050a3589e63c7226849fb7a6400404caceec8f4c7058efbc7b569f67f6817e02` |
| 26.1.2 | 64.1.8 | PASS | `d38ffb92b42a66b786c5d80fcc54bee808253444dff413372366d97edc838b0e` |
| 26.1.1 | 63.0.2 | PASS | `e476785ac80b1707bd2152137c3cf78d3762d28c78942e70e5fbb292c40b0ac2` |
| 26.1 | 62.0.9 | PASS | `8d51e77aff6c4833720da165cd7a355f07df24a26c234ebe643650846ffcfb72` |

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

**Not covered:** any game scenario outside 26.3.
This is not a support claim. Known differences:

- Forge has no event for a client that finished starting, so the first client
  tick stands in for it.
- Forge's drag and release events carry only the button. The adapter adds the
  modifier keys held at that moment.
- Forge does not say which file carries a nested mod, so Unified shows none.

## 4. NeoForge and Forge clients on real servers (2026-12-25)

`tests/packaged/dedicated.py` starts an official 26.3 server in the PO's EULA
fixture with the server JAR from `dist/`, and one client on loopback TCP. The
client joins twice. Each time it must negotiate a Unified session with the Trial
Spawner provider, and the server's `/unified player` must confirm it.

| Client | Fabric | NeoForge 26.3.0.119 | Forge 66.1.13 | Paper 277 |
| --- | --- | --- | --- | --- |
| Forge, production JAR `2215825e1353b1d98ad0d368346048bc9647bdf2f42c1d173a691a05ccc793f8` | PASS after a product fix | PASS | PASS | PASS, only run with the fix |
| NeoForge, development launch of the same classes | PASS | PASS | PASS | PASS |

**Product fix.** Forge announces its channels once per connection, usually while
it is being configured. Fabric keeps the channels of that phase apart from those
of play, so its server accepted the Forge client and never answered. The first
frame of a connection now announces the channel again.

**Not covered:** the contents of the other providers, the settings tab and Shulker
Access with these clients, and every other Minecraft version. The Fabric client
covers those contents on 26.3 (`AT3-*-TCP`).

## 5. Minecraft 1.21.11 (2026-12-28, desktop)

**NeoForge 21.11.48**, the shared scenarios in the development launch: 28 of 28 PASS.
They cover the core, restart, newer and corrupt configuration, Settings with its
restart, and every feature with a client scenario on 26.3. Container Access passed
after a corrected expectation: on 1.21.x Minecraft splits a click on an entity in
two, and the test's NeoForge and Forge bridges report one half. The framed item
turned and no container opened, as intended.

**Forge 61.2.6**, the shared scenarios beside the production JAR in the official
Forge install (JAR `e09563f1ec91f3ea713f6b628a15770545134927042329c1420f7040c23faf02`):

| Scenario | Result |
| --- | --- |
| Food, Armor and Effect HUD, Item Tooltip, Zoom, Target Info, Chat Heads, Keyboard Map | PASS |
| Container Access, Light Overlay, Mouse Tweaks, Inventory Search, Unified Search, Shulker Preview | PASS |
| Enhanced Statistics, Enhanced Debug, Sound Control, the last two also after a restart | PASS |
| Fast Quit, Fast IP Ping | PASS |
| Inventory Tabs | FAIL in four runs of four (FORGE-003); PASS in two of two after the fix below |
| Core, restart, newer, corrupt | Not applicable: they use sample features that a production JAR does not have |
| Settings | Failed for the same reason until 2026-12-29; the scenario now checks a production client by itself |

**FORGE-003 (fixed, 2026-12-28).** With a Shulker Box shown and writable, the first
Shulker Access click after moving other stacks was refused as `STALE`; the same
click repeated worked. Nothing was lost or duplicated. Two defects were found, and
the refusal itself was right both times: what the server checks is unchanged, and
nothing is resent.

1. *Client, every loader.* While a stack is held, Minecraft sends a container click
   when the mouse button is released. Unified Client had already asked for its
   authorization while the button was down, so that authorization was for the menu
   before the click. Every container click that leaves now discards the client's
   authorizations, and one that arrives for the menu before a click is not used:
   that gesture ends as refused, and no item moves.
2. *Forge, and the server side on Fabric.* Minecraft 1.21.9 and later handle packets
   from their own queue, once per tick. Forge's `addMain` and Fabric API's server
   receivers use the main thread's executor, which also runs between ticks. A
   companion frame could therefore be handled before a click that arrived earlier.
   Frames now go through Minecraft's queue (`PacketOrder`), as NeoForge already does.
   This was found by reading the code. A server game test
   (`companionFramesKeepTheOrderOfPackets`) checks the queue; no client scenario
   isolates this cause.

The regression step is in the shared Inventory Tabs scenario: it presses the button,
waits, then releases, with Mouse Tweaks off. On Fabric 26.3 it fails without the first fix
(`REFUSED STALE`) and passes with it (`run-lruxmpbw`, with `SA2-FABRIC`). With the
server correction too, `AT2-TABS`, `SA2-FABRIC`, `SA3-TCP`, `AT3-FABRIC-TCP` and `AT3-LAN` pass on
Fabric 26.3 (`run-tgdnw5b3`, 5 of 5). Forge passes the whole
scenario with both fixes: two runs of two on 1.21.11
(JAR `38b1cc0ce34c3c1a8d4dbbd723def0a2c7e31d013ee3f50c94270a0a4720b3a9`) and one of one on 26.3 (Forge 66.1.13, JAR
`dffafcc330e9b0caac4778683f925a8ee2135b8788499f84abbbaf0dfda3f676`).

**Final disposition of FORGE-003 (2026-12-29): closed as a client defect.** Both
causes are fixed and the regression step runs in every Inventory Tabs scenario.
On Forge that scenario has passed since the fix on 26.3, 1.21.11, 1.21.10, 1.21.9,
1.21.7, 1.21.6, 1.21.4, 1.21.3, 1.21.1 and 1.21. Two things stay open and are not
part of it: Shulker Access transactions of a **Forge client or a Forge server over a
real connection** have never run, so Forge is not transaction-qualified; and no
client scenario isolates the second cause, which only its server game test covers.

Logs, screenshots and the diagnostic patch are on the PO's desktop, in the main
checkout's `build/acceptance/loaders-1.21.11-2026-12-28/`.

**Not covered on either loader:** a real server (no fixture), a recipe viewer, and
Shulker Access transactions over the network. The server game tests of the
transaction engine pass on both (52 of 52).

## Test display on the laptop

From about 08:58 the PO's session was locked with its display off, and a new
window never opened there. Later graphical runs used a private headless
KWin with Xwayland, on its own D-Bus session and configuration folder, with
hardware rendering (Radeon, Mesa 26.3.3). Nothing of the PO's session was changed.

The desktop's idle timer suspended the laptop from 09:15 to 09:40 during a
build, which then completed. A temporary systemd "idle" inhibitor, held by a
session process, kept it awake afterwards; no power setting was changed.
