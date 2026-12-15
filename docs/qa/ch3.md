# CH3 · Heads in command suggestions

[Approved scope and implementation](../qol/specifications/chat-heads-v1.md#15-ch3--command-suggestion-popup-approved-2026-12-15-po-brief).
Local Fabric AT4.1 Fast runs on desktop-brener, starting at
`7563886f22ca8102f0abe655e0131b898c0f8311` with CH3 in the working tree.

## Reproduction

Use Java 25. For each of 26.3 and 26.4, set MC and run the build before Fast.

```sh
./gradlew --offline --no-configuration-cache --max-workers=2 -Punified.mc="$MC" :client:fabric:check :client:fabric:devFixturesClasses :tests:settings-runtime:classes collectJars verifyDist
python3 tests/acceptance/runner.py --profile fast --feature chat_heads --online --jobs 2 --minecraft "$MC"
```

## Coverage

- AT2-CHAT types into vanilla ChatScreen in an isolated integrated world.
  The fixture grants its own player operator access to obtain the actual
  command tree. For `/msg`, `/tp`, `/give` and `/effect give` it compares the
  framebuffer against the real chat sender's 8×8 face. TAB followed by
  a message and Enter must leave the exact completed whisper in recent
  chat. Check both whisper messages in the launch log. Escape leaves
  ChatScreen open and dismisses the popup.
- Compare `popup-*` frames for selectors, items, blocks, coordinates,
  an unknown prefix, an objective named exactly like the player, the
  disabled setting and the disabled feature. The objective exercises a
  real same-text completion. The unknown prefix has no known match.
- For scrolling, pass vanilla player-info updates for 15 extra profiles
  to the disposable client's packet handler. No additional users log in.
  Minecraft generates and sorts suggestions itself. Compare overlapping
  rows after twelve Down presses and all ten visible faces at the right
  edge of a nested command, including selected and unselected names.
  Each fixture name has 16 characters. Check the sender at GUI scales
  1 and 2 in an 854×480 framebuffer.
- CH2-CONTROL uses the official mod alone. CH2-COEXIST checks its leading
  face with Unified installed, saved preferences, removal and restoration.
  Both [pinned versions](../../tests/acceptance/chat-heads.json) draw
  before the name. Unified draws after the name when running alone.
  Check the localized overlap explanation and the scrolled option in
  `status-*` and `suggestion-option-*`. The external mod owns placement
  and eligibility while installed. Unified never changes its config.
- Unit tests exercise typed custom command nodes, generic strings,
  mixed siblings, partial replacements, invalid profile names and
  case-insensitive ambiguity. No plugin server, authenticated custom
  skin or remote multiplayer session was used. Opaque providers stay
  undecorated. No new network service or server behavior is involved.

## Diagnostic runs

The first 26.3 run exposed missing operator commands in the disposable
fixture. The first 26.4 run caught an invalid default method on a Mixin
accessor. A unit test also exposed the 26.4 Brigadier wrapper. The version
adapter now handles both conversions. The intermediate 26.3 run
`run-y7ekncey` passed eight cases before the final adapter and screenshot
assertions. Only the final evidence below counts for CH3.

The 26.4 attempt `run-tdvi5hu7` is excluded. A concurrent 26.3 build
removed 26.4 development classes during launch. Keep builds and launches
for different targets sequential. The final runs used separate frozen
distributions and the runner's own prepare step, without concurrent builds.

## Final evidence

| Fabric | Fast run | Frozen client SHA-256 |
| --- | --- | --- |
| 26.3 | `run-89mg5eqn` | `2355156075c2669c5ed3cefd94aa7092d8f0f963551650b04c4607ecbc45aa50` |
| 26.4 | `run-m1hb3iqx` | `1bc52cc498e7b84635bcbb4bc2dab33ad8c5bc1084a5cfe777e07aed3c69a08c` |

Evidence is local under `build/acceptance/<run>/`. See `results.json`,
`junit.xml`, `AT2-CHAT/screenshots/`, `CH2-CONTROL/screenshots/` and
`CH2-COEXIST/phase-1/screenshots/`. Optimized case directories add
`+optimized` to the case ID. The client files match the distribution
byte for byte. The packaged suggestion mixin, accessor and resolver
match the compiled classes. The control and external mod are absent
from the distributed clients.

Both builds passed verifyDist and 725 client tests per target, including
20 Chat Heads tests. The website passed type checking, build and three
tests. The in-game screenshots show the same name with a face for
`/msg` and without one for `/scoreboard objectives remove`. Both
external-only controls show the sender's face before the name.

Each final run passed 8/8 cases over 13 launches with 224 framebuffer
PNGs, no failures, blocks or skips. JSON and JUnit agree. AT2-CHAT,
CH2-COEXIST and AT1-SETTINGS ran baseline and optimized. CH2-CONTROL
ran baseline and AT2-SETTINGS ran optimized. Both launch logs for each
target contain the outgoing and received CH3 whisper.
