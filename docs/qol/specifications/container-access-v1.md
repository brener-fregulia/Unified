# Container Access V1

Right-clicking a sign or item frame attached to a container opens that
container. Feature `container_access`, "Container Access" / "Acesso a
Recipientes", category Inventory, client-only, LIVE, on by default.

- **Status:** scope and behavior [Approved 2026-12-23, PO]; implemented
  2026-12-23 (CA1–CA3) for Fabric 26.3 and 26.4. Details marked **(default)**
  are engineering choices made under that brief's §10; the PO may change them.
- **Behavioral inspiration:** [ClickThrough by Giselbaer](https://www.curseforge.com/minecraft/mc-mods/clickthrough)
  (CurseForge project 405262, MIT). Written from the described behavior; no
  code, text or asset was read or copied.

## 1. Behavior

| Click | Result |
| --- | --- |
| Right-click on an attached decoration | The container opens, as if it had been clicked directly |
| Sneak + right-click | Vanilla: edit the sign, turn the framed item |
| Anything this page does not recognize | Vanilla |

## 2. Which decoration belongs to which container

The block vanilla itself requires as support, never a nearby one:

| Decoration | Container position |
| --- | --- |
| Wall sign | Behind the sign's face |
| Item frame, glow item frame (all six faces) | Behind the frame |
| Ceiling hanging sign | Above the sign |
| Wall hanging sign | **Never resolved:** it can hang from either side |
| Standing sign, banner, painting, modded frame | Never resolved |

Only the exact vanilla block and entity types count; a subclass may attach
differently. Signs of modded woods that use vanilla's wall sign class work.

**Containers:** single, double and trapped chests, copper chests (default: they
are vanilla chests), barrels, Ender Chests and placed Shulker Boxes, all from
the `minecraft` namespace.

## 3. When the click stays vanilla

- The player sneaks or is a spectator.
- Either hand holds something that acts on signs (dye, ink, honeycomb).
- An empty frame while either hand holds an item: vanilla puts it in the frame.
- The sign runs a command when clicked.
- The container is not in the line of sight. The game follows the same ray that
  hit the decoration, ignoring only the clicked sign; the first block it meets
  within the **normal block reach** must be the container (or the other half of
  the same double chest). For a hanging sign the ray goes to the bottom of the
  container above. A decoration in reach with its container out of reach stays
  vanilla.

## 4. Settings

`wall_signs`, `item_frames` and `hanging_signs`, all on. With ClickThrough or a
mod derived from it (id `clickthrough`) the feature is off by default, as for
every known conflict.

## 5. How the click is sent

One Mixin wraps the two calls inside the player's own right-click
(`Minecraft.startUseItem`): the use of a block and the interaction with an
entity. When §2 and §3 agree, that one call becomes vanilla's normal use of the
container with the main hand, with the real hit on the container. There is no
extra packet, custom channel, retry or permission check on the client: the
server validates it like any direct click. The result ends the click, so the
held item and the other hand are never used as well.

Clicks other mods make through the game's API are not changed.

## 6. Servers

- Protection plugins see a normal use of the container.
- **Sign shops** on chests: a plain right-click now asks for the chest. Sneak to
  use the sign, or switch `wall_signs` off. The feature's note says so.
- A server that checks lines of sight strictly may dislike a click "through" a
  sign. None was found or tested.

## 7. Limits

- Signs on a container are edited by sneaking with empty hands.
- NeoForge, Forge and Minecraft versions other than 26.3 and 26.4 are not
  validated.

## 8. Acceptance

`CA-ACCESS`: the integrated server records every interaction it receives, so
each case proves the target and that there was exactly one. `CA-TCP`: a Fabric
dedicated server without any Unified mod, in its own process.

| Id | Criterion |
| --- | --- |
| CA-AC-1 | Every container of §2 opens through a wall sign |
| CA-AC-2 | All four sign directions, all six faces for both frame types, a ceiling hanging sign |
| CA-AC-3 | A double chest opens whole, also when the line of sight meets its other half |
| CA-AC-4 | Sneaking keeps vanilla for signs and frames |
| CA-AC-5 | Dye, honeycomb in either hand and items for empty frames keep vanilla; blocks and throwable items in both hands are not used |
| CA-AC-6 | Sign on another block beside a chest, standing sign, furnace, wall hanging sign, command sign: vanilla |
| CA-AC-7 | A block in the way, or the container out of reach: vanilla |
| CA-AC-8 | A locked chest: one refused use, nothing else |
| CA-AC-9 | Each setting and the feature switch work at once |
| CA-AC-10 | Over TCP: opens once; spawn protection refuses exactly as a direct click; a locked barrel gets one attempt; the framed item never turns |

**Result (2026-12-23):** every criterion passed on Fabric 26.3 and 26.4,
in the integrated server (`CA-ACCESS`) and against a real dedicated server
over TCP (`CA-TCP`), with the feature's regressions, in Fast acceptance runs
`run-raeikazs` (26.3) and `run-t77vm1dc` (26.4). This is not release
qualification. Paper was not run for this feature: the client sends one
ordinary vanilla interaction, but that is untested there.
