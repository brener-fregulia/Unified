# Inventory Tabs V1

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).
**Discovery and proposal only (2026-11-30). Nothing here is approved and no
production code exists.** Findings are marked **Verified** (Minecraft 26.3
bytecode decompiled with Vineflower 1.12.0 from Loom's
`minecraft-merged.jar`, the repository's code, or a public source file read
on 2026-11-30), **Inferred**, **Proposed** or **Open**.

Provisional identity **[Proposed]**: id `inventory_tabs`, "Inventory Tabs" /
"Abas de Inventário", category Inventory (`inventory`), client-only, LIVE
configuration.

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

The mod id of an installed competitor is needed for detection (§12); none is
verified from a JAR yet (**Open**, IT-T6).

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
| `enabled` | switch | **Off** (Q-IT11) | Opens containers on the server, so opt-in like Q-F4 suggests |

Plus the two unbound key mappings (§8.3). No radius setting (vanilla reach
only), no tab limit setting.

## 12. Compatibility

- If a known competitor is loaded (`FabricLoader.isModLoaded` with verified
  ids, IT-T6), Unified's tabs stay off and the settings screen says why
  (Q-IT12).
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

Cases IT-01 to IT-10 in the
[manual QA backlog](../../qa/pending-manual-tests.md#inventory-tabs-inventory_tabs--not-implemented),
Pending, not yet implemented.

## 17. Risks

- **R1** Server-side state differs from the client (block replaced): the held
  item is used on the new block. Mitigated by pre-checks; not eliminated.
- **R2** Anti-cheat aim checks flag through-wall clicks (Q-IT3).
- **R3** Screen flicker / mouse re-grab between the close and open packets
  (Inferred from §3.2; IT-04).
- **R4** Overlap with JEI/REI and Inventory Search on small screens.
- **R5** Servers that forbid such mods (Q-F4).

## 18. Open Product Owner questions

| ID | Question |
| --- | --- |
| Q-IT1 | Default keys: none (proposed), or Tab / Shift+Tab? |
| Q-IT2 | Include hoppers, dispensers, droppers in V1? |
| Q-IT3 | Require client line of sight, or allow through-wall within reach? |
| Q-IT4 | Refuse with a cursor stack (proposed), or carry it across? |
| Q-IT5 | Request timeout: 20 ticks? |
| Q-IT6 | Spectator: hide tabs (proposed)? |
| Q-IT7 | Refresh interval: 10 ticks? |
| Q-IT8 | Fallback order: above → left/right column → hidden? |
| Q-IT9 | Inventory Search field position on `InventoryScreen` with tabs. |
| Q-IT10 | Clear (proposed) or keep the search query across tabs? |
| Q-IT11 | Default off (proposed) or on? |
| Q-IT12 | Disable automatically when a competing tabs mod is present? |
| Q-IT13 | Show tabs on plugin 9×N GUIs? |
| Q-IT14 | Chest minecarts in V1 or later? |

## 19. Recommended V1 scope

Chests (single, double, trapped), barrels, Ender Chests and placed Shulker
Boxes; tabs on the inventory, chest-type and Shulker Box screens; a row above
with a side-column fallback; vanilla `useItemOn` only; refusal on cursor
stack, drag, sneaking, spectator or pending request; no default key; off by
default; one switch. Entities, workstations and modded containers wait for a
later version.
