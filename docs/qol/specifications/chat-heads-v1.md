# Chat Heads V1 (M1.2)

Status labels follow [AGENTS.md](../../../AGENTS.md#decision-status-labels).

The PO approved this specification on 2026-11-22, with the clarifications
in §1.1. Implementation notes are in §13.

## 1. Approved direction [Approved 2026-11-22]

| Id | Requirement |
| --- | --- |
| **R-1** | Feature id `chat_heads`, category Chat & Social. |
| **R-2** | 100% client-side. No custom networking or required server component. |
| **R-3** | Enabled by default. CH2 separates configured state from message decoration (§14). |
| **R-4** | Turning it on and off applies live where technically safe. |
| **R-5** | Original chat contents, formatting, signatures and interactions are preserved. |
| **R-6** | No copied third-party code, textures or translations. |
| **R-7** | No independent skin service unless justified and approved. |
| **R-8** | Close visual and functional parity with the original Chat Heads mod. |
| **R-9** | Player identity comes from reliable sender metadata, never only from parsing names in message text. Not every server uses `<PlayerName>`. |
| **R-10** | TAB player heads are vanilla in 26.3 when the server is in online mode. Chat Heads does not draw or change anything in TAB. |
| **R-11** | **Superseded by CH2 (§14, 2026-12-15).** With Chat Heads installed, Unified yields chat messages even when explicitly enabled. |

### 1.1 Approval and clarifications [Approved 2026-11-22]

- CH-1 to CH-8, the configuration in §7 and CH-AC-1 to CH-AC-17 are approved, subject to the points below.
- **C-1** is approved.
- **C-2** is approved on condition that the original chat history and signed-message integrity are preserved. If updating lines already in chat would need unsafe changes to the chat subsystem, the limitation is reported and toggles apply to new messages only.
- **Q-CH2:** only reliable sender metadata. No name parsing or heuristics in V1.
- **Q-CH3:** native player-head glyph spacing. No Mixin only for a 1 px gap.
- **Q-CH4:** heads in books, signs and other screens stay deferred.

## 2. Sources

- **S-1** The unobfuscated Minecraft Java 26.3 client JAR used by this project, inspected with `javap`.
- **S-2** Fabric API 0.166.2+26.3, including `fabric-message-api-v1` 7.1.0.
- **S-3** Chat Heads **1.3.3** for Fabric 26.3: `chat_heads-1.3.3-fabric-26.3.jar`, published on [Modrinth](https://modrinth.com/mod/chat-heads) on 2026-11-22 ([source](https://github.com/dzwdz/chat_heads), MPL-2.0). Its SHA-512 matched Modrinth's published hash. Only the published JAR was inspected: its metadata, option texts (`en_us.json`), config defaults, enums, Mixin list and access widener. Its code was not read or copied.

## 3. Reference mod (S-3)

- **Mod id** `chat_heads`. It is client-only, needs Fabric Loader ≥ 0.19.5 and Minecraft ≥ 26.3, and suggests Cloth Config for its settings screen.
- **Options and defaults** (confirmed):

| Option | Default | Meaning (from its option texts) |
| --- | --- | --- |
| Render Position | Before Name | `BEFORE_NAME` or `BEFORE_LINE`. |
| Offset non-player text | on | Indents non-player lines so text aligns (Before Line only). |
| Sender Detection | UUID and heuristic | `UUID_ONLY`, `UUID_AND_HEURISTIC` or `HEURISTIC_ONLY`. The heuristic guesses the sender from message content. |
| Smart heuristics | on | Turns the heuristic off on servers known to send UUIDs. |
| Handle system messages | on | Heads may be added to pure server messages, because plugins like FreedomChat turn player chat into system messages. |
| Name Aliases, Auto-detect aliases | list, on | Manual nickname → profile mapping; reads EssentialsX `/realname` replies. |
| Render Shadow | on | |
| Right Padding | 1 px | Space after the head (0 = touching the text). |
| 3Dness | 0.0 | Draws the hat layer slightly larger. |

- **Hooks** (confirmed by its Mixin list): chat listener, packet listener, connection, chat component rendering, the chat `GuiMessage` and its lines, player chat messages, vanilla's player glyph provider and player sprite, skin texture download, books and resource packs, plus Chat Patches compatibility.
- **Assumed, to check in game:** how it sizes the head relative to text, and what it shows for unknown profiles.

## 4. Minecraft 26.3 findings (S-1, S-2)

| Id | Finding | Evidence |
| --- | --- | --- |
| **F-1** | Vanilla can draw a player head **inside text**. `Component.object(new PlayerSprite(ResolvableProfile, hat))` creates an object component. The font draws it as a glyph, with the hat (outer) layer if `hat` is true. | `contents.ObjectContents`, `contents.objects.PlayerSprite`, `FontDescription.PlayerSprite`, `gui.font.PlayerGlyphProvider` |
| **F-2** | That glyph gets its skin from `PlayerSkinRenderCache.createLookup(ResolvableProfile)`, backed by `SkinManager`. This is vanilla's shared, cached, asynchronous skin pipeline, also used by TAB and player rendering. Until the skin loads, the lookup returns the default skin. | `PlayerGlyphProvider$1`, `SkinManager.createLookup` |
| **F-3** | `ResolvableProfile.createResolved(GameProfile)` wraps a profile that is already known, with no lookup. A profile without texture data falls back to the default skin (Steve, Alex and variants, chosen from the UUID). | `ResolvableProfile`, `DefaultPlayerSkin` |
| **F-4** | Signed player chat reaches `ChatListener.showMessageToPlayer(ChatType.Bound, PlayerChatMessage, Component decorated, GameProfile sender, boolean, Instant)`. Here, and only here, the authenticated sender profile, the chat-type binding (whose `name()` is the exact name component) and the decorated display text are all available. It then calls `ChatComponent.addPlayerMessage(decorated, signature, tag)` (two call sites). | `ChatListener` bytecode |
| **F-5** | `ChatType.Bound.decorate` builds `Component.translatable(key, parameters)`. The parameters include `bound.name()` (for example `chat.type.text` = `<%s> %s`). The name can therefore be found **by identity in the component tree**, without reading any text. | `ChatType$Bound`, `ChatTypeDecoration.decorate` |
| **F-6** | The trust tag (secure, modified or not secure) is computed **before** `addPlayerMessage`. The report log stores the original `PlayerChatMessage`. Narration uses `decoratedContent()`. Changing only the display component passed to `addPlayerMessage` therefore leaves signatures, trust indicators, reporting and narration untouched. | `ChatListener.showMessageToPlayer`, `logPlayerMessage`, `narrateChatMessage` |
| **F-7** | `GuiMessage` stores no sender. System messages (`handleSystemMessage`) and disguised chat (`handleDisguisedChatMessage`, name only) carry **no sender UUID**. Vanilla's own `guessChatUUID` extracts `<name>` from the plain text, and is used only for blocking. | `GuiMessage`, `ChatListener` |
| **F-8** | Fabric's `ClientReceiveMessageEvents` can modify system messages (`MODIFY_GAME`), but there is **no event to modify player chat**. Its `CHAT` event only observes. | S-2 |
| **F-9** | TAB heads are vanilla: `PlayerTabOverlay` draws `PlayerFaceExtractor` when `ClientPacketListener.onlineMode()` is true. | `PlayerTabOverlay` |
| **F-10** | `ChatComponent` keeps a private `allMessages` list and rebuilds its lines with `rescaleChat()`. | `ChatComponent` |

Because the head is a glyph in the text (F-1), vanilla's chat code handles
it like text: wrapping, chat scale, opacity, fading, scrolling, text shadow,
GUI scale and line height all work with no extra code.

## 5. Behavior [Approved 2026-11-22]

- **CH-1 Identity.** A head is added only to **signed or unsigned player chat that arrives with a sender profile** (F-4), using that profile. System messages, command responses, plugin broadcasts and disguised chat get **no head** in V1 (F-7, R-9). This is the reference mod's "UUID only" mode.
- **CH-2 Position, Before Name (default).** The head is inserted directly before the sender's name component, found by identity in the decorated message (F-5). No extra space is inserted, so `<Name> Hello` becomes `<[head]Name> Hello`. This matches the PO's chat reference. The angle brackets and formatting come from the chat type and are untouched.
- **CH-3 Position, Before Line.** The head is placed at the start of the message.
- **CH-4 Fallback.** If the name component isn't found in Before Name mode (a custom server chat type), the head goes before the line instead. Text is never parsed.
- **CH-5 Skin.** The glyph uses the sender's profile, including the hat layer (F-1 to F-3). A skin that hasn't loaded yet shows the default skin, then updates in place. A sender who disconnects keeps their head, because the profile is stored in the message.
- **CH-6 Integrity.** Only the display copy passed to `addPlayerMessage` changes (F-6). Message text, styles, click and hover events, trust indicators, signatures, the report log and narration are not modified. The head glyph itself has no click or hover action.
- **CH-7 No extra traffic.** No skin API or profile lookups. Skins come through vanilla's cache, as for TAB.
- **CH-8 TAB.** Not touched (R-10).

## 6. Technical approach [Approved 2026-11-22]

- **TA-1** `chat_heads` is registered through `Features`, in category `CHAT_SOCIAL`, enabled by default, with toggle mode `LIVE`, and a decoration-only `ConflictDescriptor` for `chat_heads` (§14).
- **TA-2** Building the head and locating the name are pure functions on `Component` trees, with unit tests (vanilla format, custom chat types, nested styles, missing name).
- **TA-3** Mixin **C-1**: a MixinExtras `@WrapOperation` on both `ChatComponent.addPlayerMessage` calls inside `ChatListener.showMessageToPlayer`. The handler receives the `ChatType.Bound` and `GameProfile` arguments (`@Local(argsOnly = true)`).
  - *Why Fabric isn't enough:* there is no event to modify player chat (F-8).
  - *Compatibility:* only the display component is wrapped, and other wraps still compose. The original Chat Heads hooks nearby, so the declared conflict covers it.
  - *Runtime:* applied at class load. It does nothing while the feature is off. No restart is needed.
  - *Test:* a client game test sends signed chat in a disposable world and checks that the displayed component contains exactly one `PlayerSprite` before the name, and that the signature and trust tag equal those of an identical message with the feature off.
- **TA-4** Mixin **C-2**, for LIVE: an accessor for `ChatComponent.allMessages` (F-10). Each display change made by C-1 is remembered (original ↔ with head). On disable, `GuiMessage`s already in chat are swapped back to their originals and `rescaleChat()` rebuilds the lines; enabling does the reverse. Without C-2, a toggle would only affect new messages (Q-CH1).
- **TA-5** No new skin manager, rendering framework or chat abstraction. No access widener.

## 7. Configuration [Approved 2026-11-22]

| Key | Type | Default | Apply |
| --- | --- | --- | --- |
| (feature toggle) | — | enabled (message decoration subject to §14) | LIVE |
| `position` | ENUM `before_name` / `before_line` | `before_name` | LIVE for new messages; existing lines are rebuilt through C-2 |

Left out on purpose, as cosmetic or out of V1 scope:
- Render Shadow: the glyph follows the chat text shadow.
- Right Padding and 3Dness: native glyph metrics are used (Q-CH3).
- Offset non-player text.
- Sender heuristics, smart heuristics and name aliases.
- Handle system messages (CH-1).

## 8. Parity matrix

| Behavior | Chat Heads 1.3.3 (status) | Chat Heads V1 [Approved 2026-11-22] |
| --- | --- | --- |
| Head in player chat, Before Name | Default (confirmed) | Same (CH-2) |
| Before Line | Option (confirmed) | Same (CH-3) |
| Base and hat layer | Hat drawn; 3Dness option (confirmed) | Base and hat via vanilla glyph; no 3Dness |
| Default Steve/Alex fallback | Assumed | Vanilla default skin (F-3) |
| Signed multiplayer chat | Confirmed | Same, from sender profile |
| Singleplayer and LAN chat | Assumed | Same: both use the same `PlayerChatMessage` path |
| System messages and command responses | Heads added by heuristic, on by default (confirmed) | **No head** (R-9); see Q-CH2 |
| Custom chat formats (plugins) | Heuristic and aliases (confirmed) | Before Name if the name component is found, else Before Line; nothing for system-message chat |
| Wrapping, multiline, scale, opacity, fade, scroll | Assumed handled | Native, as text (§4) |
| Unknown profile | Assumed | No head without a sender profile; with a profile but no textures, the default skin |
| Skin loading and caching | Own Mixins on skin download (confirmed) | Vanilla `SkinManager` cache only (F-2) |
| Right padding | 1 px (confirmed) | Native glyph spacing (Q-CH3) |
| Books, config screens | Render targets (confirmed) | Not in V1 |
| TAB | Not affected | Vanilla, untouched (R-10) |

## 9. Compatibility [Approved 2026-11-22]

- **Chat Heads (`chat_heads`):** message-only visual overlap under the CH2 refinement of M0 (§14).
- **Chat Patches:** the reference ships a compatibility Mixin for it (confirmed), so it changes chat storage. No documented conflict with this design. Listed for QA, not declared.
- **No other verified conflicts.** Mods that replace `ChatComponent` drawing could still show the head, because it is an ordinary text glyph.

## 10. Acceptance criteria [Approved 2026-11-22]

| Id | Criterion |
| --- | --- |
| **CH-AC-1** | A player chat message shows exactly one head, from the sender's profile, and never from text parsing. |
| **CH-AC-2** | The head shows the skin's base and hat layers. A custom skin appears once loaded. |
| **CH-AC-3** | A profile without textures shows vanilla's default skin for that UUID. |
| **CH-AC-4** | For signed multiplayer chat, the signature, trust indicator, report screen entry and narration are identical with the feature on and off. |
| **CH-AC-5** | System messages, command output, plugin broadcasts and disguised chat show no head. |
| **CH-AC-6** | Vanilla `<Name> msg` becomes `<[head]Name> msg` with no added space. A custom chat type without a findable name gets the head before the line. Text, colors and click and hover events are unchanged. |
| **CH-AC-7** | Long messages wrap correctly. The head stays on the first line and is never split or overlapped. |
| **CH-AC-8** | At GUI scales 1–4, chat scale 0.5–1.0, any opacity, and while fading and scrolling, the head stays aligned with the text baseline and has the text's height. |
| **CH-AC-9** | Turning the feature or `position` on or off changes messages already in chat at once, without a restart (C-2). |
| **CH-AC-10** | Settings persist across restarts. |
| **CH-AC-11** | It works on a vanilla dedicated server and on Paper, never disconnects, and sends no packets. |
| **CH-AC-12** | No message text or signature is modified (CH-AC-4 plus a unit test on the display copy). |
| **CH-AC-13** | No HTTP requests beyond vanilla's own skin downloads (log check). |
| **CH-AC-14** | All new text is in `en_us` and `pt_br`. |
| **CH-AC-15** | Visual comparison with Chat Heads 1.3.3 in a separate disposable profile: same messages, Before Name and Before Line, at GUI scales 1 and 2. Differences are listed and accepted or fixed. |
| **CH-AC-16** | TAB looks the same with the feature on and off: vanilla heads in online mode, no duplicates. |
| **CH-AC-17** | With `chat_heads` installed, default and explicit ON both yield chat decoration to the external mod. Show the reason in Settings (§14). |

## 11. Manual QA checklist [Approved 2026-11-22]

Use the PO's Prism testing instance for multiplayer, and disposable game
tests for everything else. Never change server authentication or install a
server-side mod.

1. On the authenticated Paper server: send chat and check `<[head]Name> text` against the PO's reference (size, alignment, spacing).
2. With a second player, check that both heads are correct and stay after that player leaves.
3. Run server and plugin commands (`/help`, `/msg`, plugin broadcasts) and check that none of them shows a head.
4. Send a long message and check the wrapping.
5. Change GUI scale, chat scale, opacity and line spacing; let chat fade; scroll.
6. Open TAB and check that heads look the same with the feature on and off.
7. Toggle the feature and `position` with messages already in chat.
8. Open the report screen on a message and check that the original is listed.
9. Check that Food HUD still works.
10. Switch to Português (Brasil).

## 12. Open questions

- **Q-CH1 [Approved 2026-11-22]** C-2 is approved conditionally (§1.1).
- **Q-CH2 [Approved 2026-11-22]** Sender metadata only; no name parsing or heuristics in V1. A later opt-in name match would need a new specification.
- **Q-CH3 [Approved 2026-11-22]** Native glyph spacing; no padding Mixin.
- **Q-CH4 [Deferred]** Heads in books, signs and config screens, as the reference does.

## 13. Implementation notes [Implemented 2026-11-23]

Implementation of the approved parts above. Nothing here changes an approved
decision; the two findings in §13.4 are recorded for the PO.

### 13.1 Code

- `feature/chatheads/ChatHeadsSettings`: descriptor (TA-1, §7).
- `feature/chatheads/ChatHeadsFeature`: LIVE toggle; `position()` is `null` while inactive.
- `feature/chatheads/ChatHeadComponents`: pure functions (TA-2). `head` builds the glyph; `withHead` places it Before Name (by identity, first occurrence, searching translation arguments and siblings, never hover or click contents) or Before Line, with the CH-4 fallback. Unchanged subtrees are shared, not copied.
- `feature/chatheads/ChatHeadMessages`: the C-1 display copy and the C-2 refresh.
- `feature/chatheads/ChatHeadsHooks`: installs the refresh on the first enable.

### 13.2 Mixins as built

| Id | Mixin | Target | Kind |
| --- | --- | --- | --- |
| C-1 | `ChatListenerMixin` | `ChatListener.showMessageToPlayer(ChatType$Bound, PlayerChatMessage, Component, GameProfile, boolean, Instant)`, both `INVOKE ChatComponent.addPlayerMessage(Component, MessageSignature, GuiMessageTag)` (`require = 2`) | MixinExtras `@WrapOperation`; `@Local(argsOnly = true)` for the `Bound` and the `GameProfile` |
| C-2 | `ChatComponentAccessor` | `ChatComponent.allMessages` | `@Accessor` (read the list; no new fields) |

The refresh runs on Fabric's `ClientTickEvents.END_CLIENT_TICK`. Each tick it
compares one value (the current position, or off) with the last applied one;
only on a change does it go through the chat. No other Mixin was needed: no
access widener, no padding Mixin (Q-CH3), nothing on TAB.

### 13.3 Chat integrity

- C-1 passes vanilla's signature and trust tag through unchanged and only replaces the `Component` argument. The report log (`LoggedChatMessage.Player`), narration and `PlayerChatMessage` are never touched (F-6).
- For each player message shown, the original decorated component, the bound name and the sender profile are kept for the last 100 messages (vanilla's chat history size). Every display copy is built from the original, so a message never gets two heads, and turning the feature off puts back the original component itself (same object).
- C-2 replaces a `GuiMessage` only by a new one with the same time, signature, source and tag, at the same index, and then calls vanilla's `rescaleChat()`. As with vanilla's own chat option changes, this scrolls chat back to the bottom. Messages it does not know (system messages, deleted-message markers) are left alone, so deletion still works by signature.
- The glyph's plain-text fallback is empty, so `getString()` and the `[CHAT]` line in the game log stay exactly as without the feature.
- Messages shown while the feature is off are remembered too, so enabling adds heads to them.

### 13.4 Findings during implementation

- **Glyph tinting.** The player-head glyph takes the color of its text. In a gray italic whisper, the head came out darker. The head is therefore fixed to white, upright and not bold, so the skin always shows its own colors (game-test screenshot `04b-styled-chat-types`).
- **Console `/say`** reaches the client as disguised chat: player source, but no sender profile. It gets no head (CH-1, CH-AC-5).

### 13.5 Reference comparison (CH-AC-15, CH-AC-17)

Historical V1 evidence. CH2 supersedes the duplicate-producing override below.

Run with the downloaded reference JAR (SHA-512 checked against Modrinth) in
the disposable `build/run-gametest-chatheads-reference` directory:
`./gradlew runGameTestChatheadsReference -PchatHeadsJar=<path>`. Nothing is
added to the build.

- With Chat Heads 1.3.3 loaded, `chat_heads` starts disabled with the conflict status, and an explicit enable wins (asserted).
- The reference builds the same structure in vanilla chat: an empty component holding a `PlayerSprite` glyph (hat on) and the name, as the first argument of `chat.type.text`, with the glyph colored white.
- Head size and baseline are the same (8×8 GUI pixels at chat scale 1, on the text baseline, with the text shadow).
- **Deliberate differences:**
  - Spacing: the reference leaves 1 px after the head; this feature uses native glyph spacing (0 px) (Q-CH3).
  - Identification: only the sender profile (Q-CH2). The reference also guesses from text by default; in singleplayer it did not add a head to a `tellraw` line that looks like player chat, and neither does this feature.
  - Plain text: the reference's glyph has no fallback, so its plain text reads `[Name head]`; this feature keeps the original text.
  - With both enabled, this feature cannot find the name (the reference has already wrapped it), so its head goes before the line: two heads per message, as expected from the declared conflict.
- The reference's Before Line mode was not captured: it writes no configuration file without its optional Cloth Config dependency. Left for manual comparison.

### 13.6 Tests

- Unit tests: `ChatHeadsFeatureTest` (descriptor, registration, LIVE, CH2 overlap and preference restoration), `ChatHeadComponentsTest` (glyph, Before Name, nested styled names, Before Line, fallback by identity, first occurrence only, hover contents not searched) and `ChatHeadMessagesTest` (no head while off or without a sender, refresh keeps time, signature, source and tag, idempotence, no stacking, original restored, history bound). Translation completeness is covered by `LocalizationTest`, which reads every registered feature.
- Client game test `./gradlew runGameTestChatheads` (disposable singleplayer world). It asserts: one head from the sender's UUID, unchanged text, the player source and trust tag the same with the feature on and off, the report log without heads, no head on `tellraw`, console `/say` or `/help` output, live refresh on enable, position change and disable, with order, time, signature and tag kept, and Food HUD still active. Screenshots cover the default skin, Before Name and Before Line, styled chat types, wrapping, chat scale 0.5 and 1.0, GUI scale 1 to 4, scrolling and existing lines after disabling.

### 13.7 Original V1 coverage gaps

CH2 now checks TAB with a list objective and localized guidance in both languages (§14).

- TAB (CH-AC-16): singleplayer shows no player list for one player. No code touches TAB; check it on the server.
- Custom skins and other players (CH-AC-2, QA 1–2), Paper and signed secure chat (CH-AC-4, CH-AC-11), the report screen (QA 8), opacity and fading, and Portuguese in game (QA 10) remain in the manual QA checklist (§11).

### 13.8 Settings preview skins (fixed 2026-12-13)

The PO found that the settings preview's sample messages from Alex and
Steve showed other players' default faces. Cause: the samples were offline
profiles with name-derived UUIDs (`OfflinePlayer:<name>`), and vanilla
chooses an offline profile's default skin from a hash of its UUID across all
eighteen default skins (F-3), not from the name; the two UUIDs hash to other
entries. Fix: each sample profile names its vanilla default skin explicitly
(`entity/player/slim/alex`, `entity/player/wide/steve`, with the matching
model), decoded through vanilla's `ResolvableProfile` codec with the same
`texture` and `model` fields a `player_head` profile accepts. The game's own
textures are used; nothing is looked up or bundled. Layout and gameplay
heads (`ChatHeadComponents.head(GameProfile)`, real senders) are unchanged.
Regression: `SettingsWorkspaceGameTest.chatHeadsSampleSkins` resolves both
profiles through the game's skin render cache, asserts the textures and
models, and captures `21f-chat-heads-preview-alex-steve` (AT2-SETTINGS on
26.3 and 26.4).

Evidence (2026-12-13, local-first runner, frozen artifacts, source `35fefd8`
plus this change): AT2-SETTINGS PASS on 26.3 (`run-o1dtru8u`, client
`d3203adfe99c0604cc4eb06aa58669da0c66c3a88b27f445c91583ec52ebc704`) and
26.4 (`run-204lnkle`, client
`75847b946e3cde5aeb10e66aaf5450298a9c523c22ae82500c488f1243f7caea`); both
contain `0070_settings-21f-chat-heads-preview-alex-steve.png`.

## 14. Chat message overlap [Approved 2026-12-15, PO]

CH2 supersedes R-11, TA-1, §9, CH-AC-17 and the explicit override in
§13.5. The M0 report identifies the installed Fabric id `chat_heads`
as a visual overlap. The configured switch and position remain editable
and persist normally. The feature lifecycle follows that switch. Only
message decoration yields, regardless of position or explicit enable.
A future suggestion surface needs its own decision and is outside CH2.

C-1 passes through the component unchanged under overlap. C-2 never adds
a glyph to that history. Otherwise reuse the original and the two owned
display copies by identity, including repeated input of an owned copy.
Never strip player sprites, infer names from text, modify signed data,
or touch reporting, narration, TAB, skin resolution or another mod's state.

Settings explains detection, duplicate prevention and optional removal if
the external mod's extra features are unnecessary, in both languages.
The [project description](https://modrinth.com/mod/chat-heads) and
[published project](https://github.com/dzwdz/chat_heads) document no
supported per-message activity signal. The verified reference JARs expose
no public API package. Presence therefore suppresses Unified even when
the external decorator is disabled. Removing the mod restores the saved
preference on next launch. See [CH2 tests and limitations](../../qa/ch2.md).

## 15. CH3 · Command suggestion popup [Approved 2026-12-15, PO brief]

Add a live boolean `command_suggestions` (default true, including old configs)
under Chat Heads. The master switch gates both surfaces. Keep §14 limited
to messages. Yield the popup independently when the installed reference
also draws suggestion heads. Explain both overlaps in localized Settings.

In the vanilla command popup only, draw one cached vanilla base and hat
glyph immediately after an exact, unique current player name in a typed
player-compatible argument. Use the vanilla default while loading. No new
lookups, command-name lists or name heuristics. Reject unknown or ambiguous
profiles, selectors, coordinates, registry values, unrelated arguments and
opaque completions. Apply the same rule to plugin and mod commands.

Include the glyph in popup bounds and preserve selection, scrolling, clipping,
tooltips and input at different scales. Never edit suggestions, ranges, order,
editable text, submission, history or signatures. Check both Fabric targets
with real input, screenshots, TAB, Enter, Escape, live settings, both locales
and the CH2 controls. See [CH3 evidence](../../qa/ch3.md).

### 15.1 Implementation and limits [Approved scope §15]

Inspection of both local Mojang client JARs with `javap` found the same
popup constructor and row text call. Brigadier's `Suggestion` has replacement
text, a range and an optional tooltip. It carries neither a UUID nor the
node that supplied the row. `CommandSuggestionsEraAccessor` reads the
command flag, input and current parse. 26.3 stores `ParseResults` directly.
26.4 uses `SuggestionBox.Result.parseResults()` and wraps argument types
in `SerializableArgument.BrigadierWrapper`. The two `EraClient` adapters
expose the underlying types without reparsing or invoking providers.

At popup construction, recover the parent at the replacement end with
`findSuggestionContext` and require the replacement to start at the
argument boundary. Accept entity and game profile arguments, including
custom commands that retain that metadata. An ordinary three-coordinate
alternative can coexist with an entity argument (teleport). Decline
mixed literal or opaque branches because Brigadier merges their results.
This deliberately excludes plain strings, aliases without typed context,
standalone server-provided names in untyped arguments, score holders,
selector fragments and ordinary chat autocomplete.

Index current connection profiles once per eligible popup. Exclude
case-insensitive collisions and require exact spelling and the vanilla
username alphabet. Reuse `ChatHeadComponents.head` with the resolved
profile. No separate skin request or cross-connection cache. The
`SuggestionHeadsMixin` measures the glyph and a two-pixel gap, expands
the vanilla rectangle as needed and shifts it left at the input or screen
edge. Skip a head that cannot fit. The row wrapper forwards vanilla text
unchanged and draws the glyph at the same baseline. The popup retains
its own hit testing, tooltip, scroll offset, selection and key handlers.
Changes take effect on the next popup without restarting. An open popup
also checks the live switch before drawing.

Both [CH2 pins](../../../tests/acceptance/chat-heads.json) register
`CommandSuggestionSuggestionsListMixin`. External-only and coexistence
captures show a leading head. Unified therefore independently yields
the popup for this overlap, using the existing localized status. §14
continues to govern messages. External placement, eligibility and options
remain under the external mod's control.

## 16. Before Minecraft 1.21.9

[Approved 2026-12-28, PO] Those versions have no player head in text (C-1's
`PlayerSprite`). The feature and its settings stay the same; only the glyph
differs. Unified gives the message a component whose plain text is empty and
whose styled text is one character of a private font, which draws the face and
hat of the skin the game already has. Vanilla therefore still wraps, scrolls,
scales and fades it. A missing skin shows the default one. No skin service is
contacted, and the signed message is not changed.

The Chat Heads mod draws its head beside the line there, not in the text. It
keeps the message decoration when installed, as in §14 and §15.
