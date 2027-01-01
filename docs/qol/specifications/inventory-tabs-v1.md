# Inventory Tabs V1

**Superseded 2026-12-17 (SA3.1).** Nearby world-container navigation was
removed: its code, competitor rules, translations and tests are gone. §1–§22
are kept as the historical record of that design and its QA. The current
behavior is in [SA3.1 implementation](#sa31-implementation-2026-12-17).

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
**Implemented 2026-11-30 (V1, conservative subset) under the PO's
implementation brief of 2026-11-30**, which approved the identity, the default
and competitor handling (§11, §12) and asked for the narrowest verified
behavior. What was built, measured and changed is in
[§20](#20-v1-implementation-record-2026-11-30); questions still open are in
§18. Findings are marked **Verified** (Minecraft 26.3
bytecode decompiled with Vineflower 1.12.0 from Loom's
`minecraft-merged.jar`, the repository's code, or a public source file read
on 2026-11-30), **Inferred**, **Proposed** or **Open**.

Identity **[Approved 2026-11-30]**: id `inventory_tabs`, "Inventory Tabs" /
"Abas de Inventário", category Inventory (`inventory`), client-only, LIVE
configuration, on by default.

**Revised 2026-12-01** ([§21](#21-ux-revision-and-experimental-status-2026-12-01)):
always a horizontal row above the container, world-position order,
Previous/Next paging, a settings comparison, and **experimental** status
behind the global gate. §21 replaces the placement and order rules of §8.1
and §20.4.

**REL1 candidate [Approved 2026-12-23, PO]:** in its Shulker Access-oriented
design, with its experimental maturity unchanged
([release plan](../../development/release-plan.md#scope-revision-approved-2026-12-23-po)).
This supersedes the next paragraph.

**Development-only [Approved 2026-12-10, RM0; superseded 2026-12-23]:** Inventory Tabs is not part
of the first public release. From R3 it is Internal / Development:
implementation and tests are kept, stored preferences are preserved, and its
code, registration, Mixins and specific resources are physically excluded
from Preview and Production artifacts
([release plan §4.1](../../development/release-plan.md#41-inventory-tabs-becomes-development-only-approved-2026-12-10-superseded-2026-12-23)).
This supersedes the experimental distribution of §21 once R3 lands; nothing
changed in the code yet.

## 1. Problem statement

Moving items between several nearby chests means closing the screen, aiming
at the next container, opening it, and repeating. Inventory Tabs adds a row
of tabs to container screens. Each tab is a nearby container that the player
could open by hand right now. Clicking a tab asks the server to open it, with
the same packet a right-click sends. The server decides; the client never
shows a container the server did not open.

Non-goals: remote access, reading closed containers, opening anything out of
vanilla reach, workstations, entity inventories (V1), item transfer between
tabs.

## 2. Existing mods comparison

Sources: Modrinth pages and repositories, read 2026-11-30. Only Inventory
Tabs Next's source was read at code level; the others' click logic is
**unknown** (sisby-folk's files returned HTTP 503; Improved Inventory Tabs
links no 26.x source we could locate). No code is copied from any of them.

| | Inventory Tabs | Improved Inventory Tabs | Inventory Tabs Next |
| --- | --- | --- | --- |
| Modrinth slug | `inventory-tabs` | `improved-inventory-tabs` | `inventory-tabs-next` |
| Source | github.com/sisby-folk/inventory-tabs | github.com/jackhair/InventoryTabs | github.com/BrandonItaly/Inventory-Tabs |
| License | LGPL-3.0-or-later | MIT | MIT (Verified, GitHub API) |
| Minecraft | 1.18.2–1.21.1 (no 26.x) | 1.20.1, 1.21.1, 26.2, 26.3 | 1.21.11, 26.1–26.3 |
| Loaders | Fabric, Quilt, Forge, NeoForge | Fabric, Forge, NeoForge | Fabric, NeoForge |
| Server mod | No (client) | No ("completely client-side") | No (`"environment": "client"`, Verified) |
| Discovery | Providers "every tick" | Not documented; optional sight check | Full cube of blocks within `blockInteractionRange`, filtered by `isWithinBlockInteractionRange(pos, 0)` and `getMenuProvider` (Verified) |
| Opening | Unknown | Unknown | `gameMode.useItemOn(MAIN_HAND, hit at block center, face UP)`, shift forced off around it; entities via `gameMode.interact` with shift forced on (Verified) |
| Rotation / LoS | Unknown | Sight check optional | None (Verified) |
| Cursor stack | Unknown | Unknown | Refuses or carries the cursor stack across with a transfer helper (Verified) |
| Layout | Tab manager; EMI "compressed" mode | Vertical columns on the sides, last tab pages | Row above the screen |
| Entities | Horse, chest boat | Chest minecart | Chest boat, minecart, villager, horse |
| Keys | Tab / Shift+Tab | Tab / Shift+Tab | Click or key (unspecified) |
| Config | `inventory_tabs.toml`, provider and screen overrides | Cloth Config; include/exclude lists | Unknown |
| Anti-cheat | README: "offers no guarantees" | README: does not bypass protected chests | Not documented |

Approach comparison (**Inferred**): all three reuse vanilla's interaction
packets; none can open anything the server refuses. They differ in
aggressiveness: entity support, shift spoofing and cursor carrying all add
risk. This spec takes the narrowest approach (§5, §13).

Fabric mod ids (**Verified** 2026-11-30 from each project's build files on
GitHub: `gradle.properties` feeding `fabric.mod.json`): Inventory Tabs Next
`inventorytabs` (BrandonItaly, `mod_id=inventorytabs`), Improved Inventory
Tabs `inventorytabs` (jackhair, branch 26.2, `mod_id=inventorytabs`),
Inventory Tabs `inventory_tabs` (sisby-folk, `modId=inventory_tabs`). The
first two share an id, so one entry covers both (§12).

## 3. Verified Minecraft 26.3 behavior

### 3.1 Client sends

- `MultiPlayerGameMode.useItemOn(player, hand, BlockHitResult)` runs the
  client prediction and sends `ServerboundUseItemOnPacket(hand, hit,
  sequence)`. It checks only the world border on the client.
- `MultiPlayerGameMode.interact(player, entity, EntityHitResult, hand)` sends
  `ServerboundInteractPacket(id, hand, location, player.isShiftKeyDown())`.
- `AbstractContainerScreen.onClose` → `LocalPlayer.closeContainer()` sends
  `ServerboundContainerClosePacket` and sets the screen to `null`.

### 3.2 Server validates (`ServerGamePacketListenerImpl`, `ServerPlayerGameMode`)

| Check | Block use | Entity use |
| --- | --- | --- |
| Distance | `isWithinBlockInteractionRange(pos, 1.0)`: reach attribute + 1.0 buffer | `isWithinEntityInteractionRange(bbox, 3.0)` |
| Hit location | within 1.0000001 of the block center on each axis | relative location only |
| Line of sight / rotation | **not checked** | **not checked** |
| Spawn protection, `mayInteract` | yes | — |
| Pending teleport | refused while `awaitingPositionFromClient != null` | — |
| Spectator | opens any `MenuProvider` directly | `PASS` |

- **Sneaking.** If `player.isSecondaryUseActive()` and either hand holds
  anything, block use is suppressed and the **held item is used instead**
  (both sides). A block in hand would be **placed**. Order otherwise:
  `state.useItemOn(item)` first, then `useWithoutItem` only for
  `TryEmptyHandInteraction` on the main hand, then the item's own use.
- **Block rules.** `ChestBlock.useWithoutItem` always returns `SUCCESS`; the
  menu provider is `null` when the chest is blocked (solid block above or a
  sitting cat). Ender Chest: blocked by a redstone conductor above. Shulker
  Box: needs room for the lid. `BaseContainerBlockEntity.canOpen` enforces
  the `lock` component and sends "container.isLocked".
- **Opening.** `ServerPlayer.openMenu` first closes any open non-inventory
  menu (`closeContainer` → sends `ClientboundContainerClosePacket`), then
  sends `ClientboundOpenScreenPacket` with a new container id.
- **Closing.** `handleContainerClose` ignores the container id and closes
  whatever is open. `AbstractContainerMenu.removed` returns the server's
  carried stack to the inventory (`placeItemBackInInventory`), or drops it
  if the player disconnected.
- **Validity.** Each tick, an open menu with `!stillValid` is closed.
  Block entities use reach + 4.0; chest vehicles use entity reach + 4.0.
  `handleContainerClick` ignores clicks whose container id is not current.
- **Client side of a switch.** `ClientboundContainerClosePacket` →
  `clientSideCloseContainer` (screen `null`); `ClientboundOpenScreenPacket` →
  `MenuScreens.create` (new screen). A late click for the old container id
  is ignored on both sides.

### 3.3 Entities (Verified)

- `MinecartChest.interact` opens its menu.
- `AbstractChestBoat.interact`: with room and **without** sneaking, the
  player **boards** the boat; the chest opens only while sneaking.
  Interactions also run leash/name-tag logic first.

### 3.4 Not verified here

Paper and plugin behavior (**Inferred**, §4.2); client reach values (4.5
survival, 5.0 creative block reach) are read through attributes at run time,
never hard-coded.

## 4. Client/server authority boundaries

### 4.1 Split [Proposed]

| Client (Unified) | Server (unchanged) |
| --- | --- |
| Finds candidate positions from its loaded world | Decides whether the container opens |
| Refuses unsafe moments (§6.2) | Validates reach, protection, locks, plugins |
| Sends one vanilla `useItemOn` per click | Closes the old menu, opens the new one |
| Shows the new screen only after `OpenScreen` | Owns every slot and the carried stack |

### 4.2 Paper, plugins, anti-cheat (Inferred; Open where marked)

- Paper fires `PlayerInteractEvent` for the same packet; claim and lock
  plugins cancel it as for a hand click. Nothing opens; tabs never bypass
  protection.
- Because the server checks neither aim nor sight, vanilla and Paper accept a
  tab click through walls within reach. Anti-cheat plugins may check aim and
  flag or kick (Inventory Tabs' README says it gives no guarantee). **Q-IT3**:
  require a client line-of-sight check (no rotation packets), or allow
  through-wall opening like vanilla's server.
- The proposal never sends look/rotation packets and never spoofs sneaking.

## 5. Supported container matrix [Proposed]

| Target | V1 | Reason |
| --- | --- | --- |
| Chest, trapped chest, double chests | **Yes** | Storage; Inventory Search screen |
| Barrel | **Yes** | Storage |
| Ender Chest | **Yes** | Storage; one tab per block, all show the same inventory |
| Shulker Box (placed, all colors) | **Yes** | Storage; lid-room rule is server-side |
| Copper chests (`CopperChestBlock`, `WeatheringCopperChestBlock`; Verified present in 26.3) | **Yes** (Proposed) | Chest subclasses; game test IT-T7 confirms they open as chests |
| Hopper, dispenser, dropper | Deferred (Q-IT2) | Mechanisms, not storage |
| Furnaces, smoker, blast furnace, crafter, brewing stand | Deferred | Workstations |
| Crafting table, anvil, etc. | **No** | No storage; items drop on close |
| Chest minecart | Deferred | Moves; entity packet |
| Chest boat / raft | **No in V1** | Non-sneak click **boards** it (§3.3) |
| Horses, llamas, villagers | **No** | Not storage, or side effects |
| Modded containers | **No** | No universal promise |

Screens that show tabs: `InventoryScreen`, `ContainerScreen`,
`ShulkerBoxScreen` — the Inventory Search set minus hoppers. Creative is
excluded.

## 6. Inventory-switching lifecycle [Proposed]

### 6.1 States

`IDLE → REQUESTED → (OPENED | FAILED) → IDLE`

1. **Click** on a tab (or key, §8.3) in `IDLE`.
2. **Pre-checks** (§6.2). Any failure: no packet, a short localized hint.
3. **Send** one `gameMode.useItemOn(MAIN_HAND, hit)`. The hit is the block
   center on the face nearest to the player's eye. The current screen
   **stays open**: the server closes it itself (§3.2). Unified never sends a
   close packet before the request, so a refusal leaves the player in the
   current container.
4. **REQUESTED**: further tab input is ignored, the target tab shows a busy
   state. Slot clicks still work and stay vanilla.
5. **OPENED** when `ClientboundOpenScreenPacket` builds a screen within the
   timeout; it becomes the active tab.
6. **FAILED** after 20 client ticks without an open screen (Q-IT5), on
   dimension change, disconnect, death or screen change by anything else.
   Nothing is retried.

The player tab (inventory) closes the container with vanilla's
`closeContainer()` then opens `InventoryScreen`, as pressing `E` and `E`
would.

### 6.2 Pre-checks (all must pass)

- cursor (`containerMenu.getCarried()`) is empty (Q-IT4);
- no Mouse Tweaks gesture or vanilla quick-craft drag in progress;
- the player is not sneaking (`isSecondaryUseActive()` false), because a
  sneaking use places or uses the held item (§3.2);
- the target is loaded, in the same level, still a supported block, and
  `isWithinBlockInteractionRange(pos, 0)` on the client;
- not spectator (Q-IT6);
- the state machine is `IDLE`.

Holding a block in hand while not sneaking is safe for supported targets
because their `useWithoutItem` consumes the action first (Verified, §3.2).
The residual risk is a target the client still sees but the server has
already replaced; the held item could then be used on the new block (**Risk
R1**).

## 7. Discovery and caching architecture [Proposed]

- **Source:** the client level's loaded block entities near the player, not
  a block-by-block cube. Iterate the chunks (at most 3×3 around the player)
  and their block-entity maps; keep supported types within reach. Ender
  Chests are block entities too.
- **When:** on screen open, then every 10 client ticks while a supported
  screen is open (Q-IT7), and immediately after a switch. Never per frame.
  Not running when no screen is open.
- **Identity during a session:** `BlockPos` of the block; a double chest uses
  the smaller of its two positions (`ChestBlock.getConnectedDirection`), so
  each double chest is one tab.
- **Removal or replacement:** a tab disappears at the next refresh when its
  block entity is gone, its type changes, or it leaves reach. If it is the
  active container, the server closes the menu by `stillValid`.
- **Display:** icon = the block's item; name = custom name if the client
  knows it (`Nameable`), else the block name; tooltip = name + distance;
  narration = "Tab N of M: name, selected/not selected".
- **Active tab:** the position from the last successful request, cleared on
  any screen not opened by a tab (the player opened it by hand: match the
  crosshair target at open time, best-effort, Inferred).
- **No contents.** Discovery reads positions, types and names only. It never
  reads `ShulkerSnapshots`, never stores slots, and its cache is in memory
  and dropped on screen close.

## 8. UI and keyboard design [Proposed]

### 8.1 Placement

> Superseded on 2026-12-01 by [§21.1–21.3](#21-ux-revision-and-experimental-status-2026-12-01).

- A row of 26×28-pixel tabs **above** the container, attached to its top
  edge, left-aligned at `leftPos`, using Minecraft's creative-tab style
  rendered from our own sprites (no copied textures).
- Space: `topPos` is 9 px for a double chest at 720p (Inventory Search §5.1).
  When `topPos < 24`, tabs move to a **vertical column on the left side**
  outside the image; when the recipe book is open on `InventoryScreen`, the
  column moves to the right side. If neither fits, tabs are hidden and only
  keyboard switching remains (Q-IT8).
- At most `floor(imageWidth / 28)` = 6 tabs per row; more → arrows page the
  row. Order: player tab first, then by distance, stable within the session
  (a refresh never reorders existing tabs; new ones append).
- No slot positions or layout are changed.

### 8.2 Inventory Search

Its field is in the title row (containers) and above the container
(inventory). Tabs above the container would overlap the inventory field: on
`InventoryScreen` the field moves into the row of tabs at its right end, or
tabs use the side column (Q-IT9). The query is cleared on switch (current
Inventory Search lifetime); preserving it is Q-IT10.

### 8.3 Keyboard

- **Q-IT1**: Tab / Shift+Tab is the common choice of all three mods, but
  vanilla screens use Tab for widget focus navigation and Inventory Search
  uses it inside its field. Proposal: **no default key** in V1; two unbound
  `KeyMapping`s (next / previous tab), consumed only when no text field is
  focused. Matching uses `KeyMapping.matches(KeyEvent)`, never raw GLFW
  codes.
- Tabs are focusable widgets with narration; Enter/Space on a focused tab
  activates it.

## 9. QoL integration

- **Inventory Search:** §8.2. Ctrl+F unchanged. Tabs never take key focus
  from the field.
- **Mouse Tweaks:** tab clicks are refused while a gesture is active
  (§6.2). Its wheel and shift handlers act only on slots, and tab areas are
  outside slots (Inferred, IT-T3). Mouse Tweaks needs a read-only
  "gesture active" query through the Core (feature isolation).
- **Shulker Preview / Target Info:** no interaction; no cache access.
- **Unified Settings:** one switch, Inventory category, LIVE (§11).
- **JEI / REI:** their side panels can overlap the left/right column
  fallback; Fabric's screen exclusion areas must be reported to them
  (IT-08). EMI had no 26.3 build when Inventory Search was written.

## 10. Performance strategy

**Not measured** (no prototype). Inferred cost: ≤9 chunk block-entity maps
per 10 ticks, typically tens of entries; one allocation of the tab list per
refresh; tab rendering is ≤8 sprites and items per frame. Screen switching
latency is one server round trip, the same as a hand click. A benchmark with
a 9×9×9 room of chests (≈700 block entities) is IT-T5, required before
approval of the refresh interval.

## 11. Configuration [Proposed]

| Key | Type | Default | Notes |
| --- | --- | --- | --- |
| `enabled` | switch | **On** [Approved 2026-11-30] | Q-IT11 decided by the PO |

No key mappings in V1 (§20.4). No radius setting (vanilla reach only), no tab
limit setting.

## 12. Compatibility

- **[Approved 2026-11-30]** If a known competitor is loaded (`inventorytabs`
  or `inventory_tabs`, §2), Inventory Tabs is off by default through the
  Core's conflict rule (CMP-2) and the settings screen names the mod. A
  player may still turn it on explicitly. No other inventory feature changes.
- Modded screens: only the three vanilla classes, exact class match (not
  subclasses) in V1.
- Plugin GUIs that use `ContainerScreen` (9×N menus) get tabs too; a click
  there behaves like walking away and right-clicking a chest. **Q-IT13**:
  hide tabs on 9×N screens whose menu was not opened from a known block.

## 13. Item and world safety

| Situation | Behavior |
| --- | --- |
| Item on cursor | Refused (Q-IT4); no packet |
| Drag / gesture active | Refused |
| Quick-move pending | Vanilla sends clicks synchronously; nothing pending client-side (Verified, `handleContainerInput`) |
| Previous open in flight | Refused (state machine) |
| Target disappears / out of reach | Tab removed; request not sent; if already sent, server refuses and current screen stays |
| Server rejects / plugin cancels | No `OpenScreen`; timeout → FAILED; current container stays open |
| Dimension change, death, disconnect | State reset; vanilla closes screens |
| Sneaking | Refused (would use the held item) |

No client-side inventory simulation, no fabricated screen. Nothing is written
to disk besides the switch in `config/qol_unified/`. Removing the mod
changes no world, block, inventory, registry or server state
([contract](../../architecture/vanilla-world-compatibility.md)).

## 14. Acceptance criteria [Proposed]

1. **IT-AC1** Tabs appear only on `InventoryScreen`, `ContainerScreen` and
   `ShulkerBoxScreen`, only when enabled, never in creative.
2. **IT-AC2** Every tab is a supported block entity within the client's
   block reach; a double chest is one tab.
3. **IT-AC3** A click sends exactly one `ServerboundUseItemOnPacket` and no
   close, look or shift packet.
4. **IT-AC4** A new screen appears only after the server's open packet.
5. **IT-AC5** Refused requests leave the current screen open and the
   inventory unchanged.
6. **IT-AC6** No packet with a cursor stack, during a drag, while sneaking,
   in spectator, or while a request is pending.
7. **IT-AC7** No item is lost, duplicated or dropped across 100 switches.
8. **IT-AC8** Discovery never runs per frame and never reads container
   contents.
9. **IT-AC9** No overlap with the Inventory Search field at GUI scales 2–4.
10. **IT-AC10** All text localized in `en_us` and `pt_br`.
11. **IT-AC11** Removing the mod leaves the world vanilla-loadable.

## 15. Automated test plan [Proposed]

- **Unit:** tab ordering stability; double-chest identity; pre-check
  decisions table; layout math (row vs. column fallback) for every screen
  size and scale.
- **Game tests:** IT-T1 click opens a chest on the integrated server; IT-T2
  locked chest (`lock` component) is refused and the old screen stays;
  IT-T3 Mouse Tweaks gesture blocks switching; IT-T4 cursor stack refusal;
  IT-T5 discovery cost with ≈700 chests; IT-T6 verify competitor mod ids from
  their JARs; IT-T7 a copper chest opens through a tab like a chest.

## 16. Manual QA plan

Cases IT-01 to IT-11 in the
[manual QA backlog](../../qa/pending-manual-tests.md#inventory-tabs-inventory_tabs-sa31-to-sa34--medium-priority),
Pending until the PO reports results.

## 17. Risks

- **R1** Server-side state differs from the client (block replaced): the held
  item is used on the new block. Mitigated by pre-checks; not eliminated.
- **R2** Anti-cheat aim checks flag through-wall clicks (Q-IT3).
- **R3** Screen flicker / mouse re-grab between the close and open packets
  (Inferred from §3.2; IT-04).
- **R4** Overlap with JEI/REI and Inventory Search on small screens.
- **R5** Servers that forbid such mods (Q-F4).

## 18. Open Product Owner questions

V1 implements the proposed answer of every question still open here; changing
an answer is a later change.

| ID | Question |
| --- | --- |
| Q-IT1 | Default keys: none (proposed), or Tab / Shift+Tab? V1 ships no key mappings at all (§20.4). |
| Q-IT2 | Include hoppers, dispensers, droppers in V1? |
| Q-IT3 | Require client line of sight, or allow through-wall within reach? |
| Q-IT4 | Refuse with a cursor stack (proposed), or carry it across? |
| Q-IT5 | Request timeout: 20 ticks? |
| Q-IT6 | Spectator: hide tabs (proposed)? |
| Q-IT7 | Refresh interval: 10 ticks? |
| Q-IT8 | Fallback order: above → left/right column → hidden? |
| Q-IT9 | Inventory Search field position on `InventoryScreen` with tabs. |
| Q-IT10 | Clear (proposed) or keep the search query across tabs? |
| Q-IT11 | ~~Default off or on?~~ **[Approved 2026-11-30]** On. |
| Q-IT12 | ~~Disable when a competing tabs mod is present?~~ **[Approved 2026-11-30]** Off by default through the conflict rule (§12). |
| Q-IT13 | Show tabs on plugin 9×N GUIs? |
| Q-IT14 | Chest minecarts in V1 or later? |

## 19. Recommended V1 scope

Chests (single, double, trapped), barrels, Ender Chests and placed Shulker
Boxes; tabs on the inventory, chest-type and Shulker Box screens; a row above
with a side-column fallback; vanilla `useItemOn` only; refusal on cursor
stack, drag, sneaking, spectator or pending request; no default key; off by
default; one switch. Entities, workstations and modded containers wait for a
later version.

## 20. V1 implementation record (2026-11-30)

### 20.1 Scope built

| Target | V1 | Notes |
| --- | --- | --- |
| Chest, trapped chest, double chests | **Supported** | One tab per double chest (smaller position) |
| Copper chests (all oxidation and waxed states) | **Supported** | Share `ChestBlockEntity`; game test opens one through a tab |
| Barrel | **Supported** | |
| Ender Chest | **Supported** | One tab per block; all show the player's one Ender inventory |
| Shulker Box (placed) | **Supported** | |
| Hopper, dispenser, dropper, crafter | Deferred | Q-IT2 |
| Furnaces, smoker, blast furnace, brewing stand | Deferred | Workstations |
| Chest minecart | Deferred | Q-IT14; entity packet |
| Chest boat / raft, horses, llamas, villagers | Unsupported | Boarding / side effects (§3.3) |
| Crafting table, anvil and other workstations | Unsupported | No storage |
| Modded containers and modded screen subclasses | Unsupported | Exact vanilla screen classes only |

Screens: exact `InventoryScreen`, `ContainerScreen`, `ShulkerBoxScreen`. A
container screen gets tabs only when it was opened from a known block: the
block a tab requested, else the supported block under the crosshair when the
screen opened. A chest minecart or a plugin menu (Q-IT13) therefore shows no
tabs. Creative: no player tab (its inventory is another screen); spectator:
no tabs (Q-IT6).

### 20.2 Mechanism (Verified by the game test)

Code: `client/common/src/main/java/unified/qol/feature/inventorytabs/`.

- **Discovery** (`TabDiscovery`): block entities of the loaded chunks that
  cover the player's reach, kept when `isWithinBlockInteractionRange(pos, 0)`
  on the client. Runs on screen open and every 10 client ticks while a
  supported screen is open (Q-IT7), never per frame and never without a screen.
  Reads positions, block types and custom names only. The tab list lives in
  the screen object and is dropped with it; a level change drops it with the
  screen. Order: player tab, then by distance; a refresh keeps existing tabs in
  place and appends new ones.
- **Request** (`TabSwitcher`): one `MultiPlayerGameMode.useItemOn(MAIN_HAND,
  hit at the block center, face toward the eye)` per click, on the reachable
  half of a double chest. No close, look, rotation or shift packet. The
  current screen stays open; the server's own close and open packets replace
  it. One request at a time; the state clears when a container screen opens,
  after 20 ticks (Q-IT5), on level change or disconnect. Nothing is retried.
- **Player tab**: `LocalPlayer.closeContainer()` (vanilla close packet) then
  the client-only `InventoryScreen`, as Escape then E.
- **Pre-checks**, all before any packet: no request pending; not spectator;
  empty cursor (Q-IT4); no vanilla quick-craft drag and no second mouse button
  held (a Mouse Tweaks gesture needs a cursor stack or Shift, both refused);
  Shift not held and not sneaking; the target re-found in reach. A refusal
  shows its reason in the tab's tooltip.

### 20.3 Safety results (game test `runGameTestInventorytabs`)

- Each switch: client and server open menus match (class and slot count) and
  their contents match slot by slot.
- 30 switches through a double chest, barrel, Shulker Box, copper chest and
  chest: stone in every test container, the Ender inventory, the player's
  inventory and cursor, counted on the server, unchanged.
- Cursor stack and Shift: no request is sent (request counter unchanged); the
  current container stays open. Two presses in one tick send one request.
- **Locked chest (finding, differs from the §6.1 proposal):** the request is
  sent (the lock is server-only data). Vanilla's `ServerPlayer.openMenu`
  closes the open container *before* the lock check, so the player ends with
  **no screen** open (client and server agree: `InventoryMenu`). No item
  moves. The same applies to any server-side refusal that happens after the
  close; refusals before it (blocked chest lid, out of server reach, plugin
  cancelling the interaction) leave the current screen open. IT-03 is
  updated accordingly.
- Removed and replaced blocks and walking out of reach update the tabs at the
  next refresh.

### 20.4 UI

- 22 px tabs drawn with fills in the container's greys (no copied textures);
  the selected tab joins the container edge like a creative tab. Icons are the
  block's item; the player tab is a player head named "Inventory".
- Placement (`TabLayout`, unit-tested): a row above the container when it fits
  every tab; otherwise the side with most room (above, left, right; left is
  skipped while the recipe book is open); hidden when fewer than two slots fit.
  The row ends before any other visible widget in the band above the
  container (the Inventory Search field on the player inventory), so tabs never
  overlap it. Tabs never cover the container or a slot. Overflow: the last slot
  becomes a "›" page button.
- Keyboard: tabs are focusable widgets (Tab navigation, Enter/Space) with
  narration "Tab N of M: name, selected". The next/previous key mappings of
  §8.3 are **deferred** (Q-IT1).
- Inventory Search: its field keeps its place; Ctrl+F still focuses it with
  tabs on screen; a switch opens a new screen, so the query resets as the
  current Inventory Search rule says (Q-IT10 proposal).
- KI-IS1 is **not fixed**. Tabs do not add to it: on a chest the row sits
  above the container, left-aligned, outside the title row where the search
  field and Inventory Profiles Next's buttons are. Whether Inventory Profiles
  Next draws buttons in the band above the container is not verified (IT-06).
- JEI / REI / EMI exclusion areas: see
  [recipe viewers](#tab-placement-and-recipe-viewers-q-sa32-3) (RV3).

### 20.5 Performance (game test, development client, integrated server)

| Measure | Result |
| --- | --- |
| Discovery, 3,267 barrels in the scanned chunks, 106 tabs in reach | median 187–230 µs, worst 670–690 µs (two runs), every 10 ticks |
| Layout (every tick) | about 5 µs |
| Click to new screen, 30 switches | mean 6.6 ticks measured by the test, which includes 4 ticks of its own waits; the switch itself is one server round trip |
| Idle cost without a supported screen | none: no discovery, one null check per client tick |

### 20.6 Remaining limitations

- Through-wall opening within reach is possible, as with vanilla's server
  (Q-IT3); anti-cheat plugins may flag it (R2).
- Risk R1 (the server's block differs from the client's) is mitigated, not
  eliminated.
- Custom container names show only when the client knows them.
- GUI scale 4 could not be reached in a 1280×720 window (the game caps it at
  3); larger scales were not tested automatically.

## 21. UX revision and experimental status (2026-12-01)

Under the PO's brief of 2026-12-01, after a manual look on Windows 11 showed a
column beside a large chest, a row above a Shulker Box, and an order that
changed with the open container. This section **replaces** the placement and
order rules of §8.1 and §20.4.

### 21.1 Placement [Approved 2026-12-01]

- Always **one horizontal row attached to the container's top edge**,
  left-aligned at `leftPos`, for every supported screen (player inventory,
  single and large chests, barrels, Ender Chests, Shulker Boxes). Never a side
  column, whatever the space.
- Tabs are 22 × 22 px; when the space above the container is 18–21 px they
  are 22 × 18 (compact). Below 18 px the tabs are **hidden**: for example a
  large chest in an 854×480 window at GUI scale 2, or 1280×720 at GUI scale 3
  (`topPos` 9). Nothing is ever drawn over the container, its title or
  another widget.
- The row ends before the first other visible widget in the band above the
  container (Inventory Search's field on the player inventory). On the player
  inventory at GUI scale 2 this leaves three slots, so the row pages one tab
  at a time (known limitation; see Q-IT15).
- Slots, container size and vanilla widgets never move.

### 21.2 Order [Approved 2026-12-01]

- The player tab first (not in creative), then containers by **world
  position** of their canonical key: X, then Z, then Y (`TabOrder.POSITION`).
  A double chest's key is its smaller half (`BlockPos` order), the same from
  either half. Discovery reads only the player's level, so the dimension is
  implicit.
- Never by distance, active container, discovery or hash order, or recency.
  The same set of containers has the same order on every screen; a container
  that leaves or joins the set does not move the others.

### 21.3 Pagination

- With more tabs than slots, the first slot is **‹ Previous** and the last is
  **› Next**; the slots between show the tabs of one page in logical order.
  Previous is inactive on the first page and Next on the last (no wrapping).
  The last page may hold fewer tabs; Next stays at the row's end.
- A new screen keeps the page the previous screen showed when it contains the
  new screen's tab; otherwise it shows the page holding that tab. Paging
  never reorders tabs.

### 21.4 Settings comparison

`InventoryTabsComparison`, in the shared comparison row like Food HUD:
"Vanilla" shows a schematic chest screen without tabs; "QoL ON" shows the
same screen with five tabs above it (player inventory, the selected chest
joined to the container, a barrel, an Ender Chest, a Shulker Box). Drawn with
fills and the game's item icons (icons appear once a world is loaded; before
that each tab shows a colored mark). An illustration only; it reads nothing
from the world.

### 21.5 Experimental [Approved 2026-12-01]

Inventory Tabs is classified **EXPERIMENTAL**
([integration §23](../../architecture/unified-settings-integration.md#23-experimental-features-library-130-contract-12-implemented-2026-12-01)).
It runs only while Home's "Enable experimental features" is Yes (default No)
and its own switch is ON. Its stored choice is preserved; with the gate OFF
the switch is locked and the panel explains why. Turning the gate OFF hides
the tabs of an open screen at once and clears any pending request.

### 21.6 Validation (2026-12-01)

- Unit (`InventoryTabsLogicTest`): row above for every container size,
  compact and hidden thresholds, Previous/Next capacity, remembered page,
  position order (independent of discovery order and of removals).
- Game test `runGameTestInventorytabs`: identical order on the chest, large
  chest, barrel and Shulker Box screens, row above each with the active tab
  visible and selected; player inventory row above; 106 tabs paged, Next and
  Previous move one page and never reorder; item totals and client/server
  menus unchanged; gate OFF hides tabs on an open screen. Discovery with
  3,267 barrels: median 329 µs, worst 494 µs.
- Inventory Search regression game test passes.

### 21.7 Open questions

- **Q-IT15 [Open]:** On the player inventory the search field leaves room for
  one tab per page. Narrower tabs, moving the field, or accept?
- **Q-IT16 [Open]:** Large chests at small sizes (`topPos` < 18) show no
  tabs. Accept, or allow a different compact form?

### 21.8 Pending layout work (registered 2026-12-01)

The PO's direction of 2026-12-01 gives tabs a dedicated row **above**
Inventory Search, which moves to its own row above the vanilla inventory
(backlog [BL-IT1 to BL-IT3](../../development/technical-backlog.md#a1-inventory-tabs-layout)).
The coordinated layout is investigated in the
[modular inventory GUI discovery](../../discovery/modular-inventory-gui.md)
and proposed in [modular-inventory-gui-v1](modular-inventory-gui-v1.md).
Horizontal placement, the position order and server-authoritative switching
stay as approved above. Not implemented.

## 22. Modular layout integration (MG3, 2026-12-02)

Implemented under the PO's MG3 brief of 2026-12-02; details in
[modular-inventory-gui-v1 §18](modular-inventory-gui-v1.md#18-mg3-implementation-record-shared-snapshot-and-inventory-tabs-2026-12-02).
**Supersedes the row-end rule of §21.1** ("the row ends before the first other
visible widget"); the rest of §21 stands.

- The tabs row is Inventory Tabs' contribution `qol.inventory_tabs` (order
  100, priority 20, 22 / 18 px, the container's width) to the shared
  inventory layout. Its visibility is the runtime eligibility: feature
  active (switch, experimental gate, competing-mod default) and at least one
  other container. When not eligible it reserves no space.
- With Inventory Search on, the order is **Tabs → Search → container**
  (BL-IT1). Tabs alone sit directly above the container.
- Capacity comes from the allocated width: 7 slots on every vanilla screen
  (the player inventory now shows Previous, 5 tabs and Next instead of one
  tab; Q-IT15 improves but stays [Open] for the PO).
- Compact (22 × 18) when the coordinator compacts the row; hidden when it
  collapses it. Never beside the container.
- After a resize or GUI scale change the page is kept; if capacity changed,
  the same first tab stays in view and the active tab stays visible
  (`TabLayout.repage`).
- The selected tab joins the container only when no row is in between
  (Q-GUI4 still [Open]).
- Switching, refusals, request lifecycle, discovery and order are unchanged.

## SA3.1 — Shulker Access tabs [Approved direction, PO 2026-12-16]

Planned between SA3 and SA4. Implementation requires a separate brief.
This supersedes nearby world-container navigation as a release goal.
**Definitive replacement [Approved 2026-12-17, PO].** At SA3.1 remove
nearby-container navigation entirely, including experimental mode, obsolete
settings, compatibility rules, documentation and tests. Migrate existing
configuration through the established migration architecture. Update the
feature description and retain the identity where appropriate. Until then
REL1 packaging exclusions remain in force.

Order direct boxes by parent storage position. Exclude player inventory
boxes from tabs. Selecting a box replaces the parent grid with its 9×3
grid, keeping the complete tab strip, inventory and hotbar visible and
usable. No side panel or second grid. The first tab restores the parent
grid. Show actual item appearance, custom name and search quantities.
Keep the original menu authoritative and invalidate pending access as
well as the tab on source change. No client prediction. For player boxes
use preview scroll, extraction and insertion with existing modifiers and
Inventory Mouse Tweaks compatibility. Both presentations use the same
engine and preserve read-only Preview without qualified storage or access.

- Use the modular GUI coordinator. The first tab is the open parent.
  Add one tab per supported box directly in its storage slots. Keep
  bundle-like quick access for boxes in the player's own inventory.
- Show each box icon, representative item, full Item Tooltip, Shulker
  Preview and both existing capacity bars. Hovering a parent box offers
  a compact button that selects its tab.
- Selecting a tab shows its contents. Inventory Search highlights internal
  matches and counts each result once across the parent and tab.
- Use only Shulker Access transactions. Bind tabs to authoritative source
  validity. Moving, removing or replacing the box invalidates the binding.
  Never retarget an outstanding operation. Without authorization retain
  read-only behavior. No simulated vanilla clicks, remote world-container
  access or separate transaction engine.

## SA3.1 implementation 2026-12-17

Brief: SA3.1 (PO, 2026-12-17). Implements the approved direction above on
Fabric 26.3 and 26.4. Identity unchanged (`inventory_tabs`, Inventory,
LIVE, on by default, EXPERIMENTAL behind the global gate). Release
classification unchanged: Development-only for REL1 (release plan §4.1).

### Behavior

- **Screens.** Vanilla's exact `ContainerScreen` with a 3- or 6-row chest
  menu: single, trapped and double chests, barrels and Ender Chests. The
  player inventory, Shulker Box screens and modded subclasses get no tabs.
- **Tabs.** The first tab is the open parent (its block's icon, the screen
  title). Then one tab per Shulker Box stored directly in the parent's
  storage, in storage-slot order. Boxes in the player's inventory get no
  tab. No row without a box. Box tabs show the box as vanilla draws the
  stack (color, custom name, Shulker Preview's representative item, both
  capacity bars) and its full item tooltip.
- **Layout.** The coordinator row (order 100, above Inventory Search). The
  parent stays pinned in the first slot. The box tabs page with Previous and
  Next in the rest of the row. A paged row needs four slots. Where the row
  does not fit, it is hidden and any shown box returns to the parent.
- **Selecting a box** shows its 27 cells at the parent's first 27 slot
  positions. A double chest's other three rows are blanked. The player's
  inventory and hotbar stay usable. The first tab or Escape returns to the
  parent (a second Escape closes the menu). No other menu is opened.
- **Quick access.** Hovering a parent box with an empty cursor shows an
  8 × 8 tab button in the slot's top-right corner. A left press selects the
  box's tab without moving it; the rest of the slot stays vanilla's.
- **Player inventory boxes** keep Shulker Access quick access: Alt + wheel
  selection in Shulker Preview (or the compact indicator with Preview off),
  Alt + click extract, Alt + right-click insert. The floating panel is now
  opt-in (Shulker Access §SA3.1).

### Input routing and hidden slots

`ContainerViews` (core) holds the shown view. While it is shown,
`SlotHiddenMixin` makes `Slot.isActive()` false for exactly the client's
parent storage slot objects. Both slot eras gate drawing, hovering,
tooltips and hit testing on it (26.3 screen lookup, 26.4
slot widgets; verified in the 26.3 and 26.4 bytecode). Inventory Search,
Inventory Mouse Tweaks and Inventory Sort already skip inactive slots.
Inventory Search still counts them (`ContainerViews.counted`).

Shulker Access's early listener handles presses first. With access, every
press inside the parent region belongs to the box (§10.3 panel click
semantics), and Shift + left-click on a player stack quick-moves it into
the shown box. Without access, the core guard (phase
`qol_unified:container_view`, before Mouse Tweaks, Inventory Sort and
vanilla) consumes presses, drags, releases and wheel inside the region and
Shift + clicks on player stacks, and shows
`qol_unified.inventory_tabs.read_only`. Vanilla's double-click collection
is cancelled while a box is shown, so it cannot gather from hidden slots.

### Transaction and observation safety

Only the Shulker Access engine writes, with schema 2 on dedicated Fabric
and schema 1 on the integrated host. A tab is a presentation of one source
stack object. When vanilla synchronizes another object into the source
slot, the view returns to the parent. The one exception is a resync this
player's own Shulker Access request explains: a write or a schema 2
observation in flight, or its answer with no state change since. A schema 2
observation resynchronizes the whole menu, so without this exception every
dedicated-server view would close itself (found by `SA3-TCP`). This is
presentation only: the server binds every token to its exact source. Pending client state is per menu and per slot, so an
outstanding operation is never redirected. Vanilla sends nothing for an
identical replacement, so the view cannot see it. The server's token is
bound to the replaced stack and answers `STALE`, and only a new gesture
acts on the new box (AT2-TABS).

### Inventory Search

The parent session keeps one total. Hidden slots stay in the index, so
showing a box never changes the count or counts a box twice. A box tab
with internal matches gets a turquoise edge. Its tooltip shows the box's
own match count (Shulker Preview's label), and the shown cells carry the
usual marks. Direct, internal and partial semantics are unchanged (US2.3).

### Configuration

The old feature had no setting besides its switch. The identity and the
stored switch are kept, so no schema migration is needed. Unknown keys from
older builds are preserved as the configuration contract requires. The
competitor conflict rules (§12) were removed with the nearby behavior.

### Acceptance

`AT2-TABS` (integrated host, Fast feature `inventory_tabs`) and the
`SA3-TCP` tab segment (dedicated Fabric over TCP). Cases:

| Id | Check |
| --- | --- |
| IT-SA31-01 | Parent first, storage order, no tab for player boxes, custom name |
| IT-SA31-02 | Hidden parent slots: inactive, no key, wheel or click effect, blanked double-chest rows (SA3.2: compact layout instead of blanked rows) |
| IT-SA31-03 | Extract, insert, swap, quick move out and in through the view with exact authoritative conservation |
| IT-SA31-04 | Quick-access button selects without moving the box |
| IT-SA31-05 | Escape and the parent tab return; a second Escape closes |
| IT-SA31-06 | Removal returns to the parent; identical replacement refused `STALE`, then a fresh gesture |
| IT-SA31-07 | Search: stable parent total, marked tab, marked cells |
| IT-SA31-08 | 54 boxes in a double chest, paging, parent reachable; barrel and Ender Chest; GUI scales; Portuguese |
| IT-SA31-09 | Dedicated TCP: tab view operations, external replacement, revocation while shown (read-only, nothing sent) |

### Limitations

- At 1280 × 720 with GUI scale 3 or 4 there is no room above a double
  chest, so the row is hidden and no box can be shown there. (Superseded
  by SA3.2: a column on the container's left.)
- The double chest's title stays "Large Chest" while a box is shown; the
  selected tab names the box.
- The quick-access button covers the top-right 8 × 8 pixels of a parent
  box's slot while hovered with an empty cursor.
- An identical external replacement is invisible to the client (above).

### Open questions

- **Q-SA31-1 [Approved 2026-12-17, PO, SA3.2 brief]:** keep the two-stage
  Escape: the first returns to the parent, the second closes (SA3.2 below).
- **Q-SA31-2 [Open]:** the Shulker Access panel now defaults to off
  (`shulker_access.panel`), so it no longer competes with the tabs. Stored
  choices are kept. Confirm the new default.
- **Q-SA31-3 [Open]:** the stored Inventory Tabs switch is kept across the
  behavior change, with no reset or migration notice. Confirm.
- **Q-SA31-4 [Open]:** the competitor conflict rules (§12) were removed with
  nearby navigation. Should another inventory-tab mod still be detected?
- **Q-SA31-5 [Open]:** the release classification is unchanged
  (EXPERIMENTAL; Development-only for REL1 by §4.1, whose artifact exclusion
  has not landed yet). Does SA3.1 change it?

Evidence and remaining limits: [SA3 audit](../../qa/sa3.md#sa31-inventory-tabs).

## SA3.2 interaction safety and UI refinement 2026-12-17

PO brief "Shulker Access Interaction Safety & UI Refinement" (2026-12-17),
after the PO's partial manual review of SA3.1. The review found two defects
and requested UI refinements. The SA3.1 manual review stays **partial**:
the cases below need the PO's new check (see the
[manual QA backlog](../../qa/pending-manual-tests.md)).

### Defects and root causes

1. **Hidden-parent input leakage (critical).** On a real Paper server, with
   Shift held and a left drag across the shown cells, items moved from the
   hidden parent into the player's inventory.
   - Root cause (verified from the PO's instance, read only): the instance
     also loads InventoryProfilesNext 2.3.9 (libIPN 6.10.0). Its swipe
     handler runs from its own global mouse hook, not from screen events. It
     walks `menu.slots`, hit-tests each slot's stored position against the
     cursor path and sends Shift + clicks through the game's
     `handleContainerInput`. It never asks `Slot.isActive()`.
   - SA3.1 hid parent slots only through `isActive()` and screen events.
     The hidden slots kept their positions under the shown cells, so the
     swipe found them and quick-moved their stacks.
   - On Shift alone the same mod also quick-moves the focused player stack.
     Vanilla routes that into the hidden parent, which also changed the
     parent behind the view.
2. **Selected tab and displayed inventory out of step (integrated Fabric).**
   After an extraction, a Shift + click insertion could show the parent
   while the box tab still looked selected, with flicker. Three causes:
   - the view closed whenever the shown box's stack object changed without
     a matching state id. Any extra synchronization (a full resync, another
     mod's click) did that, although it was still the same box;
   - a tab's "selected" look was cached per tick, and a tab clicked with the
     mouse kept the keyboard-focus outline, so it still looked selected;
   - the pending overlay covered the whole grid on every round trip.

### Routing and guarantees

Hidden parent slots can never become interaction targets. Four independent
layers, each sufficient for its path:

| Layer | Path covered |
| --- | --- |
| `isActive()` false (SA3.1) | Vanilla hover, hit testing, rendering, Mouse Tweaks (checks it) |
| Hidden slots moved out of the screen while shown | Any code that hit-tests `menu.slots` by position (the swipe above) |
| `handleContainerInput` guard (`ContainerInputGuardMixin`) | Every container input on the open menu: a hidden slot index, any `QUICK_MOVE` (it could route into the hidden storage) and any `PICKUP_ALL` (it gathers from every slot). Dropped before client prediction, so the client never desyncs |
| Click packet guard (`ContainerClickPacketGuardMixin`) | A click packet built without the game's click handling: the same rules, plus a changed-slot entry for a hidden slot |

- Screen-event input over the shown cells is consumed in
  `ContainerViews`. A supported gesture goes to the Shulker Access engine.
  Anything else (Shift + click on a player stack, drags, double-click,
  wheel, number keys, drop, offhand) is consumed and explained. It never
  falls through to vanilla parent handling.
- Shift + click on a player stack while a box is shown is Shulker Access'
  quick move into the box (writable), or a refusal (read-only).
- The player's inventory stays usable: plain clicks and drags among the
  player's own slots go through vanilla.
- Every container click packet sent while a box is shown is recorded for
  tests, and blocked inputs and packets are counted and logged with the
  feature id.
- Nothing changes on the server side: no transaction engine, no new
  operation, no change to schema 2, validation or the transactional
  storage whitelist.

### Presentation state

The selected tab, the shown inventory, the input target and the layout
derive from one state, the active view in `ContainerViews`. Tab buttons ask
it on every frame instead of caching a flag.

- A successful operation or an ordinary synchronization never resets the
  view. When the shown stack object changes, the view stays on it if it is
  still the same Shulker Box: same item, and the same components apart from
  its contents.
- An unexplained change still drops the observation token, so the next
  gesture observes again. The stale and identical-replacement protection is
  unchanged.
- The view returns to the parent, and selects the parent tab, only when the
  box is removed, replaced by another item, or the menu changes.
- Keyboard focus is drawn only after keyboard navigation.
- No optimistic change. While a request is pending the cells stay as they
  are, dimmed slightly only after 300 ms. The parent is never drawn in
  between.

### Escape [Approved 2026-12-17, PO]

The first Escape from a box returns to the parent and selects its tab. The
second closes through vanilla, which returns a carried stack. Escape on the
parent closes at once.

### Compact layout

- A double chest's parent tab keeps the 54-slot layout. A box tab draws the
  27-cell layout: the screen draws 3 rows with its own background code, and
  the image, inventory label and player slots move up by the 3 rows.
- The compact image is centred where vanilla centres (and draws) a single
  chest. The screen is then laid out again exactly as on a window resize,
  so the tabs, search field and sort controls follow the image. This is
  queued to the start of the next frame, before it is drawn.
- The parent tab restores every position exactly. Hit testing, hover,
  tooltips and input follow the moved slots (26.4 rebuilds its slot widgets
  after each change).
- Presentation only: the server menu, slot ids and validation are
  untouched, and no gray rectangle hides unused space. Container textures
  from resource packs keep working (the background is still the screen's
  own).
- When no row fits above the container (a double chest at GUI scale 3 in a
  1280 × 720 window), the tabs form a column on its left, parent first,
  with the same paging. They are hidden only when neither fits.

### Inventory Sort controls

The two large buttons ("Sort bag" / "Sort storage"; pt_br "Mochila" /
"Recipiente") and the layout row they reserved are removed.

- They are replaced by small icon controls inside the container image, at
  the right end of the title row (storage) and of the inventory label row
  (player).
- Their tooltips name the action. The consent control for server sorting
  is the same kind of icon.
- Settings, shortcuts and sorting behavior are unchanged.
- While a box is shown, the storage control is not offered and the storage
  shortcut does nothing: the hidden parent is never sorted. Transactional
  box sorting stays out of scope.

### Read-only presentation

The long HUD message is replaced by a lock at the right end of the title
row.

- Hovering the lock shows a localized tooltip with the reason: the server
  does not allow it, the container's storage is not supported, or Shulker
  Access is off.
- An attempted change flashes the lock and shows the reason next to the
  cursor for 1.5 s.
- A gesture that is unavailable while a box is shown (for example Shift +
  click on a player stack while read-only) says so.
- Paper stays read-only until SA4, and Lithium-backed storage stays
  read-only.

### Acceptance

| Id | Check | Case |
| --- | --- | --- |
| IT-SA32-01 | Hidden slots inactive and out of the screen; no slot under any shown cell; keys and wheel inert | AT2-TABS |
| IT-SA32-02 | Read-only and writable leakage: real Shift + left drag across the cells and from a player slot, right drag, double-click, a geometric swipe over `menu.slots`, every input aimed at hidden slots, a raw click packet; the parent exactly unchanged, no click packet for a hidden slot, every item conserved | AT2-TABS |
| IT-SA32-03 | Shift + click insertion from the hotbar and the main inventory, extraction, consecutive clicks, a full resync, tab switches, partial, refused and full insertion; the selected box shown on every frame | AT2-TABS |
| IT-SA32-04 | First Escape selects and shows the parent tab, second closes; the cursor is returned | AT2-TABS |
| IT-SA32-05 | 54 ↔ 27 layout switch, real hitboxes after each change, a real click on a moved player slot, exact restore; GUI scales 2 and 3 (side column), container texture resource pack | AT2-TABS |
| IT-SA32-06 | Sort controls compact and inside the image; storage sorting unavailable while a box is shown, parent unchanged | AT2-TABS |
| IT-SA32-07 | Real Paper 26.3, read-only: the PO's gestures and the swipe leave the parent chest exactly unchanged on the server; no Shulker Access request; lock shown; two-stage Escape | SA32-PAPER |
| IT-SA32-08 | Dedicated Fabric TCP: Shift + click extraction and insertion keep the view after synchronization; Shift + drag writable and after revocation; no click packet for a hidden slot | SA3-TCP |

### Limitations and open questions

- **Q-SA32-1 [Open]:** compact sort control placement (title row and
  inventory label row, right end) and the icon glyphs are an implementation
  choice. Confirm or adjust.
- **Q-SA32-2 [Open]:** InventoryProfilesNext is not loaded in automated
  tests (a test-only third-party mod needs approval). The tests reproduce
  its mechanism instead, with a geometric swipe and direct inputs. Approve
  test-only use, or add explicit compatibility detection?
- **Q-SA32-3 [Open]:** the side column can meet a recipe viewer's panel on
  the left. Accept, or prefer hiding the tabs there?
- **Q-SA32-4 [Open]:** the double chest's title stays "Large Chest" in the
  compact view.
- **Q-SA32-5 [Open]:** the view now survives a change of the shown stack
  object when it is still the same box (same item and components apart
  from contents). Confirm these semantics; any unexplained change still
  drops the token.
- Mouse Tweaks' wheel transfer and Shift + drag onto shown cells are
  consumed (not supported as Shulker Access operations in V1).

Evidence: [SA3 audit](../../qa/sa3.md#sa32-interaction-safety-and-ui-refinement).

## SA3.3 feature integration and availability 2026-12-17

PO brief SA3.3, 2026-12-17. Inventory Tabs becomes a Shulker Access
feature: the tabs exist only where the server offers interactive Shulker
Access, and they name what they show. Inventory Sort leaves every
distributed client, and Unified Mouse Tweaks works over a shown box.

### PO directions recorded 2026-12-17

These answer the SA3.2 questions. They are PO directions from the SA3.3
brief:

- **Q-SA32-1:** Inventory Sort stays suspended and is excluded from every
  distributed client (see [Inventory Sort exclusion](#inventory-sort-exclusion)).
- **Q-SA32-2:** InventoryProfilesNext may be a pinned, test-only
  dependency: official artifacts, verified hashes, never redistributed.
- **Q-SA32-3:** prefer adaptive tab placement that avoids recipe-viewer
  panels. No new recipe-viewer milestone.
- **Q-SA32-4:** titles represent the inventory that is displayed.
- **Q-SA32-5:** the selected box stays open across content updates and
  resynchronization while its identity and authorization hold.

### Names

- **Parent tab.** The tooltip and accessible name are the container's
  actual title, not a generic label. The "(container)" / "(contêiner)" text
  is gone.
  - A custom name (anvil) or a server-provided title is kept with its
    formatting.
  - An unnamed container shows vanilla's localized name: "Chest", "Large
    Chest", "Barrel", "Ender Chest", and their pt_br equivalents from the
    game's own language files.
  - Vanilla titles a trapped chest "Chest". The tab names it after the block
    the player opened, vanilla's "Trapped Chest" item name.
  - No catalog of vanilla names is duplicated. Names come from the game's
    loaded language and resource packs.
  - Raw registry ids appear only when nothing readable exists.
- **Screen title.** While a box tab is selected, the inventory title is the
  box's name: its custom name, otherwise vanilla's own Shulker Box screen
  title (`container.shulkerBox`, so packs apply). Returning to the parent
  restores the parent's title, slots and layout.
- **Invisible titles (BUG-TI-02.2).**
  - A resource pack may blank a title on purpose when its art draws the
    name. The screen then keeps the pack's blank title.
  - The parent tab stays readable. It uses the Target Info fallback
    (`TranslationRecovery`, moved to `unified.qol.core.text` so both
    features share it), then the opened block's name.
  - Vanilla translations are not changed globally.
  - Turning the pack off (a resource reload) brings the plain titles back.

### Availability

Tabs and the quick button exist only while interactive Shulker Access is
confirmed for the open parent.

- **No lone parent tab.** A parent with no eligible box shows no tabs at
  all.
- **Ineligible boxes get no tab.** A box the server refused as a source has
  none either.
- **Shulker Preview is unaffected** wherever tabs are hidden.

The authority is the server's answer, not the presence of Unified Server:

- **Pending.** On the first eligible box the client asks for an observation
  (one per menu). Until it is answered, availability is pending and nothing
  is shown.
  - **[Proposed 2027-01-01] `BUSY` is not an answer about the parent.** The
    server refused the observation before reading it. The client asks again
    after 50, 100, 200, then 400 ms, at most four times per menu (the SA4.1
    bounds of a gesture step). An observation writes nothing. No other
    answer is retried. Without this, one `BUSY` hides the tabs until the
    container is opened again.
- **Confirmed.** An OK answer confirms the parent. Confirmation is sticky
  for that menu, so an ordinary transaction, a STALE answer or a resync
  never makes the tabs flicker.
- **Refused.** DENIED or UNAVAILABLE, or INVALID for the parent (for
  example unqualified storage), refuses the parent for that menu.

| Condition | Tabs and quick button | Shulker Preview |
| --- | --- | --- |
| Interactive Shulker Access confirmed, eligible boxes | shown | available |
| Pending first observation | hidden until confirmed | available |
| No capability (vanilla server) | hidden | available |
| Insufficient schema (schema 1 multiplayer) | hidden | available |
| Server policy off (`providers.shulker_access false`) | hidden | available |
| Player not authorized | hidden | available |
| Unsupported or unqualified storage (Lithium's stack list) | hidden (INVALID parent) | available |
| Shulker Access off on the client | hidden | available |
| Inventory Tabs off | hidden | available |
| No eligible box in the parent | hidden (no lone parent tab) | available |
| Paper without SA4 | hidden | available |

**Revocation while a box is shown** (policy off, permission removed, a
fault or the feature turned off):

- Operations stop: the gesture engine and every queued step are dropped.
- A pending transaction completes or expires through the ordinary
  request path. Nothing is replayed.
- The view returns to the parent's own slots, layout and title, and the
  tabs are removed.
- The overlay shows `qol_unified.inventory_tabs.unavailable` once.

The read-only presentation from SA3.2 is kept internally, as a defence in
depth that no release path reaches. A development switch
(`presentWithoutAccessForDevelopment`) lets the leakage tests keep
exercising it.

### Mouse Tweaks over a shown box

Every gesture over a shown box is carried out by the existing Shulker
Access transaction engine (`ViewGestures`). There is no second engine, and
no vanilla click addresses a hidden parent slot or reaches the box
through a parent click.

| Gesture | Vanilla parent | Over a shown box cell | Over a player slot while a box is shown | Status |
| --- | --- | --- | --- | --- |
| Shift + click | QUICK_MOVE | QUICK_MOVE_OUT | QUICK_MOVE_IN (AUTO) | implemented (SA3.2) |
| Shift + left drag (swipe) | QUICK_MOVE per slot | QUICK_MOVE_OUT per cell | QUICK_MOVE_IN per slot | implemented |
| Right-drag distribution | one item per slot | INSERT ONE per cell | vanilla right click | implemented |
| Left-drag collection (same item on cursor) | collect per slot | EXTRACT ALL per matching cell | two vanilla clicks | implemented |
| Shift + left collection | QUICK_MOVE of matching stacks | QUICK_MOVE_OUT of matching cells | QUICK_MOVE_IN of matching slots | implemented |
| Plain click without drag | vanilla | INSERT ALL or SWAP, EXTRACT | vanilla | implemented (SA3.1) |
| Wheel transfer | one item per notch | refused with the notice | refused with the notice | **not expressible in V1** |
| Left-drag distribution (vanilla even split) | vanilla quick craft | refused, inert | vanilla | not supported (no even-split operation) |
| Double-click collect (PICKUP_ALL) | vanilla | refused, inert | refused, inert | not supported (vanilla, not Mouse Tweaks; no operation) |
| Number keys, drop, offhand swap | vanilla | refused, inert | vanilla | not supported (no operation) |

Sequential guarantees (protocol schema 2):

- **One request at a time.** Each step is planned from what the client
  shows when it runs, never optimistically. A rejected, STALE or invalid
  completion stops the gesture and discards its remaining steps. Partial
  completions are accepted as the server reports them.
- **No replay under a newer observation.** A box step is sent only under
  the observation that was current when the player visited the cell or
  slot, or under that observation's own chain of OK results.
  - An observation reply, a foreign source change, a fault, an expiry, or a
    menu or session change starts a new observation generation.
  - A vanilla player-slot click within a gesture drops the held revision,
    so steps visited before the next observation are skipped. Steps
    visited after it are sent under it.
  - Schema 2 forbids dispatching a mutation on an observation reply, so a
    skipped step is never retried automatically.
- **Limits.** The queue is bounded (64 steps). Each step keeps targeting
  the original box slot and stops if that box, the menu or access changes.
- Mouse Tweaks outside a shown box is unchanged.

**Missing guarantee: wheel transfer.** It needs a single-item transfer
between the box and the player's inventory with an automatic destination.
Protocol V1 has QUICK_MOVE_OUT and QUICK_MOVE_IN only with amount ALL;
INSERT and EXTRACT need a cursor. Emulating it with cursor round trips
would be a new multi-step, non-atomic semantic. The wheel is therefore
refused with the view's notice. Q-SA33-1 asks the PO. *(Superseded 2026-12-18:
the PO approved the extension; see [SA3.4](#sa34-interaction-parity-2026-12-18).)*

### Inventory Sort exclusion

Inventory Sort is suspended (Q-SA32-1) and absent from every distributed
client.

- **In distributed clients it has no:** registration, settings, keybinding,
  Keyboard Map entry, rendered control, hooks or reserved space.
- **Preserved:** its sources live under `client/fabric/src/suspended/`, with
  its translations beside them. Its specification and tests remain, and
  stored preferences survive saves. Development builds register it only for
  the `inventorysort` game-test scenario.
- **`verifyDist` enforces the absence:**
  - forbidden class prefix and references for
    `unified/qol/feature/inventorysort/`;
  - forbidden text `qol_unified.feature.inventory_sort.` and `inventorysort`
    in every non-class entry;
  - negative scenarios 24a–24d
    ([packaging guard](../../development/packaging-guard.md)).

### Acceptance

| Id | Check | Case |
| --- | --- | --- |
| IT-SA33-01 | Availability: Shulker Access off (no tab, no quick button, Preview active), Inventory Tabs off, a parent without a box (no lone parent tab), access lost while shown (parent slots, layout and title back) | AT2-TABS |
| IT-SA33-02 | Names: Chest, Large Chest, Barrel, Ender Chest, Trapped Chest, a gold custom name; box titles while shown and the parent's back; pt_br and back to en_us | AT2-TABS |
| IT-SA33-03 | Blank-title pack: the screen keeps the blank, the tab stays readable, a named box keeps its name, the reload restores | AT2-TABS |
| IT-SA33-04 | Mouse Tweaks over a box: right-drag, left collection, Shift-drag in and out, the wheel refused, a mixed vanilla-then-box drag; the parent exactly unchanged; conservation | AT2-TABS |
| IT-SA33-05 | Partial, refused and rapid: Shift-drag into a nearly full box moves what fits, the full box stops the gesture; rapid Shift-clicks and a tab change reach no other box | AT2-TABS |
| IT-SA33-06 | Inventory Sort absent from the packaged client: no choice, registry entry, text, key mapping, class or control | AT3-FABRIC-TCP, AT2-TABS |
| IT-SA33-07 | The real InventoryProfilesNext 2.3.9: the PO's Shift-swipe, its sort and move actions with a box shown; no click packet for a hidden slot; the parent unchanged; conservation | SA33-IPN |
| IT-SA33-08 | Dedicated TCP: Mouse Tweaks gestures over schema 2 with no frame without the box or its tab; provider disabled while shown (back to the parent, no tab); unauthorized (no tab); availability changes write nothing | SA3-TCP |
| IT-SA33-09 | Real Paper 26.3 without SA4: no tab, no quick button, Preview available; the read-only input path still holds under the development switch | SA32-PAPER |
| IT-SA33-10 | Lithium storage: the parent is refused, no tab | AT2-TABS (optimized) |

### Limitations and open questions

- **Q-SA33-1 [Approved 2026-12-18, PO]:** extend Protocol V1 with
  negotiated single-item transfers. See
  [SA3.4](#sa34-interaction-parity-2026-12-18).
- **Q-SA33-2 [Answered 2026-12-18, PO]:** silently skipping steps is not
  the final behavior. See [SA3.4 scheduling](#scheduling-and-cancellation).
- **Q-SA33-3 [Approved 2026-12-18, PO]:** a double trapped chest keeps
  vanilla's localized "Large Chest".
- **Q-SA32-3:** recipe-viewer panel avoidance. Implemented in
  [SA3.4](#tab-placement-and-recipe-viewers-q-sa32-3).

Evidence: [SA3 audit](../../qa/sa3.md#sa33-feature-integration-and-availability).

## SA3.4 interaction parity 2026-12-18

PO brief SA3.4, 2026-12-18 (Interaction Parity, immediately before SA4).
A shown box should behave like a placed Shulker Box as far as the
authoritative engine can do it safely. Every mutation still goes through
the existing Shulker Access engine: there is no second mutation engine,
no persistent escrow, no compensation and no write to arbitrary storage.

### PO decisions recorded 2026-12-18

- **Q-SA33-1 [Approved]:** extend Protocol V1 with negotiated
  single-item transfers between a box's contents and the player's
  inventory, for Mouse Tweaks' wheel. The transaction safety contract is
  not weakened.
  - Protocol: [single-item transfers](../../specifications/shulker-access-protocol-v1-draft.md#sa34-single-item-transfers-approved-2026-12-18-po-q-sa33-1).
- **Q-SA33-2 [Answered]:** silently skipping a gesture's steps is not the
  desired final behavior.
  - Preserve the user's intent when the operation can later be validated and executed safely.
  - Never replay stale slot references, observations or requests.
  - When continuing is unsafe, stop with contextual feedback. Safety comes before completing a gesture.
- **Q-SA33-3 [Approved]:** a double trapped chest uses vanilla's
  localized "Large Chest". Custom names and vanilla naming are kept. No
  code change was needed.

### Interaction support

Vanilla behaviours and Mouse Tweaks enhancements are kept apart. "Cell" is
a cell of the shown box; "player slot" is a slot of the player's main
inventory or hotbar while the box is shown. Player-slot inputs that touch
only the player's inventory stay vanilla.

| Input | Origin | Over a cell | Over a player slot | Operation | Status |
| --- | --- | --- | --- | --- | --- |
| Click, Shift + click | vanilla | INSERT, SWAP, EXTRACT; QUICK_MOVE_OUT | vanilla; QUICK_MOVE_IN | approved ops | implemented (SA3.1–SA3.2) |
| Wheel push and pull | Mouse Tweaks | one item to or from the player's inventory | one item to or from the box | single transfer (QUICK_MOVE_OUT/IN, ONE) | **implemented (SA3.4)** where negotiated; refused with the lock notice otherwise |
| Right-drag, left collection, Shift-drag, Shift + left collection | Mouse Tweaks | per cell | vanilla clicks or QUICK_MOVE_IN | approved ops | implemented (SA3.3); steps after a vanilla click no longer skipped |
| Double-click collection | vanilla | the pickup, then every stack of that item (non-full first, then full; cells then player slots) | the same, from a player slot | EXTRACT ALL per cell; two vanilla clicks per player slot | **implemented (SA3.4)** |
| Shift + double-click | vanilla | QUICK_MOVE_OUT of every stack of that item in the box | QUICK_MOVE_IN of every stack of that item in the player's inventory | approved ops | **implemented (SA3.4)** |
| Left drag over several slots (even split) | vanilla | refused with the lock notice; nothing placed, the cursor kept | vanilla over player slots only | needs SPREAD | **not supported**: proposal 3 |
| Left click with a cursor stack | vanilla | placed on release (vanilla's single-slot drag), INSERT ALL or SWAP | vanilla | approved ops | implemented |
| Number keys (hotbar swap) | vanilla | refused with the lock notice | vanilla | needs SWAP_PLAYER | **not supported**: proposal 1 |
| Offhand swap key | vanilla | refused with the lock notice | vanilla | needs SWAP_PLAYER | **not supported**: proposal 1 |
| Drop key (one, or a stack with the modifier) | vanilla | refused with the lock notice | vanilla | needs DROP | **not supported**: proposal 2 |

Blocked operations are not counted as implemented. The three proposals are
in the [protocol specification](../../specifications/shulker-access-protocol-v1-draft.md#proposals-for-the-remaining-vanilla-interactions-superseded-2026-12-18-by-sa35)
and await the PO.

### Wheel transfers

They follow Mouse Tweaks' wheel rules
([Mouse Tweaks §4.4](mouse-tweaks-v1.md), [§17](mouse-tweaks-v1.md#17-wheel-over-a-shown-shulker-box-sa34-2026-12-18)).
The cursor must be empty and the hovered slot must hold a stack.

- **Direction.** Mouse Tweaks' scroll direction setting decides push or pull (normal: down pushes; inverted: up pushes).
  - **Push** moves one item of the hovered stack to the other side: the first stack of the same item and components with room, otherwise the first empty slot that accepts it.
  - **Pull** moves one item of the hovered stack's kind from the first such stack on the other side into the hovered stack, if it has room.
- **Search order.** The other side's order is the menu order (cells 0–26, or the player's slots in menu order). "Last to first" (the default) reverses it.
- **Steps per event.** At most 8 whole steps per wheel event (`WheelAccumulator`, shared with Mouse Tweaks through the core). Each step is one request, exactly one item.
- **Authority.** The client proposes both endpoints; the server checks them on its own state. Main inventory and hotbar only; never the parent, the box's own slot, armor or offhand. Every component is preserved.
- **Destination limits.**
  - A non-stackable item moves only into an empty slot.
  - A full, different or refusing destination makes the client skip the step without a request.
  - The server refuses it if the state changed.
- **Rapid and reversed scrolling** append steps to the running gesture, in order, up to its bound (64). A reversed step is a new intent and is checked like any other.
- **Without the extension** (an SA3.3 server, a peer that did not declare it), the wheel over a shown box shows the lock notice and sends nothing.

### Scheduling and cancellation

`ViewGestures` keeps a bounded queue of **intents** (a kind and a target:
a cell or a player slot, optionally an item), never constructed requests.

1. **Built when it runs.** A step is turned into a request only when it runs, from the state the client shows then. It is skipped without a request when it no longer applies, for example the stack it would move is gone.
2. **Fresh observation.** A step needs one when the client holds no revision for the box, or when the menu moved past the client's last own answer. That happens after the gesture's own vanilla click, a server update of a player slot, or another source.
   - Before that step, the gesture asks for a fresh observation.
   - The step stays first and is rebuilt from scratch once the observation answers.
   - This is the SA3.4 reading of the schema 2 rule, **[Proposed]** for the PO's confirmation (protocol specification, gesture scheduling).
   - The client records the answer's own state id, so a change the server made after it is never taken for the client's own.
   - A held revision from before such a change is not sent; a fresh one is asked for. Plain clicks do the same since SA3.4.
3. **The intended box.** The gesture keeps the box it started on, by slot and identity.
   - A tab press waits like every click while a step is in flight.
   - A selection made another way (a feature, a resize) never redirects the queued steps.
4. **Stops.** The gesture stops, drops its remaining intents and says why (`gesture_refused` or `gesture_interrupted`, unless a more specific notice was already shown) on:
   - any refusal (STALE included);
   - an unknown outcome;
   - a FAULT;
   - access lost;
   - a menu or session change;
   - another source's change to the box seen between steps;
   - the box replaced;
   - the screen closed or re-initialized.
   - A refused or ambiguous mutation is never retried.
5. **Partial completion.** Steps already answered OK stay applied, as the server reported them. Nothing is compensated or undone. A late answer for a closed menu is applied by the server and ignored by the client.
6. **Bounds.**
   - 64 queued intents.
   - 32 observations per gesture.
   - One request in flight per menu.
   - The server's request budget (20/s, burst 64) applies to every step and observation. An exhausted budget answers BUSY, which stops the gesture like any refusal.
7. **Atomic operations.** No atomic multi-slot operation is approximated by a sequence. Even split, hotbar and offhand swaps and dropping stay refused until the PO approves their operations.

### Tab placement and recipe viewers (Q-SA32-3)

- The tabs use a row above the container when it fits.
- **Since RV3 (2026-12-22)** the left-column fallback is used without a viewer and with **JEI**: the column is reported to JEI as an extra GUI area, and JEI moves its bookmarks aside (`RV3-JEI`).
- **With REI or EMI** and no room above, the tabs stay hidden for that screen size. REI 26.3.825 and 26.4.827 keep an invisible warnings box over the upper left margin that takes every click there, whatever its exclusion zones say, so the tabs would be drawn but not answer. Shulker Preview and the parent stay usable.
- **Limitation:** a viewer configured to draw above the container could still overlap the row. That case was not tested.

### Acceptance

| Id | Check | Case |
| --- | --- | --- |
| IT-SA34-01 | Wheel over a cell and a player slot: push and pull, exactly one item per step, rapid (12 events) and reversed (5) scrolling, the inverted direction, both search orders, named stone kept apart from plain stone, a damaged sword (non-stackable) moved whole and refused into a full cell, a full box (nothing sent); conservation | AT2-TABS |
| IT-SA34-02 | Double-click collection from a cell and from a player slot (cells and player slots collected); Shift + double-click; conservation | AT2-TABS |
| IT-SA34-03 | Even split refused with the notice, nothing placed; a plain left click places on release; hotbar, offhand and drop keys over a cell refused with the notice, nothing moved | AT2-TABS |
| IT-SA34-04 | A late answer holding a gesture: a tab press waits, a selection made anyway does not redirect the steps; an ordinary player-slot update re-observes and continues; another source's change re-observes or stops, the feather kept; closing the menu with a step pending; conservation and the hidden parent exactly unchanged | AT2-TABS |
| IT-SA34-05 | The SA3.3 right-drag after a vanilla click now serves every cell | AT2-TABS |
| IT-SA34-06 | Dedicated TCP: wheel over schema 2 and the extension (fresh observation, no stop); a raw single transfer naming a hidden parent slot refused; the parent exactly unchanged | SA3-TCP |
| IT-SA34-07 | Older peers over TCP: an SA3.3 peer keeps tabs, extraction and insertion, the wheel refused with nothing sent, an undeclared raw single transfer answered INVALID OP with its token consumed; a schema-1 peer gets no access, no tab, Preview available, no frame sendable, vanilla clicks unchanged | SA3-TCP |
| IT-SA34-08 | Mojang's own dedicated server: no session, no tab, no quick button, Preview available, no frame sendable; vanilla click, Shift + click both ways, hotbar swap and Mouse Tweaks' wheel unchanged | SA34-VANILLA |
| IT-SA34-09 | Coexistence and regressions: InventoryProfilesNext, Paper 26.3 without SA4, Mouse Tweaks, Shulker Preview, Inventory Search, Shulker Access cases, optimized and baseline | SA33-IPN, SA32-PAPER, Fast |

Evidence: [SA3 audit](../../qa/sa3.md#sa34-interaction-parity).

### Limitations and open questions

- **Q-SA34-1:** [Approved with constraints 2026-12-18, PO]; see
  [SA3.5](#sa35-transactional-interaction-completion-2026-12-18).
- **Q-SA34-2:** [Approved 2026-12-18, PO]; see
  [SA3.5](#sa35-transactional-interaction-completion-2026-12-18).
- **Double-click from player slots** uses two vanilla clicks per slot. A
  player stack that would overflow the cursor is skipped, where vanilla
  takes part of it. Cells take what fits, as vanilla does.
- **Another source's change during a pending step** is indistinguishable
  from the client's own write until the answer arrives. The gesture then
  re-observes and continues under the new revision instead of stopping.
  The server checks every step either way.
- **Lithium storage** stays unavailable (SA3.3).
- **Paper** has no mutations before SA4.
- **Inventory Sort** stays excluded.

## SA3.5 transactional interaction completion 2026-12-18

PO brief SA3.5, 2026-12-18 (Transactional Interaction Completion, before
SA4). Sequence: SA3.5 → SA4 Paper backend → SA5 (hardening, remaining
storage qualification, consolidation) → ED0–ED2 → the existing release
milestones. Every mutation still goes through the one Shulker Access
engine and its qualified storage adapters; nothing addresses the hidden
parent.

### PO decisions recorded 2026-12-18

- **Q-SA34-1 [Approved with constraints]:** a later step of an existing
  deliberate gesture may be rebuilt from a fresh authoritative
  observation. Constraints: keep the gesture's identity and intended box;
  keep the intended source, destination and item; tell ordinary
  synchronization from material changes; revalidate every precondition;
  never treat an observation as authorization to move an unrelated item;
  never retry an unknown outcome automatically; stop when the intent
  cannot be established safely.
- **Q-SA34-2 [Approved]:** negotiated capabilities for hotbar and offhand
  swaps, the atomic even split and dropping, without waiving
  conservation, authorization, storage qualification or observation. If
  dropping cannot be made demonstrably safe it stays blocked, with its
  counterexample, and moves to SA5 without blocking the others.

Protocol and engine: [SA3.5](../../specifications/shulker-access-protocol-v1-draft.md#sa35-transactional-interaction-completion-approved-2026-12-18-po-q-sa34-1-q-sa34-2).

### Interaction support (SA3.5)

The table of SA3.4 with its last four rows replaced:

| Input | Origin | Over a cell | Over a player slot | Operation | Status |
| --- | --- | --- | --- | --- | --- |
| Left drag over several slots (even split) | vanilla | vanilla's split, cells and player slots in one gesture | the same, starting on a player slot; player slots only stay vanilla's own clicks | `SA_SPREAD`, one atomic operation | **implemented (SA3.5)** where negotiated; refused with the lock notice otherwise |
| Number keys (hotbar swap) | vanilla | the cell ↔ that hotbar slot, whole stacks | vanilla | `SWAP_PLAYER` 0–8 | **implemented (SA3.5)** where negotiated; refused with the lock notice otherwise |
| Offhand swap key | vanilla | the cell ↔ the offhand | vanilla | `SWAP_PLAYER` 40 | **implemented (SA3.5)** where negotiated; refused with the lock notice otherwise |
| Drop key (one, or a stack with the modifier) | vanilla | refused with the lock notice | vanilla | none | **blocked**: no safe transaction boundary ([SA5](../../qa/sa5.md#dropping), Q-SA5-1) |

- **Swaps** need an empty cursor, as in vanilla. A Shulker Box never
  enters the box and the shown box's own hotbar slot is never swapped
  (both refused locally with the notice). Where vanilla would split an
  oversized stack or drop the excess, the server refuses.
- **Even split.** Targets are added as vanilla adds them: while the
  cursor holds more items than targets, and only targets that qualify
  (empty, or the cursor's item and components within the limit; a slot
  that accepts it; for the box, the nesting rule). Each gets
  `count / targets`, up to the limit; the rest stays on the cursor.
  Every destination must still qualify when the server plans it, or
  nothing happens (vanilla would skip one). A press on the cursor's own
  item stays Mouse Tweaks' collection, as in Mouse Tweaks.
- **Mixed gestures** (cells and player slots) are one `SA_SPREAD`: the
  server validates the whole destination set (distinct, the player's own
  storage slots, never the box's slot or the parent) and publishes the
  box, every changed player slot and the cursor together, or nothing.

### Scheduling (Q-SA34-1)

The SA3.4 scheduling stays, with the PO's constraints:

1. **Intended item.** Each step records what it was meant to move (the
   cursor's stack for steps that place or collect, the target's stack for
   steps that move it). Rebuilt later, a step whose intended stack is
   gone is skipped; one that would move a different item or components
   stops the gesture with `gesture_interrupted`.
2. **Ordinary synchronization** (the gesture's own vanilla clicks, server
   updates of player slots, a change arriving while this player's own
   request is in flight) leads to a fresh observation and full
   revalidation by the server.
3. **Material changes** (another player's or source's change to the box
   seen between requests, a menu or session change, lost access), an
   unknown outcome and a fault stop the gesture. Nothing is retried,
   replayed or re-aimed.
4. **Spreads** are planned again when they run: every destination must
   still qualify and the cursor must still hold the intended item and
   enough of it, or the gesture stops.

### Acceptance

| Id | Check | Case |
| --- | --- | --- |
| IT-SA35-01 | Even split over three cells (vanilla's rounding, the rest on the cursor, one request); mixed cells and player slots onto an existing stack, an incompatible cell left out; player slots only through vanilla's own split, no request; conservation | AT2-TABS |
| IT-SA35-02 | Number key: a damaged sword (component-bearing, non-stackable) swapped with a cell and back; offhand key: the cell's stack in the offhand on the server and the client, and back; a Shulker Box in the hotbar refused; conservation, offhand included | AT2-TABS |
| IT-SA35-03 | Drop key over a cell refused with the notice: nothing moved, no item entity | AT2-TABS, SA3-TCP |
| IT-SA35-04 | The swap keys over a cell never reach a hidden parent slot (pressed there and back) | AT2-TABS |
| IT-SA35-05 | Every injected fault (before, between writes, second and third store, cursor, read-back, a failing listener) for the hotbar swap, the offhand swap and the even split, in the inventory menu, an Ender Chest, chests, a trapped chest, a barrel and both halves of a double chest: aborted writes leave every place as it was, committed ones are proved, totals conserved | SA3-STORAGE |
| IT-SA35-06 | Dedicated TCP, real input: number key, offhand key (the client sees its offhand; authoritative offhand), mixed even split, drop refused; the parent exactly unchanged; no hidden click | SA3-TCP |
| IT-SA35-07 | Two real clients: concurrent swaps and concurrent even splits on one box (exactly one OK, the other STALE, nothing applied twice); another player changing the box during a multi-step gesture with delayed answers (gravel conserved, at most the four steps); conservation for both players | SA3-TCP |
| IT-SA35-08 | Real session: a delayed answer past 5 s becomes an unknown outcome, applied once by the server, never retried; authorization lost mid-gesture (at most the step in flight); the request budget exhausted (BUSY, recovery); the menu closed in flight; conservation | SA3-TCP |
| IT-SA35-09 | Older peers: an SA3.4 peer keeps single transfers, its keys over a cell refused with nothing sent, an undeclared raw swap INVALID OP | SA3-TCP |
| IT-SA35-10 | Coexistence and regressions: InventoryProfilesNext, Lithium storage unavailable, Mojang's vanilla dedicated server, Paper 26.3 without SA4, the SA3.4 cases, optimized and baseline | SA33-IPN, SA34-VANILLA, SA32-PAPER, Fast |

Evidence: [SA3 audit](../../qa/sa3.md#sa35-transactional-interaction-completion).

### Limitations and open questions

- **Dropping** stays blocked (protocol specification, SA3.5). Its
  qualification is SA5 work.
- **Stricter than vanilla:** a spread destination that stops qualifying
  between the drag and the server's plan refuses the whole spread, where
  vanilla skips that slot. Swaps refuse instead of splitting.
- **The even split's preview** (vanilla's highlighted slots and the
  remaining count while dragging) is not drawn over the shown box.
- **Right-drag even distribution** (vanilla's quick craft type 1) is
  served by Mouse Tweaks' right-drag one item per cell, as in SA3.3; the
  creative middle-drag (type 2) is not supported over the box.
- The SA3.4 limitations (double-click overflow, Lithium storage, Paper,
  Inventory Sort) are unchanged.
