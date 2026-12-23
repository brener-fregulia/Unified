# Light Overlay V1

Numbers on the surfaces around the player that show the client's light
levels. Feature `light_overlay`, "Light Overlay" / "Níveis de Luz", category
HUD & Information, client-only, LIVE.

- **Status:** product direction [Approved 2026-12-23, PO]; implemented
  2026-12-23 (Light1–Light3) for Fabric 26.3 and 26.4. Details marked
  **(default)** are engineering choices made under that brief's §10; the PO may
  change any of them.
- **Origin:** [RM3 brief](rm3-features.md#numeric-light-overlay). Comparable
  behavior: [shedaniel's LightOverlay](https://github.com/shedaniel/LightOverlay).
  No code, texture or text of it was read or copied.

## 1. Approved direction

Block light by default; optional, independent sky light; an editable shortcut,
unbound at first; configurable, bounded ranges with conservative defaults;
normal occlusion; Settings, Keyboard Map and both languages; original
rendering; no server companion. Light levels and spawn hints are separate, and
the overlay never claims that a mob will spawn.

## 2. What a number means

A number belongs to a **space**: a block position without collision directly
above a block with collision. It is the light the client's own light engine has
for that space, the value vanilla's F3 screen shows when standing there.

| Case | Number |
| --- | --- |
| Full block, glass, leaves | Light of the space above, drawn on top |
| Bottom slab, carpet and other low shapes | Light of the block position above, drawn on the low surface |
| Fence, wall | Same, drawn at the height of one block |
| One snow layer | Light of the layer's own position, drawn on top of the snow |
| Floor under water | Light at that position; the water surface has no number |
| Chunk not loaded | None |

**Sky light** is the stored value, as at noon. It does not fall at night or in
rain; the setting's name says "as in daytime".

**Spawn-surface hint (off by default).** A frame, never a color of the number,
marks a space whose block light is at most the dimension's limit for monsters
(sent by the server), that has no fluid, above a block vanilla accepts for a
zombie. Time, biome, sky light, mob limits, difficulty and server plugins are
not considered. The setting calls it an estimate and the feature's note says
what is missing.

## 3. Settings

| Setting | Default | Values |
| --- | --- | --- |
| `show_block_light` | on | |
| `show_sky_light` | off | |
| `horizontal_range` | 12 (default) | 4–32 blocks, a circle |
| `vertical_range` | 6 (default) | 2–16 blocks up and down |
| `spawn_surface_hint` | off | |

Shortcut `qol_unified.key.light_overlay`: unbound, edited in Controls or the
Keyboard Map. It shows or hides the numbers, with a short message above the
hotbar. The choice lasts for the session and is not saved (default). F1 hides
the numbers with the rest of the interface (default).

## 4. Drawing

One flat plate and seven-segment digits per number, built from rectangles: no
font and no texture. Block light is yellow, sky light blue; with both, block
light is on the left. The digits turn in quarter turns to stay upright for the
player. They go through vanilla's gizmo renderer with its depth test, so blocks
hide them; there is no see-through option. No renderer Mixin is used, on either
version.
Vanilla draws opaque gizmos first and does not let them hide the
others, so the plate is opaque and the digits are just short of opaque. The picture is rebuilt only when a reading, the player's block, the
quarter turn or a setting changes. At most 4096 numbers are drawn, nearest
sections first.

## 5. Cache and invalidation

- Readings are kept per 16×16×16 section, only for sections the range touches.
- Each client tick samples at most four missing or changed sections, nearest
  first, plus at most one unchanged section older than 100 ticks, so a change no
  event reported still appears within seconds.
- A section is read again after: a block change in it or just below it; a change
  by the client light engine; light received with a chunk; a chunk load.
- A chunk unload removes its readings at once. Another world or dimension, a
  disconnect, hiding the numbers or turning the feature off empties the cache.
- An old number stays until the new one is known (normally the next tick).

## 6. Compatibility and safety

Reads only the loaded client world. Sends nothing, loads no chunk and stores
nothing in a world. It shows no information the server did not already send,
but some servers may see any light display as an advantage; it is off until
the player presses the shortcut.

## 7. Limits

- The numbers are the client's light. It can lag behind the server for a moment,
  and vanilla can keep a wrong value when a light source changes in the same
  tick its chunk is sent (seen once in the Nether fixture; F3 shows the same).
- Blocks that only pretend to be solid, or data-pack spawn rules, can make the
  hint wrong in either direction.
- Shader packs decide how gizmos look; Iris was not tested.

## 8. Acceptance

`LO-OVERLAY`: a closed stone room in a disposable world; every number shown is
compared with the integrated server's light. Runs with and without Sodium.
Frames are captured from the game loop and their colors counted: the game test
API's own screenshots render outside it and never contain gizmos.

| Id | Criterion |
| --- | --- |
| LO-AC-1 | On by default, shortcut unbound, nothing drawn until it is pressed |
| LO-AC-2 | Exact values around a torch, in the dark, below glowstone and in the Nether, equal to the server's |
| LO-AC-3 | Slab, top slab, glass, leaves, carpet, snow, fence and water as in §2 |
| LO-AC-4 | Removing and placing a light source updates the numbers |
| LO-AC-5 | A ceiling hole gives sky light 15 below and falls by one per block; block and sky show independently |
| LO-AC-6 | Ranges, the number limit and the cache stay bounded, also while moving 150 blocks at a time |
| LO-AC-7 | No reading survives a dimension change, leaving the world, hiding or turning the feature off |
| LO-AC-8 | The hint marks a dark stone floor, not glass and not water |
| LO-AC-9 | Numbers are really drawn, in the right colors; a wall and F1 hide all of them |
| LO-AC-10 | Same results with Sodium |

Unit tests (`LightSectionsTest`) cover the budget, order, invalidation, age,
unloaded chunks and digit shapes.

**Result 2026-12-23:** the Fast profile passes on Fabric 26.3 and 26.4, each
with and without Sodium (validation plan `prerel1`, tasks `light-263b` and
`light-264`: 10 of 10 scenarios, Settings regressions included). NeoForge,
Forge, Iris and other versions are not validated. Manual QA: LO-01 to LO-03.
