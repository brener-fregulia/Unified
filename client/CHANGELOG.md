# Changelog: Unified (Unified Client)

All notable changes to Unified Client (mod id `unified_client`) are documented in this file. Tags use
`client/v<version>`. Earlier, the client was three separate modules; their histories are kept unchanged in
[history/](history/): [Unified: QoL](history/qol-CHANGELOG.md), [Unified: Optimizations](history/optimizations-CHANGELOG.md)
and [Unified Settings](history/settings-CHANGELOG.md). Their `[Unreleased]` entries describe the features this client
now contains.

The format is based on [Keep a Changelog 1.1.0](https://keepachangelog.com/en/1.1.0/). Versions follow the
[versioning policy](../docs/development/versioning.md). No version has been released yet.

## [Unreleased]

### Known limitations

- **REI on NeoForge 26.2, 26.3, 26.4 and 26.4.1**: Unified Search does not take part in REI's search. A fault in REI 26.2.820,
  26.3.825 and 26.4.827 for NeoForge closes the game when a submenu of its filter button opens, which is where Unified
  would be chosen. Unified Settings says so. REI's own search and Unified Search everywhere else work, as does REI on Fabric.
- **NeoForge has only beta builds** for Minecraft 1.21.2, 1.21.6, 1.21.7, 1.21.9, 26.1, 26.1.1, 26.4 and 26.4.1, so Unified's
  compatibility there is beta too. The mod list names the NeoForge build it was tested with.
- **Shulker Access on Fabric before Minecraft 26.1** works in single player since the correction below, but is not tested on servers
  with Unified Server yet (BL-SA1).
- Shulker Access on Paper needs Unified Server Paper on Paper 26.3 build 273, 277 or 278, with the provider and the
  `unified.shulker_access` permission granted by the server (SA4); the Unified Server settings text now says so.
- Shulker Access checks the actual inventory backing before moving items.
  Unknown implementations, including Lithium hopper storage, stay read-only
  with a localized explanation. Shulker Preview remains available.

### Added

- **NeoForge** (each supported Minecraft 26.x version): the same Unified Client JAR now also starts on NeoForge, with the same features and
  configuration files as on Fabric.
- **Forge** (each supported Minecraft 26.x version): a separate file, `unified-client-<version>-forge.jar`, with the same
  features and configuration files. It can be installed together with Unified Server for Forge.
- **Minecraft 1.21.11 to 1.21** (Java 21) have their own builds, with one file per loader: Fabric, NeoForge and Forge.
  There is no Forge file for 1.21.2, because Forge has no release for it, and NeoForge has only beta releases of it.
  Before 1.21.11 Unified Search works inside JEI on 1.21.1 only; the other JEI versions there cannot be extended. The Forge file for
  1.21.9 and earlier contains MixinExtras, which Forge does not bring there.
- **Before Minecraft 1.21.9** Enhanced Debug colors the F3 text from a list in Unified Settings, because the F3 + F6
  screen does not exist there, and Chat Heads draws its heads itself.
- **Minecraft 26.4.1, 26.2, 26.1.2, 26.1.1 and 26.1** have their own builds. Each build now starts only on the exact
  Minecraft version in its file name. On 26.1 and 26.1.1 the JEI search integration is absent, because no JEI release
  there offers it; REI works.
- **Import and export**: Unified Settings Home saves your Unified settings and key bindings to one file and loads them in
  another instance, Minecraft version or loader. A preview shows what would change; the import applies the next time
  the game starts, after a backup that undoes it.
- **Update checks**, off by default: Unified Settings Home shows the installed version, the newest version for your
  Minecraft and loader, and when it was last checked. "Check now" asks once; automatic checks run at most once a day
  when the game starts. Only answers signed by the project count. Unified never downloads or installs an update, and
  shows nothing during play. Development builds cannot verify releases yet and say so (UPD2).
- **Container Access**: right-click a sign or item frame attached to a chest, barrel, Ender Chest or Shulker Box to open
  the container behind it; sneak to use the sign or frame itself. On servers with sign shops, sneak or turn off wall
  signs in its settings. The idea comes from the ClickThrough mod.
- **Light Overlay**: press a key you choose to see light levels as numbers on the surfaces around you. Block light by
  default; sky light, the ranges and a frame around dark surfaces where monsters may be able to spawn are options.
- **JEI and REI** search now uses **Unified Search** while it is on: names in your language or in English, without
  accents, historical names and small typos, in addition to everything the viewer finds itself. Its filters, tags,
  order and shortcuts are unchanged, and the switch takes effect at once. In REI, choose "Unified" once as its input
  method; the Unified Search page in Unified Settings explains how. Both viewers stay optional (RV3).
- With JEI, the experimental Inventory Tabs can again stand beside a tall chest; JEI moves its bookmarks aside (RV3).
- JEI and REI also work with Unified on NeoForge, and JEI on Forge for 1.21.1, wherever the viewer has an official build
  with the needed API (RV4).
- On Minecraft 1.21 and 1.21.1, EMI's panels leave room for Unified's search field and tabs. EMI keeps its own search,
  because its API does not allow a live switch, and keeps `Ctrl+F` (RV4).
- Enhanced Debug (ED0–ED2): a color swatch beside each text entry of the F3 + F6 debug options opens a color
  picker (presets, hex, sliders, reset, restore palette defaults); the F3 overlay uses a restrained semantic
  palette by default. Vanilla modes and profiles are unchanged; turning the feature off restores vanilla colors and
  keeps saved choices.
- Unified debug metrics, configured in a new section of the Enhanced Statistics settings with Off / Overlay /
  Always and a color. The first one counts the mobs in the targeted mob's block by type (for example
  "Piglin ×24"), as a label above the group and as F3 lines. In multiplayer it counts only the entities the client
  tracks. It shows with the F3 overlay by default (ED2.1).
- Unified Settings search finds the Unified debug metrics, on the Enhanced Statistics page (ED2.1).
- Shulker Access gestures (Shift-drag, right-drag distribution, the wheel and other multi-step gestures) now recover
  when the server is briefly busy: the step waits a moment and is rebuilt from what is shown, never resent; it still
  stops if the menu closes, the tab changes, access is lost or the items change (SA4.1).
- A single Shulker Access click on a box cell (panel or tab), or a Shift + click into the box, now recovers the
  same way when the server is briefly busy, instead of needing another click. It is retried only while the
  clicked slot and the cursor are unchanged, and never after the box was refreshed (SA4.1).
- The Unified Server settings list the new server key `limits.shulker_access_tick_micros` in English and
  Portuguese (SA4.1).
- **Keyboard Map** filters actions by mod and highlights free inputs across all registered controls.
  Inspect Ctrl, Shift, Alt and Super together, see contextual Unified shortcuts and check which actions
  share a key before changing it. Clear filters to return to the full map.

- **Inventory Search** now counts matching items across stacks, Shulker Boxes and bundles. Hover over the count
  for a breakdown. A ≥ sign marks a partial result. **Shulker Preview** shows the matching quantity and highlights
  the corresponding slots while searching inside containers. The Shulker Access panel shares those highlights.

- **Chat Heads** shows a head after each known player name in command suggestions when the command identifies
  a player argument. The new **Heads in command suggestions** option is on by default. Completion and command
  text stay unchanged. With the external Chat Heads mod installed, Unified leaves both messages and suggestions
  to that mod to prevent duplicates.

- **Enhanced Statistics** search now uses **Unified Search** while that feature is on. In General, Items and
  Mobs you can type names in your language or in English, any word order, with or without accents, and a small
  typing mistake still finds the row when nothing matches exactly. Items also understand their aliases (for
  example "Isqueiro" for Flint and Steel in Brazilian Portuguese), `namespace:id` and `#tag` queries. Results keep
  your chosen sort order, group and hide-zeros filters. With Unified Search off, Enhanced Statistics keeps its
  basic name-and-id search; nothing else about the screen changes.

- **Effect HUD** now pulses a thin red outline around each effect with less than five seconds left.
  Infinite effects keep their usual appearance. Turn off **Expiration warning** on the Effect HUD page
  to hide the outline.

- **Zoom Lock** is on by default in Hold mode. Scroll while holding Zoom, then release to keep the adjusted
  view. The wheel now changes hotbar slots until you press Zoom again to exit. The HUD shows your assigned
  key. Turn off **Lock zoom after scrolling** to always exit on release.

- **Shulker Access** in singleplayer on Fabric 26.3 and 26.4. In an open chest, barrel, trapped chest, Ender Chest
  or double chest, select a box's tab (Inventory Tabs) and move items in and out with ordinary clicks.
  Shift-click in the box extracts to your inventory; Shift-click on your stack moves it into the shown box.
  For boxes in your inventory, hold Alt and scroll to select an item in Shulker Preview or a compact indicator
  if Preview is off. Alt-click takes the selection. Alt + right-click inserts a held stack. An optional floating
  panel (off by default) opens on middle-click; Escape closes it first.
  The integrated server checks each move and expires access tokens after 600 server ticks. A box never goes into another box. Dedicated Fabric requires the server's opt-in policy, permission and a fresh
  schema 2 observation. After a refresh, check the contents before clicking again. Settings: QoL → Inventory
  → Shulker Access.

- **Unified Settings: Unified Server module** (SC9.3). A new module next to QoL and Optimizations. Overview shows
  whether the world has a Unified companion, the negotiated protocol, limits and capabilities, the server's product,
  platform and Minecraft versions, and, for administrators, its checks and counters. Configuration lists the server's
  settings by category: readable with the admin permission, editable with the configuration permission. Edits are
  checked before sending and applied one at a time, each against the server's revision; the page says which values
  were saved and which were not when a change conflicts, is refused or gets no answer. Undo discards unsaved edits;
  Reload re-reads the server's file. Switching the companion off from here reports the ended session instead of a
  success. Without a companion, or for players without permission, nothing can be changed.

### Fixed

- **Portuguese texts** call blocks what Minecraft calls them: Baú de Ender, Gerador do Desafio, Caixa de Shulker (BL-TR1).
- **Shulker Access on Fabric before Minecraft 26.1**: on an installed game it refused every storage, because it looked for the
  game's fields under names that only development launches have (BL-SA1). Nothing was moved or lost.
- **Unified Server settings**: when the server answers that it is busy, Apply and Reload now try once more after 1.5 seconds,
  as specified, before they report it. Unsaved edits are kept either way.
- Forge on Minecraft 1.21.9: the game no longer fails to start with Unified Client.
- Minecraft 1.21 to 1.21.5: the "Recent" list of Sound Control now also shows the sounds you muted, as on newer versions,
  and muting a playing loop, music or record no longer ends it: it is heard again when you unmute it.
- Minecraft 1.21 and 1.21.1: turning the wheel over a bundle in an inventory no longer takes an item out of it and leaves
  the bundle on the cursor. The bundle stays where it is.
- NeoForge on Minecraft 1.21 to 1.21.4: Unified Search and Inventory Search now follow a change of language or resource
  packs; before, they kept the names and aliases of the former language until the game was restarted.
- NeoForge on Minecraft 1.21.x: the companion library inside the JAR was built with Fabric's internal names, so the game
  failed as soon as it was used. It now has NeoForge's, and the packaging check refuses such a library.
- **Shulker Access:** a click on a shown Shulker Box right after placing or picking up another stack could be refused.
  Unified Client used an authorization it had asked for before that click. No item was lost or duplicated.
- **Shulker Access on Fabric and Forge** (Minecraft 1.21.9 and later): in singleplayer and LAN worlds a request could be
  handled before an earlier click.
- **Shulker Access:** with the floating panel open, the number and drop keys acted on the slot hidden under the panel;
  now they belong to the panel, and the number and offhand keys swap its cells. A digit typed in the search field no
  longer swaps the box cell under the pointer. Alt + click, Alt + Shift + click and the swap keys now wait and try
  again when the server is briefly busy, like the other clicks (SA5).
- **FastQuit:** if a Realms world finished downloading at the same moment as you left another world, the game could
  forget that the second world was still being saved, and closing it might not have waited. Found by review; no report
  of it happening (REV-001).
- With REI installed, `Ctrl+F` on a container screen now focuses REI's search; before, it did nothing. While a recipe
  viewer hides its panel, `Ctrl+F` focuses Inventory Search again (RV3).
- **Inventory Tabs** (experimental): items could move out of the hidden container when another
  inventory mod (for example a Shift + drag "swipe" feature) acted on slots behind a shown Shulker
  Box. No input or click can reach the hidden container any more. A box tab also no longer
  switches back to the container's grid, or looks selected while the grid is shown, after an
  insertion or a server synchronization.
- **Chat Heads** no longer adds a second head when the external Chat Heads mod is installed, even if you
  explicitly enabled Unified's feature. Unified keeps your switch and position for when you remove that mod.
  While it is installed, chat heads depend on its settings.

- **Target Info no longer shows a blank title for unnamed mobs** (BUG-TI-02). A mob whose custom name is empty or
  only spaces now shows its regular localized name (Wolf, Horse, Skeleton Horse...); a real custom name still wins.
  The name follows the game language and resource packs (BUG-TI-02.1). When a resource pack blanks an entity's name
  (some GUI packs do this to hide the horse inventory title), Target Info now shows the next readable name in your
  language, from a lower pack or the game's own translation, instead of the English name (BUG-TI-02.2). English is
  used only when your language has no readable name, and the registry identifier only when no language does. The
  pack's blank name still applies everywhere else in the game. The language files are read once per language or
  resource reload, not every frame, and the pack that blanked the name is logged once per entity type.

- **Target Info no longer overlaps the Player List** (BUG-TI-01). On multiplayer servers the overlay and the list
  shown while the Player List key is held used the same area at the top of the screen. Target Info now steps aside
  while the list is shown, and comes back as soon as it closes; a remapped Player List key works the same way.

- **Unified Server: switching the companion off** (SC9.3.1). The settings page says the companion is off only after
  the server confirmed the change; when the session ends before the answer, it says the outcome is unknown, and a
  session the server ended by itself is no longer reported as this player's change.

### Changed

- **FastQuit** says "World closed" ("Mundo fechado") instead of "World saved" when a world finished closing in the
  background. It is true even when the server reported an error while closing; errors are still logged, and a chunk
  that cannot be saved still shows Minecraft's own message (Q-TR1-1).
- **Food HUD's F3 line is a Unified debug metric** (ED2.1). The food and saturation line is configured with the other
  Unified debug metrics in the Enhanced Statistics settings: Off, Overlay or Always, and its own color. It shows with
  the F3 overlay by default and draws only while the Food HUD and Enhanced Debug are on. Its row in the vanilla
  F3 + F6 options and the Food HUD's "Food values in debug screen" setting are gone. The line itself is unchanged.

- **Inventory Tabs** (experimental) now shows the open chest, barrel or Ender Chest first, then one tab
  per Shulker Box stored in it. Selecting a box shows its contents in place of the container's grid, and
  your inventory stays usable. Hover a box for a small tab button. Escape or the first tab returns. Moving
  items uses Shulker Access; without it the box is read-only. Inventory Search keeps one total and marks
  matching boxes. The navigation between nearby containers was removed, with its competing-mod rules.
  Your on/off choice is kept.
- **Inventory Tabs** (experimental): a double chest's box tab now uses a compact single-chest layout
  with your inventory moved up; the container's tab restores the full layout. When there is no room
  above a container (for example a double chest at GUI scale 3 in a 720p window), the tabs form a
  column on its left. The first Escape from a box returns to the container and selects its tab; the
  second closes. A read-only box shows a small lock with the reason instead of a long message.
- **Inventory Tabs** (experimental) appears only where the server lets you change Shulker Boxes
  (Shulker Access). Elsewhere, including vanilla and Paper servers, unsupported storage and containers
  without boxes, there are no tabs; Shulker Preview still shows box contents. If access ends while a
  box is shown, the container comes back with a short message.
- **Inventory Tabs** (experimental): the container's tab shows its real name ("Chest", "Large Chest",
  "Barrel", "Ender Chest", "Trapped Chest" or the custom name you gave it) instead of "(container)".
  While a box is shown, the window title is the box's name.
- **Inventory Tabs** (experimental): Mouse Tweaks gestures work over a shown box: right-drag places one
  item per slot, left-drag collects, Shift + drag moves stacks in and out.
- **Inventory Tabs** (experimental): over a shown box, the scroll wheel moves one item at a time between
  the box and your inventory, following Mouse Tweaks' wheel direction and search order. It needs a server
  with this version of Unified Server or a singleplayer world; elsewhere the box's lock explains why.
- **Inventory Tabs** (experimental): double-click collects every stack of the item from the box and
  your inventory, and Shift + double-click moves them all across, like a placed Shulker Box.
- **Inventory Tabs** (experimental): a gesture interrupted by an update to your inventory checks the
  box again and continues, instead of silently leaving steps out. When continuing is not safe it stops
  and says so. The tabs no longer appear as a column on the left when JEI, REI or EMI is installed.
- **Inventory Tabs** (experimental): over a box cell, the number keys and the offhand key swap the cell
  with that hotbar slot or your offhand, and an even left-drag split works across the box's cells and your
  inventory, each applied all at once or not at all. They need a server with this version of Unified
  Server or a singleplayer world; elsewhere the box's lock explains why. Dropping from a box cell is not
  available yet: the lock explains it and nothing is dropped.
- **Inventory Tabs** (experimental): a gesture that has to check the box again keeps moving only the item
  it started with, and stops when that item changed.
- **Inventory Sort** is suspended and not included in this client. Your saved Inventory Sort
  preferences are kept.

- **Brazilian Portuguese: Unified Server wording.** The Unified Server tab of Unified Settings no longer calls the
  server component "companheiro". It now says "Unified Server" (for example "Unified Server ativado", "Conexão
  estabelecida com o Unified Server.") and "módulo do servidor" where the reference is generic. Only the
  Portuguese text changed; the English text, settings and behavior are unchanged.

- **Unified Settings: module selector** (SC9.3). Modules are now tabs at the top of the workspace, and the sidebar
  lists only the selected module's categories. Each module remembers its own last page; switching modules keeps unsaved
  edits. Left and Right move between tabs. Search still covers every module and groups results by module.

- **Unified Server: live capability changes** (SC9.2). When a Unified server turns a provider on or off, the client
  renegotiates at once instead of waiting for the next connection. The client also speaks the server's typed
  administration messages, which the Unified Server module uses (SC9.3).
- **Target Info: mob timers from a Unified server** (TI-E1). Babies show when they grow up, parents when they can breed
  again and how long they stay in love, zombie villagers being cured an upper bound for the cure, chickens their next
  egg, armadillos their next scute (Fabric servers) and villagers how many times they restocked today. Age-locked mobs
  say so, even without a companion. A new "Entity timers" setting hides these rows. When a horse needs both its owner
  and its timers, one request carries both.
- **Target Info: block progress from a Unified server** (TI-B1). Furnaces, blast furnaces and smokers show cooking
  progress and remaining fuel; brewing stands brewing progress and fuel uses; beehives and bee nests how many bees are
  inside; comparators their output (Fabric servers); lecterns the current page. Percentages appear only when the
  server knows the total, and times count down locally. Never items, recipes or book text. A new "Block progress"
  setting hides these rows; without a companion nothing changes. A furnace that cannot smelt (full output) no longer
  shows a countdown; a Paper server's comparator is no longer re-asked on every look.
- **Target Info: owners from a Unified server** (TI-O1). When the game itself cannot name a tamed animal's owner
  (horses, donkeys, mules and other horse-family animals never send one), Target Info asks a Unified server companion
  for that one animal and shows `Owner: <name>`. Owners the client already knows are never asked for, nothing is asked
  for wild animals or with "Show owner" off, and answers are reused for a minute. Without a companion, or if the server
  withholds names, the existing "Tamed" and "Tamed (owner name unavailable)" wording stays.
- **Target Info: entity details** (TP4). Villagers and zombie villagers show their profession and trade level; horses,
  donkeys, mules, skeleton and zombie horses their top speed (blocks per second) and jump height (blocks); llamas their
  strength; any mob its armor and armor toughness when it has some; young mobs "Baby"; a zombie villager being cured
  "Converting to a villager". Lecterns say whether they hold a book and jukebox whether they hold a disc. Everything
  comes from what the game already sends, so it works on any server and never asks a Unified server companion. A new
  "Entity details" setting hides these rows.
- **Documentation links in Unified Settings** (RM2). A feature with a page on the official website shows a
  Documentation button next to Back, and Home has a Changelog entry. Both open the page in your language (Portuguese
  for Português (Brasil), English otherwise) only after Minecraft's usual link confirmation. Nothing is downloaded in
  the background.
- Minecraft 26.4 Fabric development build alongside 26.3. Both builds use the same feature ids, controls,
  translations and instance-local configuration files. Switching versions requires no configuration conversion.
  Since MV2.2 the 26.4 build is made from shared sources and small version adapters instead of source patches; its
  behaviour is unchanged.

- **Server data in singleplayer without a server mod** (SC8). In singleplayer and as LAN host, Unified now answers its
  own Target Info questions from your integrated server: the exact trial spawner cooldown and placed Shulker Box
  contents work without installing Unified Server Fabric. Only the host benefits; LAN guests stay client-only unless
  the host installs Unified Server Fabric. Nothing is installed or changed in the world.
- **Target Info: placed Shulker Box summaries** (SC8). Where the server can answer (your own world, or a server whose
  companion enables it), a Shulker Box shows its representative item, Shulker Preview's two bars and "Contents: N/27
  slots · M items" without opening it, updated while you look at it. Without a server answer the "Contents as last
  seen" behaviour is unchanged; when the server withholds a box's contents (for example a locked box), nothing about
  them is shown, not even what you saw earlier.
- **Armor HUD** (`armor_hud`, HUD & Information, on by default). Your helmet, chestplate, leggings and boots in four
  hotbar-style slots beside the offhand slot (mirrored for left-handed players), drawn like in the inventory with
  glint and durability bars, Elytra and pumpkins included. Missing pieces leave their slot empty; nothing is shown
  when you wear nothing, with F1, in spectator mode or when the window is too narrow. Settings: "Show slot
  backgrounds" (off by default: only the pieces, their glint and bars), "Show numeric durability" (off by default)
  with "Numeric durability position" (above or below the pieces, never cut off at the screen's edge) and "Numeric
  durability scale" (50, 75 or 100 %, default 75 %); position and size are greyed out while numbers are off. The
  Settings sample follows all of them.
- **Enhanced Item Tooltip** (`enhanced_item_tooltip`, Inventory, on by default). Tools, weapons, armor and Elytra show
  "Durability: X / Y" without F3+H, undamaged ones too, never twice with F3+H. Enchantment lines on items and
  enchanted books show the level next to the enchantment's maximum ("Efficiency IV/V", "Mending I/I"), modded and
  datapack enchantments included, with vanilla's colours and order. Settings: "Show durability", "Show maximum
  enchantment levels" (off restores the game's lines) and "Use Roman numerals" (Arabic when off; greyed out while
  maximum levels are off). A weapon's attack damage line includes its enchantments' bonus, read from the enchantments'
  own definitions so datapacks count ("Attack Damage: 8 + 2.5 = 10.5" for a netherite sword with Sharpness IV); bonuses
  that only apply to some mobs (Smite, Bane of Arthropods) are left out. Setting "Show enchantment damage bonus" (on by
  default; off restores the game's line).
- **More visual comparisons in Unified Settings.** Effect HUD, Armor HUD, Enhanced Item Tooltip, Inventory Search and
  Chat Heads now show a "Vanilla / QoL ON" sample; Food HUD's sample follows its saturation and food-preview settings
  and Shulker Preview's shows a box where its two bars differ.
- **Effect HUD** (`effect_hud`, HUD & Information, on by default). The game's own status-effect icons at the top right
  get a thin bar along their bottom edge showing how much of each effect's time is left (full and dashed for effects
  that never end) and the effect's level in the corner, in Roman (I to CCLVI) or Arabic numerals. Settings: "Show
  duration bar", "Show effect level" and "Use Roman numerals" (greyed out while the level is hidden). Everything else
  about the icons stays as in the game; an effect already running when you join a world starts with a full bar.
- **Unified Search** (`unified_search`, Search category since US2.2, on by default). The vanilla creative inventory search and recipe
  book also find items by their English names (for example `elytra` while playing in Portuguese), by verified former
  names (`isqueiro` for Flint and Steel), without accents, with words in any order and, only when nothing else
  matches, with a small typo (`elyrta`). The game's own results always come first and unchanged; `#tag` and
  `namespace:id` searches are left to the game; the recipe book still shows only known recipes usable at that grid,
  and the craftable filter is unchanged. Turning it off in Unified Settings restores the game's search at once.
  Not used in JEI's search.
- **Inventory Search finds more** (US2.1). It now uses Unified Search's matching with its own switch: English names
  while playing in another language, former names (`isqueiro`), words in any order and language and, when nothing
  else matches, small typos. `#minecraft:logs` or `#logs` marks the items of a tag and `minecraft:oak_log` searches
  registry ids, as in the creative inventory. Names, ids and enchantments are still found as before, and only slots
  are marked. The search field is now as wide as the slot columns (where there is room), so longer queries such as
  `minecraft:diamond_pickaxe` fit.
- **Inventory Search looks inside Shulker Boxes and bundles** (US2.2). A box or bundle holding a matching item gets
  a turquoise frame with how deep the item is (1 directly inside, 2 inside a bundle inside it, and so on); a slot
  whose own item matches keeps the yellow frame. Names, English names, former names, typos, tags and ids work inside
  them too. The count is the number of framed slots. A new setting, **Search inside containers** (on), turns it off.
  Only what the game already shows about the item is read; nothing is moved.

- **Mod Menu support (optional, Fabric).** With [Mod Menu](https://modrinth.com/mod/modmenu) installed, Unified's
  Configure button there opens Unified Settings, and Back returns to Mod Menu. Tested with Mod Menu 21.0.3. Mod Menu is
  not included and not required; Options → Unified Settings… and the U key keep working with or without it.

### Changed

- **Shulker Preview shows two capacity bars.** The compact and Shift previews end with two thin bars: how full the
  box is by item count (each item's own stack limit, so swords and signs count correctly) and, in turquoise below it,
  how many of the 27 slots are taken. A box whose slots are all taken by partial stacks shows a full turquoise bar
  and a partly filled upper bar. The bar on the inventory slot now has the same turquoise line right below it.

- **Search category.** Inventory Search and Unified Search moved from Inventory to a new **Search** category in
  Unified Settings. Their settings and saved choices are unchanged.

- **One client mod (R1).** Unified: QoL, Unified: Optimizations and Unified Settings are now one mod, **Unified**
  (`unified_client`), in one JAR, `unified-client-<version>.jar`. It replaces `unified-qol-*.jar`,
  `unified-optimizations-*.jar` and the standalone `unified-settings-*.jar`. Every feature, default and experimental
  setting is unchanged; Inventory Tabs stays experimental and off unless experimental features are enabled.
- **Unified: Optimizations is now written in Java** (R2.1). No behavior, setting or file changes (Fabric Language
  Kotlin stayed required until R2.4).
- **Unified: QoL is now written in Java** (R2.2). No behavior, setting or file changes; all 11 features, their
  identifiers and the configuration files are unchanged, and Inventory Tabs stays experimental (Fabric Language
  Kotlin stayed required until R2.4).
- **Unified Settings is now written in Java** (R2.3). No behavior, setting or file changes: the workspace, Home,
  search, experimental gate, Settings key and Options button work as before, and `config/unified_settings/config.json`
  is read and written in the same format, unknown keys included. No Unified code uses Kotlin any more.
- **Fabric Language Kotlin is no longer required** (R2.4). Unified is Java only and runs with Fabric Loader and
  Fabric API alone. You can remove Fabric Language Kotlin unless another mod needs it; Unified also works with it
  installed. No setting, file or feature changes.
- **Fabric only, as before.** The client runs on Fabric with Fabric API. NeoForge is not
  supported yet.
- **Unified Settings remembers which groups are open.** Collapsing or expanding Unified: QoL, Unified: Optimizations
  or any category in the sidebar is kept when you reopen Unified Settings and after restarting Minecraft. A search
  does not change what is remembered, Home never opens a group by itself, and a remembered last feature still opens
  its own group so you can see it. Stored with your other Unified Settings preferences in
  `config/unified_settings/config.json` (`sidebar_expansion`); older files simply start as before.

### Migration

- **Configuration schema 2** (ED2.1). On first start, `config/qol_unified/config.json` is backed up to
  `config/qol_unified/backups/` and migrated once. The Food HUD's F3 line keeps your choice: Off if "Food values in
  debug screen" was off; otherwise the mode saved in F3 + F6 (Always, In Overlay or Off) and its F3 + F6 color.
  Without a saved choice it uses the new default, Overlay. `debug-profile.json` is only read, never changed. The
  mob count keeps any customized choice. Off with the default color cannot be told apart from never set, so it
  becomes Overlay. Earlier builds open the migrated file read-only.
- No conversion is needed: the client reads `config/qol_unified/config.json`,
  `config/unified_optimizations/config.json`, `config/unified_settings/config.json` and the key bindings in
  `options.txt` exactly where the separate mods kept them, unknown keys included. Remove the old Unified JARs and add
  the new one ([client README](README.md#upgrading-from-the-separate-unified-mods)).

### Removed

- The separately installable Unified Settings library and its `unified-settings` entry point for other mods: Settings
  is now internal to the client.

### Fixed

- **Chat Heads: settings preview faces.** The sample messages from Alex and Steve now show Alex's and Steve's own
  default skins; before, the preview showed other default skins. Chat in game is unchanged.
- **Unreadable settings files are never lost** (MV1). When the Optimizations or Unified Settings file cannot be read
  more than once, each unreadable copy is now kept (`config.json.invalid`, then `config.json.invalid.2`, ...) instead
  of the newest replacing the previous one.

- **Enhanced Item Tooltip: enchanting table offers** (ET1.1). The enchantment shown in an enchanting table offer
  now uses the same level format as item and book tooltips ("Lunge 3/3 . . . ?", Portuguese "Estocada 3/3 . . . ?"),
  following "Show maximum enchantment levels" and "Use Roman numerals", with each enchantment's own maximum (custom
  and datapack enchantments included). Costs, the "?" uncertainty, colours and hidden offers are unchanged, and
  nothing is predicted or asked of the server.

- **Server data on Paper servers** (SC8.1, BUG-SC8-01). Unified now starts the companion handshake only after it has
  told the server which channels it listens on. Before, the handshake could reach a Paper server first and Paper
  silently dropped the answer, so the exact trial spawner cooldown and Shulker Box summaries never appeared on Paper
  although the server listed a session. A request the connection did not accept is no longer counted as sent.
- **The "Unified Settings…" button in the game's Options screen** no longer sits alone in a corner (noticeable in Full
  HD). It is now centered between the FOV/Online row and the options grid, as wide as the two button columns, at every
  window size and GUI scale, and is placed again when the window is resized. With the keyboard, Tab reaches it right
  after Online. When another mod already uses that space, it goes beside Done as before.
- **Inventory Mouse Tweaks:** a second left-drag with a full stack over slots that already hold the same item (for
  example 64 cobblestone over a dispenser filled with 7 each) did nothing; it now spreads the stack evenly, as in the
  game without the feature. Left-drag collection still works when the cursor can take the stack.

- **Searching in Japanese, Hindi, Thai and similar scripts** (Settings, Keyboard Map, Sound Control, Enhanced
  Statistics, Inventory Search). Search no longer drops Japanese voicing marks or Indic and Thai vowel signs, so
  "タイヤ" (tyre) no longer finds diamond items and Hindi names such as glass and shears no longer look the same.
  Accent-insensitive search in Portuguese, Spanish, Greek, Russian, Turkish and other languages works as before, and
  so does Korean, including a syllable you are still typing. In Arabic, vowel marks, shadda and hamza signs are
  ignored when searching, so `اخضر` finds `أخضر` as before.
- An old Unified JAR left next to the client no longer risks two copies of the same features: the game stops before
  loading with Fabric's "Incompatible mods found" message naming the old mod.
