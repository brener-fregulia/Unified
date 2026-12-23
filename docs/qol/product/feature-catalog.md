# Feature Catalog: Unified: QoL

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).

> **R1 (2026-12-08):** Unified: QoL is now a component of **Unified Client**
> (mod `unified_client`, display name "Unified"), shipped in one JAR with
> Unified: Optimizations and the settings workspace. Feature identifiers,
> defaults, maturity (Inventory Tabs experimental) and configuration
> (`config/qol_unified/config.json`) are unchanged. Optimizations features:
> [Optimizations catalog](../../optimizations/README.md).

> **RM0 (2026-12-10):** first release scope and the feature freeze are in the
> [release plan](../../development/release-plan.md#2-first-release-scope).
> **Scope revision 2026-12-23 (PO):** every implemented feature below is in
> scope **except Inventory Sort** (deferred). Shulker Access and Inventory
> Tabs are candidates. **Unified Search** is the last new feature
> before the first release ([product brief](unified-search.md)).
> M2 and M4 features come after the first release.

The feature list and categories below are **[Approved]**. Feature identifiers,
milestone assignments and the restart notes are **[Proposed]** unless marked
otherwise. "Inspired by" names describe behavior only; no third-party code or
assets may be copied.

## Identifier rules [Approved 2026-11-21]

- Pattern: `^[a-z][a-z0-9_]{1,63}$` (lowercase, digits, underscores).
- Stable forever once released: identifiers key configuration and data files.
- Renaming a released identifier requires a configuration migration.
- Reserved for a possible future feature: `fast_startup` (not scheduled;
  [Approved 2026-11-21](../discovery/startup-performance-minecraft-26.3.md#decisions-2026-11-21)).

## Categories [Approved]

| Category | Proposed id |
| --- | --- |
| HUD & Information | `hud_information` |
| Inventory | `inventory` |
| Search | `search` [Approved 2026-12-10, US2.2] |
| Visuals | `visuals` |
| Controls | `controls` |
| Chat & Social | `chat_social` |
| Performance & Network | `performance_network` |
| Maps & Navigation | `maps_navigation` |
| Audio | `audio` [Approved 2026-11-23] |

## Features

Performance & Network features moved to
[Unified: Optimizations](../../optimizations/README.md) on 2026-11-26 with the
monorepo migration: `server_ping`, `fast_ip_ping` and `fast_world_exit`
(FastQuit). Their history and decisions are kept there. The
`performance_network` category stays in Unified: QoL's code for compatibility
and currently has no QoL feature.

| Feature | Category | Proposed id | Milestone | Inspiration / notes |
| --- | --- | --- | --- | --- |
| Food information | HUD & Information | `food_hud` | M1 [Approved: first feature after Core] | AppleSkin; spec: [Food HUD V1](../specifications/food-hud-v1.md) [Approved 2026-11-22]; implemented |
| Block and entity inspector (Target Info) | HUD & Information | `target_info` [Approved 2026-11-23; was `inspector`] | M1.4 [Approved 2026-11-23] | Jade, WTHIT; spec: [Target Info V1](../specifications/target-info-v1.md) [Approved 2026-11-23]; implemented. TP1–TP3 of the [Jade parity audit](../../discovery/target-info-jade-parity-audit.md) done (2026-12-02/03), TP4 done (2026-12-13), TP5 pending; no full Jade parity is claimed. Exact Trial Spawner cooldown only with an optional [server companion](../../architecture/unified-server-companion.md) (SC2). Manual QA TI-01 to TI-18 pending |
| Enhanced statistics screen | HUD & Information | `enhanced_statistics` [Approved 2026-11-29] | V1 [Approved 2026-11-29] | Search, sorting, filters, localized units and exact totals over vanilla's own counters; spec: [Enhanced Statistics V1](../specifications/enhanced-statistics-v1.md); implemented 2026-11-29, manual QA pending (ES-01 to ES-07) |
| Status effect durations and levels (Effect HUD) | HUD & Information | `effect_hud` [Approved 2026-12-10] | EH1 [Approved 2026-12-10; the one pre-freeze exception] | Duration bar and level (Roman or Arabic, I to CCLVI) on vanilla's own effect panels. EH2 [Approved 2026-12-15] adds an optional pulsing red outline below five seconds. [Effect HUD V1](../specifications/effect-hud-v1.md); implemented 2026-12-10, manual QA pending (EH-01 to EH-08) |
| Equipped armor beside the hotbar (Armor HUD) | HUD & Information | `armor_hud` [Approved 2026-12-10] | FR1 [Approved 2026-12-10; final pre-freeze refinement] | Four equipment slots beside the offhand slot with vanilla rendering; optional numeric durability; spec: [Armor HUD V1](../specifications/armor-hud-v1.md); implemented 2026-12-10, manual QA pending (AH-01 to AH-06) |
| Durability and maximum enchantment levels in tooltips (Enhanced Item Tooltip) | Inventory | `enhanced_item_tooltip` [Approved 2026-12-10] | FR1 [Approved 2026-12-10; final pre-freeze refinement] | Durability without F3+H; `level/maximum` from the registry, Roman or Arabic; spec: [Enhanced Item Tooltip V1](../specifications/enhanced-item-tooltip-v1.md); implemented 2026-12-10, manual QA pending (ET-01 to ET-06) |
| Inventory Sort | Inventory | `inventory_sort` | IS1 [Approved 2026-12-14] | **Deferred, out of REL1** [Approved 2026-12-23]; **suspended and excluded from every distributed client** (SA3.3, PO direction 2026-12-17, Q-SA32-1): sources in `client/fabric/src/suspended/`, specification, tests and stored preferences preserved; `verifyDist` rejects it in the client. [Independent player and storage sorting](../specifications/rm3-features.md#inventory-sort), Fabric 26.3 and 26.4; SA3.2 (2026-12-17): compact icon controls |
| Unified Search (multilingual, alias and fuzzy item search in vanilla creative and recipe-book search, optional JEI) | inventory [Approved 2026-12-10] (Q-USR1); **search** since US2.2 [Approved 2026-12-10] | `unified_search` [Approved 2026-12-10] | US0 and US1 approved; **US2 implemented** 2026-12-10 (vanilla creative inventory and recipe book); JEI and REI since RV3 (2026-12-22); manual QA pending | Distinct from Inventory Search; [product brief](unified-search.md), [V1 spec](../specifications/unified-search-v1.md) (default ON, enable switch only; STABLE after QA, not homologated yet) |
| Inventory search (highlight matching slots) | Inventory; **Search** since US2.2 [Approved 2026-12-10] | `inventory_search` [Approved 2026-11-28] | V1 [Approved 2026-11-28] | Visual only; spec: [Inventory Search V1](../specifications/inventory-search-v1.md); implemented 2026-11-28 (IS-01 to IS-08 passed); **US2.1 (2026-12-10)**: Unified Search's matching (English names, aliases, typo fallback), `#tag` and identifier queries, field as wide as the slot columns; IS-10 pending; **US2.2 (2026-12-10)**: items inside Shulker Boxes and bundles (nested included; turquoise frame with depth), setting "Search inside containers" (default ON); IS-11 pending. US2.3 [Approved 2026-12-15] counts matching units and shows a breakdown on hover, including partial results |
| Inventory Tabs (experimental: the open container and the Shulker Boxes stored in it, SA3.1; SA3.2 interaction safety, compact double-chest layout and read-only lock 2026-12-17; SA3.3 2026-12-17: shown only with interactive Shulker Access, actual container and box names, Mouse Tweaks over a shown box) | Inventory | `inventory_tabs` [Approved 2026-11-30] | V1 [Approved 2026-11-30] | **REL1 candidate** [Approved 2026-12-23], experimental (Development-only until then); a REL1 candidate after qualification (PO direction, SA3.3 brief 2026-12-17), still not distributed until then. Until then **Experimental** [Approved 2026-12-01]: runs only with "Enable experimental features" on Unified Settings Home (default off); its own switch on by default; off by default with Inventory Tabs, Inventory Tabs Next or Improved Inventory Tabs (`inventorytabs`, `inventory_tabs`); spec: [Inventory Tabs V1](../specifications/inventory-tabs-v1.md) (§21: horizontal row, world-position order); implemented 2026-11-30 (chests, barrels, Ender Chests, Shulker Boxes), manual QA pending (IT-01 to IT-13). Vanilla use-on-block packet only; the server decides |
| Item transfer | Inventory | `item_transfer` | M2 [Proposed] | Must use vanilla click actions only |
| Protected slots | Inventory | `protected_slots` | M2 [Proposed] | Must not lose items on failure |
| Shulker preview | Inventory | `shulker_preview` [Approved 2026-11-25] | M1.6 [Approved 2026-11-25] | Combined behavior of Shulker Box Tooltip and Simple Shulker Preview; spec: [Shulker Preview V1](../specifications/shulker-preview-v1.md) [Approved 2026-11-25]; implemented; **SP1 (2026-12-10)**: two capacity bars (items, occupied slots) in the compact and Shift previews; **SP1.1 (2026-12-10)**: both bars on the slot overlay; SP-01 and SP-02 pending. US2.3 [Approved 2026-12-15] shows matching contents and units from Inventory Search |
| Shulker Access (open a box inside another inventory: 9×3 panel and quick access) | Inventory | `shulker_access` [Approved 2026-12-14, SA2 brief] | SA2 [Approved 2026-12-14] | Spec: [Shulker Access V1](../specifications/shulker-access-v1.md); **SA2 implemented 2026-12-14** for singleplayer (integrated host, owner only) on Fabric 26.3 and 26.4; dedicated Fabric (SA3) and qualified Paper builds (SA4) since; **REL1 candidate** within its qualified scope [Approved 2026-12-23]; writes only through the server-validated protocol extension; manual QA SA-01 to SA-04 pending |
| Inventory Mouse Tweaks (drag and wheel transfers) | Inventory | `mouse_tweaks` [Approved 2026-11-26] | M1.9 [Approved 2026-11-26] | Mouse Tweaks; spec: [Inventory Mouse Tweaks V1](../specifications/mouse-tweaks-v1.md) [Approved 2026-11-26]. Vanilla clicks only; overlaps the planned `item_transfer`; implemented. SA3.3 (2026-12-17): over a shown Shulker Box tab the gestures become Shulker Access operations; the wheel is refused there (Q-SA33-1) |
| Light Overlay (light levels as numbers on surfaces) | HUD & Information | `light_overlay` [Approved 2026-12-23, scope] | Light1–3 | Implemented 2026-12-23 on Fabric 26.3 and 26.4; REL1 requirement; manual QA pending. Spec: [Light Overlay V1](../specifications/light-overlay-v1.md) |
| Container Access (open a container through its sign or item frame) | Inventory | `container_access` [Approved 2026-12-23, scope] | CA1–3 | Implemented 2026-12-23 on Fabric 26.3 and 26.4; REL1 requirement; manual QA pending. Inspired by ClickThrough (behavior only). Spec: [Container Access V1](../specifications/container-access-v1.md) |
| Enhanced Debug (`enhanced_debug`: debug overlay colors, Unified debug metrics) | HUD & Information | [Approved 2026-12-21] | ED0–ED2.1 | Implemented 2026-12-21; accepted and REL1 candidate 2026-12-22 (PO manual validation 21/21 PASS; ED-08, ED-10–ED-12 and ED2.1's ED-16–ED-18 pending). Per-entry colors with swatches in F3 + F6 and a semantic palette. Every Unified-owned debug metric is registered centrally and configured in the Enhanced Statistics panel [Approved 2026-12-22, ED2.1]: mobs in the targeted block by type (Enhanced Debug) and food and saturation (Food HUD), both Overlay by default. Spec: [Enhanced Debug V1](../specifications/enhanced-debug-v1.md) |
| Distinct potion identification | Visuals | `potion_identification` | [Open] | |
| Keybinding search | Controls | `keybind_search` | [Open] | |
| Keybinding conflict detection | Controls | `keybind_conflicts` | [Open] | |
| Visual keyboard, mod and state filters, modifier inspection (KM2) | Controls | `keyboard_map` | M1.3 [Approved 2026-11-23] | Controlling, Keyboard Wizard CE, Keymap; spec: [Keymap V1](../specifications/keymap-v1.md) [Approved 2026-11-23]; implemented. Would cover `keybind_search` and `keybind_conflicts` (Q-KM10) |
| Camera zoom with optional scroll lock (ZM2 [Approved 2026-12-15]) | Controls | `zoom` [Approved 2026-11-26] | M1.8 [Approved 2026-11-26] | Zoomify, Ok Zoomer; spec: [Zoom V1](../specifications/zoom-v1.md) [Approved 2026-11-26]; implemented |
| Player heads in chat and command suggestions | Chat & Social | `chat_heads` | M1.2 [Approved 2026-11-22] | Chat Heads; spec: [Chat Heads V1](../specifications/chat-heads-v1.md) [Approved 2026-11-22]; implemented. Uses vanilla's skin cache only. CH2 [Approved 2026-12-15] yields chat messages to the installed Chat Heads mod and keeps the configured choice. CH3 [Approved 2026-12-15] adds a live popup option for known players in typed arguments and independently yields that surface on verified overlap. See Q-F3 |
| Minimap | Maps & Navigation | `minimap` | M4 [Approved] | |
| World map | Maps & Navigation | `world_map` | M4 [Approved] | |
| Waypoints | Maps & Navigation | `waypoints` | M4 [Approved] | |
| Persistent exploration data | Maps & Navigation | `exploration_data` | M4 [Approved] | Stored separately from configuration |
| Individual sound volume and mute (Sound Control) | Audio | `sound_control` [Approved 2026-11-23] | M1.5 [Approved 2026-11-23] | Extreme Sound Muffler, Sound Controller, Decibel; spec: [Sound Control V1](../specifications/sound-control-v1.md) [Approved 2026-11-23]; implemented. Event-level only: TNT and Creeper explosions share one sound event |

M3 and M4 assignments follow directly from the milestone names in the
[vision](vision.md#milestones-approved).

## Open questions

- **Q-F1 [Open]** Which features belong to M1 (Essentials) besides Food HUD,
  and which to M2?
- **Q-F2 [Open]** Is persistent exploration data a user-toggleable feature or
  a shared service owned by the map features?
- **Q-F3 [Open]** May chat heads fetch skins from the network, or only use
  skins the client already has? The Chat Heads V1 proposal uses only
  vanilla's own skin pipeline and cache (no extra service).
- **Q-F4 [Open]** Should inventory features be disabled by default on
  multiplayer servers (some servers forbid automated inventory actions)?
- **Q-F5 [Resolved 2026-11-23]** Audio category added for `sound_control`
  (Q-SC2 in the Sound Control V1 spec).
