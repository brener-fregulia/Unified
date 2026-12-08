# Changelog: Unified: QoL

> **Frozen history (R1, 2026-12-08).** This module is now part of Unified Client; new changes go to
> [client/CHANGELOG.md](../CHANGELOG.md). Paths in this file refer to the former module layout.

All notable changes to Unified: QoL (formerly "QoL: Unified") are documented in this file. Tags use `qol/v<version>`.

The format is based on [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/).
Versions follow the Minecraft-aligned, SemVer-compatible scheme described in
the [versioning policy](../../docs/development/versioning.md). No version has been
released yet.

## [Unreleased]

### Known issues

- **Inventory Search** with **Inventory Profiles Next**: on a large chest the
  search field overlaps one of Inventory Profiles Next's buttons (reported by
  manual QA on Windows 11). Not fixed yet; see KI-IS1 in the
  [Inventory Search spec](../../docs/qol/specifications/inventory-search-v1.md#157-known-issues).

### Added

- **Target Info**: with an optional server companion (**Unified Server
  Fabric** on the server or installed in the same profile for
  singleplayer, or **Unified Server Paper** on a Paper server, whose real
  network interoperability is not yet verified), a Trial
  Spawner in cooldown also shows the exact remaining time ("Cooldown ends in
  29:58", or "Cooldown paused" while the server's ticking is frozen). Without
  the companion nothing changes: "Cooling down", and QoL sends nothing to the
  server. Manual QA for this is pending.
  When the companion says it is busy, QoL asks nothing more until the wait
  it was given has passed, and waits longer each time it hears "busy" again
  (doubling up to 5 s) instead of retrying at its full rate.

- **Target Info** shows more vanilla block details: a mob spawner's mob
  (or "unknown"), a note block's note and instrument, composter level and
  "Ready to collect", whether a hopper is disabled by redstone, cauldron
  levels, and unstable TNT. Only what the server already sends; no timers.
- **Target Info** for Trial Chambers: Trial Spawners show their state
  (Waiting for players, Active, Preparing reward, Ejecting reward, Cooling
  down…), "Ominous", and the mob they spawn; Vaults show their state,
  "Ominous" and "Reward available to you" when the server lists you as not yet
  rewarded. No cooldown time is shown, because the server does not send it.
  Works on any server, nothing to install there.
- **Experimental features**: Inventory Tabs is classified experimental. It
  runs only when **Enable experimental features** is Yes on Unified Settings
  Home (default No) and its own switch is ON. Upgrading keeps your Inventory
  Tabs choice; while the gate is No, the switch is locked and the panel
  explains why. Other features are not affected.
- **Inventory Tabs** (`inventory_tabs`, Inventory, experimental): tabs on
  the player inventory, chests (single, double, trapped and copper), barrels,
  Ender Chests and Shulker Boxes for the containers of those kinds you could
  open by hand right now. Clicking a tab sends the same request as a
  right-click on that block; the server decides, and the new screen appears
  only when the server opens it. Nothing opens beyond your reach or past a
  lock or protection plugin. Tabs are not offered while an item is on the
  cursor, while Shift is held or in spectator mode. Always one row above the
  container (hidden when there is no room above it, never beside it), in a
  fixed order by world position whichever container is open, with Previous
  and Next for many tabs. The settings panel shows a Vanilla / ON comparison.
  Off by default when Inventory Tabs, Inventory Tabs Next or Improved
  Inventory Tabs is installed. Clicking the tab of a locked chest closes the
  current container (the server closes it before checking the lock).
- **Enhanced Statistics** (`enhanced_statistics`, HUD & Information, on by
  default): the Statistics screen gains search (Ctrl+F; names and ids,
  ignoring case and accents), stable sorting in every tab (Items by name by
  default, or by any column; Mobs by killed or killed by; General by value
  inside each unit), unit groups, an optional "hide zeros" filter, numbers
  and units in the game language, exact totals (distance travelled without
  falling, blocks mined, column totals), rows for mined blocks the vanilla
  screen leaves out (such as wall torches), statistics added by mods, and a
  refresh button that asks the server again at most every 2 seconds. The last
  tab and sorting are remembered. It only shows what the server already
  sends; turning it off brings back the vanilla screen.
- **Inventory Search** (`inventory_search`, Inventory, on by default): a
  small search field on the player inventory, chests (including double
  chests), barrels, Ender Chests, Shulker Boxes and hoppers. Matching items
  get a gold frame and the others are dimmed, with a match count; nothing is
  moved and nothing is sent to the server. It matches item names, ids such
  as `minecraft:diamond_sword` and enchantment names, ignoring case and
  accents. Ctrl+F focuses it (left to JEI, REI or EMI when installed); while
  it has focus, inventory keys type text. The query resets when the screen
  closes.
- Target Info shows a placed Shulker Box's contents icon (first occupied slot,
  or the predominant item per Shulker Preview's setting) once you have opened
  that box in the current session, labelled "Contents as last seen".
  Minecraft does not send placed boxes' items to clients, so boxes you have not
  opened show no icon.

### Fixed

- **Target Info** refreshes once per client tick instead of once per game
  tick, so the lines stay current while a server's ticking is frozen
  (`/tick freeze`).
- **Target Info** no longer shows a tamed horse, donkey, mule or llama like
  an untamed one: it now shows "Tamed" (the server never sends their
  owner). For a wolf, cat, parrot or Nautilus whose owner's name is not
  known locally, it shows "Tamed (owner name unavailable)" instead of
  "Owner: unknown player". Owners seen online keep their name for the rest
  of the session, and Minecraft's own local name cache is consulted; no
  online lookup is made.
- Sound Control search ignores accents, so `musica` finds `Música`; any
  whitespace now separates words. Keyboard Map search also treats repeated
  spaces as one and no longer re-reads the action names for every key on
  every frame. Both now use one shared search rule; their results are
  otherwise unchanged.
- Inventory Mouse Tweaks no longer blocks vanilla's Shift + double-click with an
  item on the cursor, which moves every matching stack between a container and
  the player inventory.

### Changed

- **Inventory Search** moved out of the container's title row into its own
  row directly above the container, on every supported screen. Where there is
  no room it shows the search icon in the title row only when nothing else is
  there, or no control at all (Ctrl+F still opens it).
- **Inventory Tabs** and **Inventory Search** now share one layout above the
  container: tabs on top, the search field below them, then the container.
  Either one alone sits directly above the container, and a feature that is
  off leaves no gap. The tabs use the container's full width, so the player
  inventory shows five tabs per page instead of one. In small windows the
  tabs become shorter first; when both rows still do not fit, the search
  field collapses to its icon (Ctrl+F still works) and the tabs keep their
  row. The selected tab only looks joined to the container when no search
  row is between them. After a resize or GUI scale change the tab page
  stays where it was.
- Settings open in the shared **Unified Settings** workspace (key `U` or
  Options → Unified Settings…) with the same layout, controls and auto-apply;
  no intermediate module screen. Configuration file and schema are unchanged.
- The "Open Unified: QoL Settings" key binding is removed. A custom binding of
  it is moved once to **Open Unified Settings** unless that key was already
  customized.

- Requires Fabric Language Kotlin (`>=1.14.2+kotlin.2.4.21`) in addition to
  Fabric API: new code is written in Kotlin. Install it next to the mod.
- Project Unified: the mod is now published as "Unified: QoL" from the
  `Unified` monorepo (module `mods/qol`), and its JAR is
  `unified-qol-<version>.jar`. The mod id `qol_unified`, configuration file,
  key bindings and feature ids are unchanged; no migration is needed.
- Fast IP Ping, server ping optimization and fast world exit moved to
  Unified: Optimizations' catalog.
- Settings workspace visual polish: search box aligned with the workspace, compact
  footer, refined sidebar hierarchy and selection, controls sized to their text
  and consistent comparison boxes.

### Added

- Unified Settings: one **Open Unified Settings** key (default `U`) and a
  **Unified Settings…** button in Minecraft's Options screen list the
  installed Unified mods and open this mod's settings. The mod carries
  Unified Settings (Library) 1.0.0 inside its JAR. The old "Open Unified: QoL
  Settings" key still works for now; M2.1.2 merges it.
- Inventory Mouse Tweaks: right-drag places one item per slot, left-drag
  gathers matching items, Shift + drag moves stacks, and the wheel moves items
  between inventory sections, all through vanilla container clicks. Six
  settings; suppressed by default with Mouse Tweaks, Mouse Wheelie or Item
  Scroller; not active in the creative inventory.
- Zoom: hold (or toggle) Z to zoom the camera smoothly, scroll to zoom
  further (2–14×), with lower mouse sensitivity while zoomed. Nine settings in
  the Controls category; suppressed by default when Zoomify, Ok Zoomer or
  Logical Zoom is installed.
- Settings can declare a rule across several values; a rejected combination
  is explained at the field and never saved.
- Spec-Driven Development documentation: product vision, feature catalog,
  architecture overview, configuration policy and the M0 Platform
  Foundations specification.
- Agent guide (`AGENTS.md`) with decision status labels and engineering rules.
- Versioning, release and changelog policy.
- Minimal Fabric client mod for Minecraft 26.3 (Java 25, Fabric Loader,
  Fabric API) that logs a startup message; English and Brazilian Portuguese
  resources.
- GitHub Actions build verification on Java 25 (no publishing).
- Core feature registry and lifecycle foundation: validated feature and
  setting descriptors, a frozen explicit registry, safe enable/disable with
  rollback and failure records, and desired vs effective settings. No
  features are registered yet.
- Global configuration file `config/qol_unified/config.json` (schema version
  1): validation with safe defaults, preservation of unknown and invalid
  values, backups of corrupt or migrated files, read-only mode for newer
  schema versions and atomic saves.
- Detection of mods declared as conflicting with a feature: such features are
  disabled by default unless the player explicitly chose otherwise, and each
  conflict is logged at startup.
- Settings screen built from native Minecraft widgets, opened with a
  configurable key binding (no default key): categories, search, per-feature
  settings, status and conflict indicators, and Done/Cancel. English and
  Brazilian Portuguese.
- Food HUD (`food_hud`), the first feature: a saturation overlay on the
  hunger bar; blinking previews of the hunger, saturation and estimated
  health that held food would restore (main or off-hand, following vanilla's
  item-use order); food values as icons in tooltips (off, while holding
  Shift, or always); and food and saturation in an optional F3 line. It
  follows the vanilla icon animations, applies settings without a restart,
  and is disabled by default when AppleSkin is installed. It is client-only
  and never shows exhaustion, which the server does not send.
- Chat Heads (`chat_heads`): shows the sender's head, with its hat layer,
  in player chat, either directly before the name (`<[head]Name> text`) or at
  the start of the line. Heads come only from the sender profile sent with
  the message, never from reading names in the text, so system messages,
  command output and plugin broadcasts get no head. It uses vanilla's own
  player-head text glyph and skin cache, changes only the displayed copy of a
  message (signatures, trust indicators, reports and narration are
  untouched), updates messages already in chat when it or its position is
  changed, and is disabled by default when the original Chat Heads mod is
  installed. TAB is not changed.
- Keyboard Map (`keyboard_map`): a visual keyboard of all vanilla and modded
  key bindings, with US (ANSI) and Brazilian (ABNT2) layouts and key names
  from your system. Free keys are gray, keys with one action green, and keys
  shared by several actions red with a count. A searchable, filterable list
  sits beside the keyboard. Selecting a key highlights its actions and vice
  versa. Bindings can be changed, cleared and reset with Minecraft's own
  controls (saved to `options.txt` as usual), with a confirmation before a
  key is shared. Open it from Options → Controls, from the QoL: Unified
  settings, or with an optional key (unbound by default).
- Keyboard Map redesign: a calmer keyboard with muted colors and grouped
  sections, a drawn mouse with clickable left, right, wheel-click and side
  buttons, and one side panel. With nothing selected the panel lists all
  actions. Selecting a key, mouse button or action shows only what belongs
  to it, with Change, Clear and Reset on each action. Search matches are
  outlined on the keyboard. Filters sit in a compact popup.
- Target Info (`target_info`): a compact panel at the top center of the
  screen that names the block or entity under the crosshair, with its icon
  and source mod. For blocks it shows the tools that break it faster, a
  check or cross for the held item based on the game's own drop rules, the
  required tool when the held one falls short, and a thin mining-progress
  bar while breaking. It also shows beehive honey, redstone states (wire
  power, lever, button, lamp, repeater, comparator) and crop growth. For
  mobs it shows health and, for tamed animals, the owner when the client
  knows the name. Players show their name only. Eight settings, all
  applied live. Disabled by default when Jade or WTHIT is installed, unless
  you enable it yourself.
- Sound Control (`sound_control`, new Audio category): lower any individual
  sound from 0% to 100%, or mute it, without touching vanilla's volume
  sliders. Mute keeps the volume you set, also after a restart. A Recent
  tab lists the last 128 sounds heard this session (muted ones included,
  so they are easy to restore). Rules and All sounds tabs, with search by
  name, id or mod, category and mod filters, per-sound reset and Reset all.
  Works for modded sounds too. Changes apply after Done, including to
  sounds that are already playing. Open it from the QoL: Unified settings
  or with the new Sound Control... button in Music & Sound Options. Sounds
  that share one event change together: TNT and Creeper explosions are the
  same sound and can't be told apart. Disabled by default when Extreme
  Sound Muffler, Sound Controller or Decibel is installed, unless you
  enable it yourself.
- Configuration: a map setting type for per-item rules (used by Sound
  Control). Invalid or extra entries are ignored and kept in the file; no
  schema version change.
- Sound Control live preview: moving a slider, muting, unmuting or
  resetting a sound is heard immediately, including on sounds already
  playing, so volumes can be set by ear. Nothing is saved until you confirm.
  Cancel or Escape restores what you heard before, and canceling the QoL
  settings after Done in Sound Control restores the saved rules.
- Shulker Preview (`shulker_preview`, Inventory): shulker boxes in any
  inventory, container, hotbar or creative screen show their main item in
  the top-right corner and a fill bar like the bundle's. Hovering shows a
  summary (main item and total, the other items largest first, used slots,
  total items and kinds); holding Shift shows the exact 9×3 contents.
  Custom names and lore are kept. Uses only what the game already sends;
  nothing is shown when the contents are unknown. Three settings, all
  applied live. Disabled by default when Shulker Box Tooltip or Simple
  Shulker Preview is installed, unless you enable it yourself.
- Shulker Preview: a "Content icon" setting chooses whether the small slot
  icon shows the first occupied slot (new default) or the predominant item,
  and the hover hint now shows "Shift" in gold.
- Unified settings workspace: categories expand into their features in a
  sidebar, and choosing a feature shows all its settings in place, with a
  green ON / red OFF switch, a "Vanilla / QoL ON" example for Food HUD and
  Shulker Preview, and buttons for Keyboard Map and Sound Control. Search
  now also finds individual settings and option names and jumps to them.
  Narrow windows get a collapsible sidebar.
- Settings apply and save immediately: flipping a switch or choosing an
  option takes effect at once, and Back (or Escape) just closes the screen.
  Number fields save when you press Enter or leave the field. If a change
  cannot be saved, nothing is applied and you can retry or undo it. A
  refreshed ON/OFF switch, a "Vanilla / QoL ON" example for Target Info, and
  a tighter settings panel.

### Removed

- The separate per-feature settings screen and its Settings buttons; their
  controls are now part of the settings workspace.
- Done and Cancel in the QoL: Unified settings; changes apply as you make
  them.
