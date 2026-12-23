# RM3 — QoL feature briefs

**[Approved 2026-12-11; revised 2026-12-23, PO]** Numeric Light Overlay and
Container Access are mandatory for REL1. Inventory Sort is deferred and no
longer a REL1 item. Screenshot Manager is approved for the roadmap
at minimum priority and has no REL1 gate. Except for IS1 below, the detailed behaviors and batch
boundaries below are **[Proposed]**. Each implementation needs its own brief.
Use original code, assets and translations, with en-US and pt-BR coverage.

## Inventory Sort

> **Suspended and excluded from distribution [PO direction, SA3.3 brief
> 2026-12-17, Q-SA32-1].** Inventory Sort is absent from every distributed
> client: not registered, rendered, configurable, bound to a key or listed in
> the Keyboard Map, with no hooks, Mixins or reserved space. Its sources
> (`client/fabric/src/suspended/`), this specification, its tests and stored
> preferences are preserved. `verifyDist` rejects its classes, references and
> texts in the client ([packaging guard](../../development/packaging-guard.md),
> scenarios 24a–24d). Resuming it needs a new PO brief. **Deferred, out of
> REL1 [Approved 2026-12-23, PO].**

Support player inventory and the eligible storage region of the open
container, configurable hotkeys, safe stack merging, and optional slot
protection. Respect normal vanilla slot constraints and send ordinary
server-authorized menu interactions. Match item identity plus NBT or
components as applicable and honor stack/slot limits.

- **ISort1 — Planner and safety contract.** Define scope and deterministic
  ordering. Require known slot mapping, empty cursor and valid menu
  snapshot. Exclude protected slots, output slots and unrecognized handlers.
  Verify conservation, stack caps and valid intermediate states, including
  lack of workspace and mismatched server state.
- **ISort2 — Runtime.** One bounded, paced operation at a time. Bind actions
  to the same screen, menu, connection and expected synchronization state.
  Re-evaluate after observed corrections. Stop on interference, inventory
  change, screen close, disconnect, timeout or denial. Avoid speculative
  rollback and never drop cursor contents to complete an operation. Verify
  a safe stop on each supported menu. Decline sorting when safe sequencing
  cannot be established.
- **ISort3 — Multiplayer and acceptance.** Recommend per-server opt-in
  with a localized notice about server rules, and singleplayer-first
  defaults. Test throttling and refusal with deterministic fixtures and
  ordinary vanilla traffic. No bypass, traffic obfuscation or automatic
  retry against denials. Check interaction with Mouse Tweaks and recipe
  overlays. Assert conservation and server/client agreement.

**[Approved 2026-12-14, IS1]** The PO brief authorizes all three batches
for Fabric 26.3 and 26.4. Sort player storage independently from vanilla
single/double/trapped chests, barrels, ender chests and shulker boxes.
Exclude specialized slots, default to protecting the hotbar and allow
individual exclusions. Require explicit remote server consent with a rules
warning. Use localized live Inventory settings and shared contextual rows.

Implementation contract for IS1

- Number slots in display order from 1, hotbar last (28–36). Container
  exclusions refer to positions 1–54 across storage types. Skip protected
  slots in both normalization and ordering.
- Fill earlier compatible stacks first. Sort blocks, food, damageable items,
  then other items by registry ID within each group, or use ID alone.
  Break component ties by first occurrence of the exact identity.
- Simulate left pickups, merges and exchanges before sending. A full grid
  can use the empty cursor as workspace. Require each exchange to end with
  an empty cursor. Reject illegal placements or any unverified transition.
  Pace at one click every three client ticks, at most 318 clicks and 60 s.
  Stop on divergence without replay or cursor disposal.
- QoL → Inventory → Inventory Sort is enabled by default. Player sorting,
  storage sorting, merging and contextual buttons start on. Hotbar inclusion
  and remote prompts start off. The shared layout can hide buttons when
  space runs out. The lower-priority sort row yields to Search. Buttons
  consume presses outside the container, including with a full cursor.
- **SA3.2 compact controls [PO brief 2026-12-17]:** the two large buttons
  ("Sort bag" / "Sort storage") and their layout row are removed. Small
  icon controls inside the container image replace them: the storage
  control at the right end of the title row, the player control at the
  right end of the inventory label row, and the server-consent control in
  the same place when sorting is not yet allowed. Each has a tooltip naming
  its action. The "buttons" setting and both shortcuts are unchanged.
- While Inventory Tabs shows a Shulker Box in place of the container's
  grid, the storage control is not offered and the storage shortcut does
  nothing, so the hidden storage is never sorted
  ([Inventory Tabs SA3.2](inventory-tabs-v1.md#sa32-interaction-safety-and-ui-refinement-2026-12-17)).
  Placement and glyphs: Q-SA32-1 [Open].
- Both shortcuts start unbound. Minecraft 26.4 assigns R to
  `key.repeatRecipeOrTrade` (local Mojang client, `Options` constructor).
  Its mapping matches Shift+R too. Choose R, G, V, J, K or Y with or without
  Shift in the two setting selectors. K and Shift+K are the test pair.
  Existing mappings, duplicate choices, text focus and installed JEI, REI
  or EMI suppress sort shortcuts. Use the buttons in those contexts.
- Remote sorting requires enabling the server prompt in Settings, reading
  the rules warning and choosing Allow on the current connection. Disconnect
  or disabling revokes it. Never store addresses or permissions. The two
  shortcut enums and slot flags are additive QoL overrides under
  `inventory_sort`, using the existing C1–C12 configuration service.
- Exact vanilla screen, menu, backing slot types and contiguous indices
  are required. Generic storage must match the vanilla chest, double chest,
  ender chest or barrel title key. Renamed generic storage is declined.
  Vanilla cannot authenticate the backing block of an identical server menu.
  Validate all menu slots, cursor, state ID, screen and connection each tick.
  Vanilla predicts clicks locally. No positive acknowledgment is assumed.
  On a correction or interruption leave the cursor to the player or vanilla
  screen close. Never send a compensating click.
- Autonomous cases are `IS1-SORT` (integrated) and
  `AT3-FABRIC-NO-COMPANION` (real TCP), on both modern Fabric targets.

Behavioral inspiration is [TerminalMC ClientSort](https://github.com/TerminalMC/ClientSort).

## Numeric Light Overlay

Provide numeric client-visible block light and a configurable visibility
hotkey. Use the loaded client world. Present sky light as a distinct optional
mode or additional reading if approved. Numeric light and spawn eligibility
are different values. Keep spawn hints explicitly limited to local
surface/space/light evidence, with no claim about server mob caps, spawn rules,
difficulty or custom plugins.

- **Light1 — Data and display.** Sample light at the candidate spawn space
  above a loaded surface, including slabs, water, translucent blocks and
  cave/sky boundaries. Choose a bounded horizontal radius and vertical
  range. Use version render hooks and in-world labels. Skip unloaded data.
- **Light2 — Cache and invalidation.** Cache per chunk section and dimension
  with a generation. Invalidate on light/block updates, chunk load/unload,
  option and world changes. Bound dirty work per tick, avoid stale render
  results across worlds and test rapid updates and movement.
- **Light3 — Acceptance.** Fixed fixtures verify exact values, visible
  radius, drop on chunk unload, updates after light removal and toggle
  behavior under each renderer. No server queries.

**[Approved 2026-12-23, PO]** Block light by default, optional sky light, an
unbound shortcut, bounded ranges and normal occlusion. Specified and
implemented in [Light Overlay V1](light-overlay-v1.md).
Comparable behavior is documented by [shedaniel's LightOverlay](https://github.com/shedaniel/LightOverlay).

## Container Access

A normal right-click on an attached sign or item frame can open its own
container via the ordinary vanilla interaction path. Sneak-right-click
preserves vanilla decoration behavior. Derive the backing block from
vanilla attachment face, sign state, or item-frame attachment position.
Treat standing signs, ambiguous decorations and unrelated adjacent
containers as vanilla interactions. Glow item frames and hanging signs
need exact attachment and version validation.

- **CA1 — Attachment and reach.** Accept a narrowly enumerated recognized
  container and known decoration relation. Resolve from the actual vanilla
  hit, validate normal reach and visibility to the allowed face, and refuse
  intervening blocks or arbitrary targets.
- **CA2 — Input routing.** Route one normal use-on-block through the
  loader/version adapter with no extra server protocol. Preserve offhand,
  held items, vanilla validation and server denial. No retry on denial and
  no reach expansion.
- **CA3 — Acceptance.** Test attachment orientations, both hands,
  sneak behavior, mismatched attachment, occlusion, reach boundary,
  server permission denial, trapped/double-container behavior and
  absence of duplicate use.

The exact matching upstream reference is [ClickThrough by Giselbaer, project
405262](https://www.curseforge.com/minecraft/mc-mods/clickthrough), published
as MIT. Similarly named projects are distinct. Credit behavior only.
**[Approved 2026-12-23, PO]** Credited inspiration, targets, decorations and
held-item behavior. Specified and implemented in
[Container Access V1](container-access-v1.md).

## Screenshot Manager

Organize future screenshots by world or server identity, with a local-only
in-game gallery. Preserve vanilla PNG creation. Associate successful
captures with an opaque stable key and a user-visible display label.
Keep identity separate from filesystem names, with path containment,
symlink handling, validated image dimensions, bounded async loading and
lazy thumbnails. No automatic uploads or external service.

- **SM1 — Local index.** Safe atomic metadata and collision handling.
  Keep ambiguous or imported images separate until policy approval.
- **SM2 — Gallery.** Filter by identity, load thumbnails lazily and cleanly
  recover from missing/corrupt metadata or screenshot files.
- **SM3 — Acceptance.** Isolated tests for server alias, duplicated world
  names, path safety, screenshot failure, bounded decoding and absent
  network calls.

**[Open]** Decide handling for pre-existing captures, privacy of server
labels, and deletion/rename semantics. Schedule at minimum priority.
