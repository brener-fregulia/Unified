# AT2 acceptance coverage

See [MV2.1](mv2-1-fabric.md) for the separate 26.4 Fabric run.

The [QA register](pending-manual-tests.md) retains prior PO and manual
evidence. The tables record new local **Minecraft 26.3 Fabric, Linux**
evidence. A scenario verdict applies to the predicates it executed.
Related assertions provide partial evidence for the original QA case.
Unexecuted means no AT2 runtime verdict. Integrated worlds and local LAN
ping provide no dedicated-server acceptance evidence.

Evidence directories below are relative to `build/acceptance/`. Each run
contains `results.json`, `junit.xml`, and per-case logs and screenshots.
Restart cases have separate evidence for each launch phase.

## Executable scenario coverage

| Scenario | Local verdict | Screenshots | Evidence directory |
| --- | --- | --- | --- |
| AT1-SETTINGS | PASS | 12 | `run-eh15yr47/AT1-SETTINGS` |
| AT1-SOUND | PASS | 13 | `run-eh15yr47/AT1-SOUND` |
| AT2-SETTINGS | PASS | 78 | `run-eh15yr47/AT2-SETTINGS` |
| AT2-CONFIG | PASS | 20 | `run-eh15yr47/AT2-CONFIG` |
| AT2-CONFIG-NEWER | PASS | 2 | `run-eh15yr47/AT2-CONFIG-NEWER` |
| AT2-CONFIG-CORRUPT | PASS | 2 | `run-eh15yr47/AT2-CONFIG-CORRUPT` |
| AT2-MODMENU | PASS | 5 | `run-eh15yr47/AT2-MODMENU` |
| AT2-FOOD | PASS | 91 | `run-lju0sgvm/AT2-FOOD` |
| AT2-EFFECT | PASS | 18 | `run-eh15yr47/AT2-EFFECT` |
| AT2-ARMOR | PASS | 38 | `run-eh15yr47/AT2-ARMOR` |
| AT2-TOOLTIP | PASS | 15 | `run-eh15yr47/AT2-TOOLTIP` |
| AT2-SHULKER | PASS | 55 | `run-eh15yr47/AT2-SHULKER` |
| AT2-TARGET | PASS | 51 | `run-eh15yr47/AT2-TARGET` |
| AT2-INVENTORY-SEARCH | PASS | 28 | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| AT2-UNIFIED-SEARCH | PASS | 4 | `run-eh15yr47/AT2-UNIFIED-SEARCH` |
| AT2-MOUSE | PASS | 8 | `run-eh15yr47/AT2-MOUSE` |
| AT2-KEYBOARD | PASS | 28 | `run-eh15yr47/AT2-KEYBOARD` |
| AT2-CHAT | PASS | 15 | `run-eh15yr47/AT2-CHAT` |
| AT2-ZOOM | PASS | 7 | `run-eh15yr47/AT2-ZOOM` |
| AT2-STATS | PASS | 14 | `run-eh15yr47/AT2-STATS` |
| AT2-SOUND-RESTART | PASS | 14 | `run-eh15yr47/AT2-SOUND-RESTART` |
| AT2-FAST-PING | PASS | 4 | `run-eh15yr47/AT2-FAST-PING` |
| AT2-FASTQUIT | PASS | 3 | `run-lju0sgvm/AT2-FASTQUIT` |
| AT2-TABS | PASS | 19 | `run-lju0sgvm/AT2-TABS` |
| AT2-MODMENU-PACKAGED | PASS | 13 | `run-lju0sgvm/AT2-MODMENU-PACKAGED` |
| AT1-EULA | NOT_APPLICABLE | 0 | `run-lju0sgvm/AT1-EULA` |
| AT1-TIMEOUT | FAIL | 0 | `run-lju0sgvm/AT1-TIMEOUT` |

## QA register

| QA ID | Original case | Prior register status | AT2 scenario | Scenario result | Coverage and remaining work | Evidence |
| --- | --- | --- | --- | --- | --- | --- |
| FQ-11 | Conflict with the original FastQuit | Blocked | — | Unexecuted | Unmigrated — Pin original FastQuit and migrate conflict detection. | — |
| SH-04 | Stale contents | Blocked | AT2-TARGET | PASS | Related predicates only — Extend stale-content invalidation across the original server setup. | `run-eh15yr47/AT2-TARGET` |
| TI-01 | Wolf or cat owner online and offline | Pending | AT2-TARGET | PASS | Related predicates only — Local owner state. Stage Jade and separate online/offline owners. | `run-eh15yr47/AT2-TARGET` |
| TI-02 | Tamed horse, llama or camel owner | Pending | AT2-TARGET | PASS | Related predicates only — Local tames. Stage Jade for parity. | `run-eh15yr47/AT2-TARGET` |
| TI-03 | Trial spawner cooldown with Jade | Pending | — | Unexecuted | Unmigrated — Optional Jade trial-spawner fixture and companion coverage. | — |
| TI-04 | Ominous spawner and vault states | Pending | AT2-TARGET | PASS | Related predicates only — Local ominous and vault predicates. Stage Jade for parity. | `run-eh15yr47/AT2-TARGET` |
| TI-05 | The PO's original observation | Pending | — | Unexecuted | Unmigrated — Reconstruct original observation as a deterministic fixture. | — |
| TI-06 | TP1: wolf or cat owner online, then offline | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-07 | TP1: tamed and wild horse family | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-08 | Trial Spawner states | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-09 | Ominous spawners and vaults | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-10 | Vault before and after your own reward | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-11 | Reconnect and chunk reload | Pending | AT2-TARGET | PASS | Related predicates only — Local lifecycle. Add reconnect and chunk reload fixture. | `run-eh15yr47/AT2-TARGET` |
| TI-12 | Paper server parity of the client-only data | Pending | — | Unexecuted | Unmigrated — AT3 Paper TCP and EULA fixture. | — |
| TI-13 | Natural and placed mob spawners | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-14 | Note block pitch and instrument | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-15 | Composter levels | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-16 | Hopper and redstone | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-17 | Water, powder snow and lava cauldrons | Pending | AT2-TARGET | PASS | Related predicates only — Local target predicates. Match exact entity, visibility or parity conditions. | `run-eh15yr47/AT2-TARGET` |
| TI-18 | TNT and Paper parity | Pending | AT2-TARGET | PASS | Related predicates only — Local TNT predicate. Paper parity remains AT3. | `run-eh15yr47/AT2-TARGET` |
| IS-09 | Search row above the container (MG2) | Pending | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local layout. Pin Inventory Profiles Next for original overlap. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-10 | Unified matching, tags and the wider field (US2.1) | Pending | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-11 | Search inside containers and the Search category (US2.2) | Pending | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| SP-01 | Two capacity bars | Pending | AT2-SHULKER | PASS | Direct predicate — Capacity values and preview state asserted. | `run-eh15yr47/AT2-SHULKER` |
| SP-02 | Two capacity bars on the slot (SP1.1) | Pending | AT2-SHULKER | PASS | Direct predicate — Slot overlay and capacity bars asserted. | `run-eh15yr47/AT2-SHULKER` |
| EH-01 | Several effects and levels | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| EH-02 | High levels and numeral format | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| EH-03 | Bar progress, refresh and replacement | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| EH-04 | Infinite and ambient effects | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| EH-05 | Hidden icons, hidden HUD and screens | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| EH-06 | Joining, leaving and death | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| EH-07 | Settings | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| EH-08 | Feature off and other HUD features | Pending | AT2-EFFECT | PASS | Related predicates only — Render-extraction evidence. Close each original state sequence individually. | `run-eh15yr47/AT2-EFFECT` |
| AH-01 | Full set and damage | Pending | AT2-ARMOR | PASS | Related predicates only — Layout and render-extraction evidence. Add exact equipment/layout variants as needed. | `run-eh15yr47/AT2-ARMOR` |
| AH-02 | Missing pieces, Elytra and non-armor heads | Pending | AT2-ARMOR | PASS | Related predicates only — Layout and render-extraction evidence. Add exact equipment/layout variants as needed. | `run-eh15yr47/AT2-ARMOR` |
| AH-03 | Numeric durability | Pending | AT2-ARMOR | PASS | Related predicates only — Layout and render-extraction evidence. Add exact equipment/layout variants as needed. | `run-eh15yr47/AT2-ARMOR` |
| AH-04 | Left hand, GUI scales and window sizes | Pending | AT2-ARMOR | PASS | Related predicates only — Layout and render-extraction evidence. Add exact equipment/layout variants as needed. | `run-eh15yr47/AT2-ARMOR` |
| AH-05 | F1, spectator, creative and the feature off | Pending | AT2-ARMOR | PASS | Related predicates only — Layout and render-extraction evidence. Add exact equipment/layout variants as needed. | `run-eh15yr47/AT2-ARMOR` |
| AH-07 | Slot frames, number position and size (FR1.1) | Pending | AT2-ARMOR | PASS | Related predicates only — Layout and render-extraction evidence. Add exact equipment/layout variants as needed. | `run-eh15yr47/AT2-ARMOR` |
| AH-06 | Modded or resource-pack equipment (optional) | Pending | — | Unexecuted | Unmigrated — Pin optional modded equipment or resource pack. | — |
| ET-01 | Durability in normal tooltips | Pending | AT2-TOOLTIP | PASS | Related predicates only — Tooltip string and equipment predicates. Match exact combination. | `run-eh15yr47/AT2-TOOLTIP` |
| ET-02 | F3+H | Pending | AT2-TOOLTIP | PASS | Related predicates only — Tooltip string and equipment predicates. Match exact combination. | `run-eh15yr47/AT2-TOOLTIP` |
| ET-03 | Maximum enchantment levels | Pending | AT2-TOOLTIP | PASS | Related predicates only — Tooltip string and equipment predicates. Match exact combination. | `run-eh15yr47/AT2-TOOLTIP` |
| ET-04 | Numeral format and its dependency | Pending | AT2-TOOLTIP | PASS | Related predicates only — Tooltip string and equipment predicates. Match exact combination. | `run-eh15yr47/AT2-TOOLTIP` |
| ET-05 | Settings and feature off | Pending | AT2-TOOLTIP | PASS | Related predicates only — Tooltip string and equipment predicates. Match exact combination. | `run-eh15yr47/AT2-TOOLTIP` |
| ET-07 | Enchantment-adjusted attack damage (FR1.1) | Pending | AT2-TOOLTIP | PASS | Related predicates only — Tooltip string and equipment predicates. Match exact combination. | `run-eh15yr47/AT2-TOOLTIP` |
| ET-09 | Enchanting table offers (ET1.1 regression, 2026-12-12) | Pending | AT2-TOOLTIP | PASS | Direct predicates for the exact offer tooltip: maximum and non-maximum, datapack maximum, Arabic, Roman, maximum levels off, feature off, en_us and pt_br, costs, colours, uncertainty and hidden offers. Offers come from client-menu fixtures equal to synchronized data; real random offers remain manual. Port to every version (multi-version table). | `run-oswg42nq/AT2-TOOLTIP` |
| ET-08 | Datapack-changed damage enchantments (optional) | Pending | — | Unexecuted | Unmigrated — Add the data-pack damage-enchantment variant. | — |
| ET-06 | Modded or datapack enchantments (optional) | Pending | — | Unexecuted | Unmigrated — Pin the optional modded or data-pack enchantment. | — |
| FC-01 | New comparisons | Pending | AT2-SETTINGS | PASS | Related predicates only — Workspace comparison predicates. Reconcile original scale and content variants. | `run-eh15yr47/AT2-SETTINGS` |
| FC-02 | Samples follow settings | Pending | AT2-SETTINGS | PASS | Related predicates only — Workspace comparison predicates. Reconcile original scale and content variants. | `run-eh15yr47/AT2-SETTINGS` |
| FC-03 | Title screen and GUI scales | Pending | AT2-SETTINGS | PASS | Related predicates only — Workspace comparison predicates. Reconcile original scale and content variants. | `run-eh15yr47/AT2-SETTINGS` |
| MT-01 | Repeated left-drag distribution (US2.2 fix) | Pending | AT2-MOUSE | PASS | Direct predicate — Repeated drag distribution asserted through menu interaction. | `run-eh15yr47/AT2-MOUSE` |
| IT-01 | Basic switching | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-02 | Reach and removal | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-03 | Server refusals | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-04 | Screen transition | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-05 | Cursor stack, drag and sneaking | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-06 | Inventory Search together | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-07 | Keyboard and narration | Pending | AT2-TABS | PASS | Related predicates only — Add complete keyboard and narrated announcement assertions. | `run-lju0sgvm/AT2-TABS` |
| IT-08 | JEI / REI layout | Pending | — | Unexecuted | Unmigrated — Add JEI/REI layout fixture under RV. | — |
| IT-09 | Paper server with protection | Pending | — | Unexecuted | Unmigrated — AT3 isolated Paper permissions and TCP fixture. | — |
| IT-10 | Uninstall safety | Pending | — | Unexecuted | Unmigrated — Add paired installed/uninstalled world integrity check. | — |
| IT-11 | Competing tab mod | Pending | — | Unexecuted | Unmigrated — Pin the competing tabs mod. | — |
| IT-12 | Horizontal layout, stable order and paging | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-14 | Tabs above Search (MG3 shared layout) | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| IT-13 | Experimental gate and kept preference | Pending | AT2-TABS | PASS | Related predicates only — Development fixture. Reconcile each original menu, layout and refusal condition. | `run-lju0sgvm/AT2-TABS` |
| SC2-01 | Exact cooldown on a dedicated server | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC2-02 | Vanilla client on a companion server | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC2-03 | QoL on servers without the companion | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC2-04 | Singleplayer with and without the companion | Pending | AT2-TARGET | PASS | Related predicates only — Integrated host suspend/enable predicates. Add packaged companion install. | `run-eh15yr47/AT2-TARGET` |
| SC2-05 | Server configuration | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC2-06 | Tick freeze and tick rate | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC2-07 | Disconnect, server switch, chunk unload | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC2-08 | Production install | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC3-01 | Real-network interoperability | Pending (blocked until the EULA is accepted by the user) | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC3-03 | Recovery after overload on a real network | Pending (blocked until the EULA is accepted by the user) | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC3-02 | Several real clients | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC4-01 | QoL client on Paper with the plugin (real network) | Pending (blocked until the EULA is accepted by the user) | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC4-02 | Unmodded client on Paper with the plugin | Pending (blocked until the EULA is accepted by the user) | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC4-03 | Alongside other plugins | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC4-04 | Plugin disable and server restart | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC4-05 | Several clients and load on Paper | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC4-06 | In-server Paper benchmark (SC4.1) | Pending (blocked until the EULA is accepted by the user) | — | Unexecuted | Unmigrated — Benchmark suspended under repository policy. | — |
| SC7-01 | Paper console diagnostics | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC7-02 | Paper permission and player states | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC7-03 | Fabric server diagnostics | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC7-04 | Disabled companion and label conflict | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC8-01 | Singleplayer with Unified Client alone | Pending | AT2-TARGET | PASS | Related predicates only — Integrated host and authoritative Shulker only. Add the exact installed profile. | `run-eh15yr47/AT2-TARGET` |
| SC8-02 | Singleplayer with Unified Server Fabric too | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC8-03 | LAN host and LAN guest | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC8-04 | Remote Fabric server, opt-in | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC8-05 | Remote Paper server, opt-in | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC8.1-01 | BUG-SC8-01 regression: remote Paper answers | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC8-06 | Fallback and Target Info off | Pending | AT2-TARGET | PASS | Related predicates only — Local companion fallback only. External fixtures remain AT3. | `run-eh15yr47/AT2-TARGET` |
| SC9.1-01 | Fabric: change, reload and audit | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC9.1-02 | Fabric: disable and enable live | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC9.1-03 | Paper: live enable, provider off and limits | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC9.1-04 | Paper: `unified.admin.config` with a permission plugin | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC9.1-05 | File safety | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SC9.1-06 | Fabric and Paper chat readability (SC9.1.1) | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| SET-ML-01 | Fabric: nothing changed for players | Pending | AT1-SETTINGS | PASS | Related predicates only — 26.3 Fabric evidence. Add the Settings-only migration fixture. | `run-eh15yr47/AT1-SETTINGS` |
| SET-ML-02 | NeoForge: Options button and workspace look | Pending | — | Unexecuted | Unmigrated — Wrap interim NeoForge test with verdict and audio adapters. | — |
| SET-ML-03 | NeoForge: key in a world and in Controls | Pending | — | Unexecuted | Unmigrated — Add the NeoForge installed-runtime input adapter. | — |
| SA-01 | Options button placement | Pending | AT1-SETTINGS | PASS | Direct predicate — Production Options geometry and key registration. | `run-eh15yr47/AT1-SETTINGS` |
| SA-02 | Options button keyboard and language | Pending | AT1-SETTINGS | PASS | Related predicates only — Add Options-specific keyboard and Portuguese coverage together. | `run-eh15yr47/AT1-SETTINGS` |
| SA-04 | Sidebar expansion remembered | Pending | AT2-SETTINGS | PASS | Direct predicate — Sidebar state asserted after a new JVM opens the saved profile. | `run-eh15yr47/AT2-SETTINGS` |
| SA-03 | Mod Menu Configure button | Pending | AT2-MODMENU-PACKAGED | PASS | Direct predicate — Production Configure screen and return to the supplied parent. | `run-lju0sgvm/AT2-MODMENU-PACKAGED` |
| R1-01 | Upgrade the PO's own instance | Pending | AT1-SETTINGS | PASS | Related predicates only — Build the isolated legacy-install migration fixture. | `run-eh15yr47/AT1-SETTINGS` |
| R1-02 | Every choice kept | Pending | AT1-SETTINGS | PASS | Related predicates only — Legacy key covered. Add the full legacy configuration corpus. | `run-eh15yr47/AT1-SETTINGS` |
| R1-03 | Daily features unchanged | Pending | AT1-SETTINGS | PASS | Related predicates only — Some daily features run with the production JAR. Add the full historical workflow. | `run-eh15yr47/AT1-SETTINGS` |
| R1-04 | Old JAR left installed | Pending | — | Unexecuted | Unmigrated — Wrap duplicate-legacy-JAR loader rejection. | — |
| R1-05 | Server companion with the new client | Pending | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| R21-01 | FastQuit with the Java build | Pending | AT2-FASTQUIT | PASS | Related predicates only — Integrated-world flow. Add exact packaged and historical worlds. | `run-lju0sgvm/AT2-FASTQUIT` |
| R21-02 | Fast IP Ping and the settings panel with the Java build | Pending | AT2-FAST-PING | PASS | Related predicates only — Local LAN and Settings. External address variants need fixtures. | `run-eh15yr47/AT2-FAST-PING` |
| R22-01 | Inventory Search and the shared layout with the Java build | Pending | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Geometry and nested contents. Add exact packaged upgrade profile. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| R22-02 | Inventory Tabs (experimental) with the Java build | Pending | AT2-TABS | PASS | Related predicates only — Development-only. Keep it excluded from production. | `run-lju0sgvm/AT2-TABS` |
| R22-03 | Enhanced Statistics with the Java build | Pending | AT2-STATS | PASS | Related predicates only — Synthetic stats. Add a repeatable upgraded long-lived profile. | `run-eh15yr47/AT2-STATS` |
| R23-01 | Settings workspace with the Java build | Pending | AT2-SETTINGS | PASS | Related predicates only — Navigation, autosave and geometry in the test workspace. | `run-eh15yr47/AT2-SETTINGS` |
| R23-02 | Settings choices and the experimental gate with the Java build | Pending | AT2-SETTINGS | PASS | Related predicates only — Sidebar, switch and experimental gate across restart. | `run-eh15yr47/AT2-SETTINGS` |
| R24-01 | The PO's instance without Fabric Language Kotlin | Pending | AT1-SETTINGS | PASS | Related predicates only — No added Kotlin fixture. Add exact upgrade setup. | `run-eh15yr47/AT1-SETTINGS` |
| R24-02 | Next to a mod that needs Fabric Language Kotlin | Pending | — | Unexecuted | Unmigrated — Migrate the packaged coexistence case with the optional Kotlin fixture. | — |
| US-01 | Creative search in Portuguese | Pending | AT2-UNIFIED-SEARCH | PASS | Direct predicate — Portuguese search and canonical results. | `run-eh15yr47/AT2-UNIFIED-SEARCH` |
| US-02 | Recipe book keeps availability | Pending | AT2-UNIFIED-SEARCH | PASS | Direct predicate — Recipe availability, filter and ordering assertions. | `run-eh15yr47/AT2-UNIFIED-SEARCH` |
| US-03 | Language and resource-pack changes | Pending | AT2-UNIFIED-SEARCH | PASS | Direct predicate — Language and resource-pack reload. | `run-eh15yr47/AT2-UNIFIED-SEARCH` |
| US-04 | Feature off equals vanilla | Pending | AT2-UNIFIED-SEARCH | PASS | Direct predicate — Feature toggle compared against baseline results. | `run-eh15yr47/AT2-UNIFIED-SEARCH` |
| US-05 | JEI present | Blocked (JEI not integrated in US2: its alias API cannot follow the switch; PO decision Q-USR13, spec §11.4). Until then, with JEI installed, only check that JEI's search is unchanged and nothing crashes | — | Unexecuted | Unmigrated — RV coverage and Q-USR13. | — |
| US-06 | Compatibility pass | Pending | AT2-UNIFIED-SEARCH | PASS | Related predicates only — Core behavior asserted. Add third-party coexistence. | `run-eh15yr47/AT2-UNIFIED-SEARCH` |
| QA1-01 | Packaged release candidate on Linux | Blocked (no release candidate: V1, R3, R4, US2 pending) | — | Unexecuted | Unmigrated — Full release-candidate matrix and distribution gates. | — |
| QA1-02 | Packaged release candidate on Windows 11 | Blocked (no release candidate) | — | Unexecuted | Unmigrated — Full release-candidate matrix and distribution gates. | — |
| QA1-03 | Companion on the PO's Paper server | Blocked (no release candidate; needs separate PO authorisation) | — | Unexecuted | Unmigrated — Full release-candidate matrix and distribution gates. | — |
| QA1-04 | Unified client without a companion | Blocked (no release candidate) | — | Unexecuted | Unmigrated — Full release-candidate matrix and distribution gates. | — |
| QA1-05 | Companion rollback | Blocked (as QA1-03) | — | Unexecuted | Unmigrated — Full release-candidate matrix and distribution gates. | — |
| SET-ML-04 | NeoForge: missing Kotlin for Forge | Dropped 2026-12-09 (R2.4) | — | Unexecuted | Unmigrated — Dropped under R2.4. Retain original QA disposition. | — |
| FQ-01 | Normal Save and Quit | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-02 | Immediate reopening | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-03 | Open another world | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-04 | Exit the game during a background save | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated shutdown. Add a real menu exit while a save is blocked. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-05 | Data persistence | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-06 | Vanilla comparison | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-07 | Multiplayer | Passed | — | Unexecuted | See [AT3 network coverage](#at3-network-coverage). | — |
| FQ-08 | Other world operations while saving | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-09 | Logs and errors | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FQ-10 | Open to LAN | Passed | AT2-FASTQUIT | PASS | Related predicates only — Integrated save/reopen predicates. Reconcile original sequence. | `run-lju0sgvm/AT2-FASTQUIT` |
| FIP-01 | Tailscale IPv4 | Passed | — | Unexecuted | Unmigrated — Add isolated equivalent of the Tailscale route. | — |
| FIP-02 | MagicDNS hostname | Passed | — | Unexecuted | Unmigrated — Add reproducible MagicDNS resolution evidence. | — |
| FIP-03 | LAN IPv4 | Passed | AT2-FAST-PING | PASS | Related predicates only — Local LAN and resolver probe. Match original route as applicable. | `run-eh15yr47/AT2-FAST-PING` |
| FIP-04 | Feature toggle | Passed | AT2-FAST-PING | PASS | Related predicates only — Local LAN and resolver probe. Match original route as applicable. | `run-eh15yr47/AT2-FAST-PING` |
| FIP-05 | Joining is unaffected | Passed | AT2-FAST-PING | PASS | Related predicates only — Local LAN listing. Add isolated join assertion. | `run-eh15yr47/AT2-FAST-PING` |
| FIP-06 | Public-IP fallback | Passed | AT2-FAST-PING | PASS | Related predicates only — Public-IP unit coverage. Use controlled resolver for expanded scenario. | `run-eh15yr47/AT2-FAST-PING` |
| FIP-07 | Invalid or unreachable address | Passed | AT2-FAST-PING | PASS | Related predicates only — Local LAN and resolver probe. Match original route as applicable. | `run-eh15yr47/AT2-FAST-PING` |
| SH-01 | Contents update | Passed | AT2-TARGET | PASS | Related predicates only — Local placed-Shulker evidence. Extend original session and cache conditions. | `run-eh15yr47/AT2-TARGET` |
| SH-02 | Block replacement | Passed | AT2-TARGET | PASS | Related predicates only — Local placed-Shulker evidence. Extend original session and cache conditions. | `run-eh15yr47/AT2-TARGET` |
| SH-03 | Session reset | Passed | AT2-TARGET | PASS | Related predicates only — Local placed-Shulker evidence. Extend original session and cache conditions. | `run-eh15yr47/AT2-TARGET` |
| ES-01 | Vanilla parity and switch | Passed | AT2-STATS | PASS | Related predicates only — Synthetic stats and UI. Extend accessibility or historical data as applicable. | `run-eh15yr47/AT2-STATS` |
| ES-02 | Paper server | Passed | — | Unexecuted | Unmigrated — AT3 Paper runtime. | — |
| ES-03 | Long-lived player | Passed | AT2-STATS | PASS | Related predicates only — Synthetic statistics. Add long-lived player fixture. | `run-eh15yr47/AT2-STATS` |
| ES-04 | Portuguese | Passed | AT2-STATS | PASS | Related predicates only — Synthetic stats and UI. Extend accessibility or historical data as applicable. | `run-eh15yr47/AT2-STATS` |
| ES-05 | Keyboard, narrator, small window | Passed | AT2-STATS | PASS | Related predicates only — Synthetic stats and UI. Extend accessibility or historical data as applicable. | `run-eh15yr47/AT2-STATS` |
| ES-06 | Modded statistics | Passed | — | Unexecuted | Unmigrated — Stage optional modded-statistics fixture. | — |
| ES-07 | Preferences after a restart | Passed | AT2-STATS | PASS | Related predicates only — Local preference reload. Add JVM restart for complete case. | `run-eh15yr47/AT2-STATS` |
| IS-01 | Basic search | Passed | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-02 | Keys while typing | Passed | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-03 | Clicks unchanged | Passed | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-04 | Screens and placement | Passed | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-05 | Inventory Mouse Tweaks | Passed | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-06 | Live contents and Paper | Passed | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local updates. Paper remains AT3. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| IS-07 | Recipe viewers | Passed | — | Unexecuted | Unmigrated — Add exact recipe-viewer combinations under RV. | — |
| IS-08 | Portuguese and narrator | Passed | AT2-INVENTORY-SEARCH | PASS | Related predicates only — Local container, input and layout predicates. Extend historical configuration as applicable. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |

## Specification acceptance IDs

These links supplement the QA register. Each fixture supplies representative
evidence. Close individual criteria only after their full applicability and
predicates are covered.

| Source | Criteria | AT2 scenario | Local verdict | Remaining work | Evidence |
| --- | --- | --- | --- | --- | --- |
| [food-hud](../qol/specifications/food-hud-v1.md) | FH-AC-1, FH-AC-2, FH-AC-3, FH-AC-4, FH-AC-5, FH-AC-6, FH-AC-7, FH-AC-8, FH-AC-9, FH-AC-10, FH-AC-11, FH-AC-12, FH-AC-14, FH-AC-17, FH-AC-18 | AT2-FOOD | PASS | Review remaining predicates and external variants in the specification. | `run-lju0sgvm/AT2-FOOD` |
| [food-hud](../qol/specifications/food-hud-v1.md) | FH-AC-13 | — | Unexecuted | AT3 authorized dedicated-server fixture. | — |
| [food-hud](../qol/specifications/food-hud-v1.md) | FH-AC-15 | — | Unexecuted | AppleSkin fixture. | — |
| [food-hud](../qol/specifications/food-hud-v1.md) | FH-AC-16 | — | Unexecuted | AppleSkin conflict and restart fixture. | — |
| [chat-heads](../qol/specifications/chat-heads-v1.md) | CH-AC-1, CH-AC-2, CH-AC-3, CH-AC-4, CH-AC-5, CH-AC-6, CH-AC-7, CH-AC-8, CH-AC-9, CH-AC-10, CH-AC-11, CH-AC-12, CH-AC-13, CH-AC-14, CH-AC-16 | AT2-CHAT | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-CHAT` |
| [chat-heads](../qol/specifications/chat-heads-v1.md) | CH-AC-15 | — | Unexecuted | Reference Chat Heads mod. | — |
| [chat-heads](../qol/specifications/chat-heads-v1.md) | CH-AC-17 | — | Unexecuted | Optional reference mod. | — |
| [keymap](../qol/specifications/keymap-v1.md) | KM-AC-1, KM-AC-2, KM-AC-3, KM-AC-4, KM-AC-5, KM-AC-6, KM-AC-7, KM-AC-8, KM-AC-9, KM-AC-10, KM-AC-11, KM-AC-12, KM-AC-13, KM-AC-14, KM-AC-15, KM-AC-16, KM-AC-17, KM-AC-19, KM-AC-R1, KM-AC-R2, KM-AC-R3 | AT2-KEYBOARD | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-KEYBOARD` |
| [keymap](../qol/specifications/keymap-v1.md) | KM-AC-18 | — | Unexecuted | AT3 isolated Paper session. | — |
| [zoom](../qol/specifications/zoom-v1.md) | Named feature criteria | AT2-ZOOM | PASS | Use the feature-specific backlog rows and fixture assertions. | `run-eh15yr47/AT2-ZOOM` |
| [shulker-preview](../qol/specifications/shulker-preview-v1.md) | SP-AC-1, SP-AC-2, SP-AC-3, SP-AC-4, SP-AC-5, SP-AC-6, SP-AC-7, SP-AC-9, SP-AC-10, SP-AC-11 | AT2-SHULKER | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-SHULKER` |
| [shulker-preview](../qol/specifications/shulker-preview-v1.md) | SP-AC-8 | — | Unexecuted | AT3 vanilla server. | — |
| [target-info](../qol/specifications/target-info-v1.md) | TI-AC-1, TI-AC-2, TI-AC-3, TI-AC-4, TI-AC-5, TI-AC-6, TI-AC-7, TI-AC-8, TI-AC-9, TI-AC-10, TI-AC-11, TI-AC-12, TI-AC-14, TI-AC-15, TI-AC-17, TP1-AC-1, TP1-AC-2, TP1-AC-3, TP1-AC-4, TP1-AC-5, TP1-AC-6, TP2-AC-1, TP2-AC-2, TP2-AC-3, TP2-AC-4, TP2-AC-5, TP2-AC-6, TP2-AC-7, TP3-AC-1, TP3-AC-2, TP3-AC-3, TP3-AC-4, TP3-AC-5, TP3-AC-6, TP3-AC-7 | AT2-TARGET | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-TARGET` |
| [target-info](../qol/specifications/target-info-v1.md) | TI-AC-13 | — | Unexecuted | AT3 server without companion. | — |
| [target-info](../qol/specifications/target-info-v1.md) | TI-AC-16 | — | Unexecuted | Jade fixture. | — |
| [target-info](../qol/specifications/target-info-v1.md) | SC2-AC-1, SC2-AC-2, SC2-AC-3, SC2-AC-4, SC2-AC-5, SC2-AC-6, SC2-AC-7, SC2-AC-8 | — | Unexecuted | AT3 companion validation and authorization. | — |
| [mouse-tweaks](../qol/specifications/mouse-tweaks-v1.md) | Named feature criteria | AT2-MOUSE | PASS | Use the feature-specific backlog rows and fixture assertions. | `run-eh15yr47/AT2-MOUSE` |
| [inventory-tabs](../qol/specifications/inventory-tabs-v1.md) | Named feature criteria | AT2-TABS | PASS | Use the feature-specific backlog rows and fixture assertions. | `run-lju0sgvm/AT2-TABS` |
| [sound-control](../qol/specifications/sound-control-v1.md) | SC-AC-1, SC-AC-2, SC-AC-3, SC-AC-4, SC-AC-6, SC-AC-7, SC-AC-8, SC-AC-9, SC-AC-11, SC-AC-13, SC-AC-14, SC-AC-17 | AT1-SOUND | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT1-SOUND` |
| [sound-control](../qol/specifications/sound-control-v1.md) | SC-AC-5 | AT2-SOUND-RESTART | PASS | Persisted rule and mute restored across new JVM. | `run-eh15yr47/AT2-SOUND-RESTART` |
| [sound-control](../qol/specifications/sound-control-v1.md) | SC-AC-10 | AT1-SOUND | PASS | Resource reload covered. Add virtual audio device change. | `run-eh15yr47/AT1-SOUND` |
| [sound-control](../qol/specifications/sound-control-v1.md) | SC-AC-12 | — | Unexecuted | Benchmark clause suspended. Functional long-session coverage remains. | — |
| [sound-control](../qol/specifications/sound-control-v1.md) | SC-AC-15 | — | Unexecuted | AT3 external vanilla-protocol server. | — |
| [sound-control](../qol/specifications/sound-control-v1.md) | SC-AC-16 | — | Unexecuted | Stage conflict mods. | — |
| [unified-search](../qol/specifications/unified-search-v1.md) | US-AC1, US-AC2, US-AC3, US-AC4, US-AC5, US-AC6, US-AC7, US-AC8, US-AC10, US-AC11 | AT2-UNIFIED-SEARCH | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-UNIFIED-SEARCH` |
| [unified-search](../qol/specifications/unified-search-v1.md) | US-AC9 | — | Unexecuted | RV batches and Q-USR13. | — |
| [enhanced-statistics](../qol/specifications/enhanced-statistics-v1.md) | ES-AC1, ES-AC2, ES-AC3, ES-AC4, ES-AC5, ES-AC6, ES-AC7, ES-AC8, ES-AC9, ES-AC10 | AT2-STATS | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-STATS` |
| [inventory-search](../qol/specifications/inventory-search-v1.md) | IS-AC1, IS-AC2, IS-AC3, IS-AC4, IS-AC5, IS-AC6, IS-AC7, IS-AC8 | AT2-INVENTORY-SEARCH | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-INVENTORY-SEARCH` |
| [inventory-search](../qol/specifications/inventory-search-v1.md) | IS-T4 | — | Unexecuted | Timing probe suspended. | — |
| [fastquit](../optimizations/specifications/fastquit-v1.md) | Named feature criteria | AT2-FASTQUIT | PASS | Use the feature-specific backlog rows and fixture assertions. | `run-lju0sgvm/AT2-FASTQUIT` |
| [fast-ip-ping](../optimizations/specifications/fast-ip-ping-v1.md) | Named feature criteria | AT2-FAST-PING | PASS | Use the feature-specific backlog rows and fixture assertions. | `run-eh15yr47/AT2-FAST-PING` |
| [m0-platform-foundations](../qol/specifications/m0-platform-foundations.md) | TX-T1, TX-T2, TX-T3, TX-T4, TX-T5, TX-T6, TX-T7, TX-T9, TX-T10, TX-T11, TX-T12 | AT2-CONFIG | PASS | Review remaining predicates and external variants in the specification. | `run-eh15yr47/AT2-CONFIG` |
| [m0-platform-foundations](../qol/specifications/m0-platform-foundations.md) | TX-T8 | AT2-CONFIG-NEWER | PASS | Read-only newer-schema protection. | `run-eh15yr47/AT2-CONFIG-NEWER` |


## AT3 network coverage

Minecraft 26.3, Linux desktop, 2026-12-12. AT3.1 executed the dedicated
cases with the PO's fixtures; the confirmation run `run-x7j5wwaj` passed
all eleven AT3 cases (see the
[AT3.1 record](../architecture/autonomous-acceptance.md#at31-dedicated-execution-desktop-2026-12-12)). The
[AT3 architecture](../architecture/autonomous-acceptance.md#at3-dedicated-server-and-tcp-acceptance-implemented-by-the-at3-brief-2026-12-12)
describes the fixtures and scenarios. Integrated, LAN and dedicated TCP
verdicts are separate. A BLOCKED case did not launch. A mapped QA ID is not
complete unless its remaining work is empty, and no QA register case is
marked passed by these runs.

| Case | Network | Verdict | Evidence |
| --- | --- | --- | --- |
| AT3-INTEGRATED-COMPANION | integrated | PASS | `run-x7j5wwaj/AT3-INTEGRATED-COMPANION` |
| AT3-INTEGRATED-HOST | integrated | PASS | `run-x7j5wwaj/AT3-INTEGRATED-HOST` |
| AT3-INTEGRATED-VANILLA | integrated | PASS (first attempt FAIL from a test defect, fixed) | `run-x7j5wwaj/AT3-INTEGRATED-VANILLA` |
| AT3-LAN | lan | PASS | `run-x7j5wwaj/AT3-LAN` |
| AT3-FABRIC-TCP | dedicated-tcp | PASS (AT3.1) | `run-x7j5wwaj/AT3-FABRIC-TCP` |
| AT3-FABRIC-NO-COMPANION | dedicated-tcp | PASS (AT3.1) | `run-x7j5wwaj/AT3-FABRIC-NO-COMPANION` |
| AT3-FABRIC-VANILLA | dedicated-tcp | PASS (AT3.1) | `run-x7j5wwaj/AT3-FABRIC-VANILLA` |
| AT3-FABRIC-MULTIPLAYER | dedicated-tcp | PASS (AT3.1) | `run-x7j5wwaj/AT3-FABRIC-MULTIPLAYER` |
| AT3-PAPER-TCP | dedicated-tcp | PASS (AT3.1) | `run-x7j5wwaj/AT3-PAPER-TCP` |
| AT3-PAPER-VANILLA | dedicated-tcp | PASS (AT3.1) | `run-x7j5wwaj/AT3-PAPER-VANILLA` |
| AT3-PAPER-LUCKPERMS | dedicated-tcp | PASS (AT3.1) | `run-x7j5wwaj/AT3-PAPER-LUCKPERMS` |

| QA ID | AT3 case | Verdict | Coverage and remaining work |
| --- | --- | --- | --- |
| SC2-01 | AT3-FABRIC-TCP | PASS (AT3.1) | Direct predicates for normal and ominous exact cooldowns over loopback TCP. Counting down over time and a real trial are not asserted. |
| SC2-02 | AT3-FABRIC-VANILLA; AT3-INTEGRATED-VANILLA | integrated PASS; TCP PASS (AT3.1) | No HELLO, no session, no queries. An unmodded (non-Fabric) client is not used: the test client carries Fabric and the companion JAR. |
| SC2-03 | AT3-FABRIC-NO-COMPANION; AT3-PAPER-TCP (plugin absent) | PASS (AT3.1) | Client-only lines. The client log line check is not asserted. |
| SC2-04 | AT3-INTEGRATED-COMPANION; AT3-INTEGRATED-HOST | PASS | Production JARs in one profile and Unified Client alone. Prism profiles are not used. |
| SC2-05 | AT3-FABRIC-TCP; AT3-PAPER-TCP | PASS (AT3.1) | Live equivalents (disable, provider off, broken JSON refused); the restart-with-file variants run on Paper. Since AT3.1 Fabric restarts as a real process and reads a file hand-edited while stopped. |
| SC2-06 | AT3-FABRIC-TCP | PASS (AT3.1) | Tick freeze and unfreeze. `/tick rate` is unmigrated. |
| SC2-07 | AT3-FABRIC-TCP | PASS (AT3.1) | Reconnect and target change only. Server switching and chunk unload are unmigrated. |
| SC2-08 | AT3-INTEGRATED-COMPANION | PASS | One protocol and core copy with both production JARs on the client. A separate dedicated install is the planned adapter. |
| SC3-01 | AT3-FABRIC-TCP; AT3-FABRIC-NO-COMPANION; AT3-FABRIC-VANILLA | PASS (AT3.1) | Steps 1–4, 6 (live) and 8 (restart, not kill). Step 5 (server switch) and step 7 (latency proxy) are unmigrated. |
| SC3-03 | AT3-FABRIC-TCP | PASS (AT3.1) | Flood, very low live limits and recovery with the restored defaults. |
| SC3-02 | — | Unexecuted | Several real clients and the spark profile. The profiling part falls under the benchmark suspension. |
| SC4-01 | AT3-PAPER-TCP | PASS (AT3.1) | Every SC4-01 step, including plugin removal. |
| SC4-02 | AT3-PAPER-VANILLA | PASS (AT3.1) | The client carries Fabric without Unified, not a vanilla launcher client. |
| SC4-03 | AT3-PAPER-LUCKPERMS | PASS (AT3.1) | With a permission plugin only. A world-protection plugin is unmigrated. |
| SC4-04 | AT3-PAPER-TCP | PASS (AT3.1) | Server stop while connected and restart. `/reload` plugin disable is unmigrated. |
| SC4-05 | — | Unexecuted | Several clients and spark (benchmark part suspended). |
| SC4-06 | — | Unexecuted | Benchmark suspended under repository policy. |
| SC7-01 | AT3-PAPER-TCP | PASS (AT3.1) | Start-up lines, help, status, validate, stats and the namespaced label. Tab completion is unmigrated. |
| SC7-02 | AT3-PAPER-TCP; AT3-PAPER-LUCKPERMS | PASS (AT3.1) | Player states from the console and permission states with LuckPerms. |
| SC7-03 | AT3-INTEGRATED-COMPANION; AT3-FABRIC-TCP | integrated PASS; TCP PASS (AT3.1) | Status, validate, player and the namespaced label. |
| SC7-04 | AT3-PAPER-TCP | PASS (AT3.1) | Step 1, disabled start. Step 2, label conflict, is unmigrated. |
| SC8-01 | AT3-INTEGRATED-HOST | PASS | Host session, cooldown and summary with the production JAR. Hopper updates and the content-icon setting stay with AT2-TARGET. |
| SC8-02 | AT3-INTEGRATED-COMPANION | PASS | Status Shulker line, validate 0 FAIL, one companion. The duplicate-channel log check is not asserted. |
| SC8-03 | AT3-LAN | PASS | Host and guest lines and the guest's last-seen contents after a real open. |
| SC8-04 | AT3-FABRIC-TCP | PASS (AT3.1) | Default off, live opt-in after reconnect and the locked box. The opt-in survives a real process restart (AT3.1); the start-up warning line is not asserted. |
| SC8-05 | AT3-PAPER-TCP | PASS (AT3.1) | Opt-in summary. The spawn-protection non-operator case is unmigrated. |
| SC8.1-01 | AT3-PAPER-TCP | PASS (AT3.1) | Summary over real Paper, cooldown, stats and irrelevant targets with no queries. The SC8 client JAR repeat is not run. |
| SC8-06 | AT3-FABRIC-NO-COMPANION | PASS (AT3.1) | Step 1. Step 2 stays with AT2-TARGET. |
| SC9.1-01 | AT3-FABRIC-TCP | PASS (AT3.1) | Every step, from the console and a level 3 and level 4 player. |
| SC9.1-02 | AT3-FABRIC-TCP | PASS (AT3.1) | Disable and enable. Returning without a reconnect is logged as an observation only. |
| SC9.1-03 | AT3-PAPER-TCP | PASS (AT3.1) | Every step. |
| SC9.1-04 | AT3-PAPER-LUCKPERMS | PASS (AT3.1) | Every step, plus `unified.admin` granted through LuckPerms alone. Completion is not asserted. |
| SC9.1-05 | AT3-FABRIC-TCP | PASS (AT3.1) | Invalid JSON refused and restored, no `.tmp` left. The read-only file is unmigrated. |
| SC9.1-06 | AT3-FABRIC-TCP; AT3-PAPER-LUCKPERMS | PASS (AT3.1) | Bold headings and section order in chat, green PASS lines. Chat width and console readability are not asserted. |
| R1-05 | AT3-FABRIC-TCP; AT3-INTEGRATED-COMPANION | integrated PASS; TCP PASS (AT3.1) | Current client and companion JARs together. |
| QA1-04 | AT3-FABRIC-NO-COMPANION | PASS (AT3.1) | Development artifacts only. No release candidate exists. |
| FQ-07 | AT3-FABRIC-MULTIPLAYER | PASS (AT3.1) | Leave and rejoin a remote server without a tracked save. |
| FIP-05 | AT3-FABRIC-MULTIPLAYER | PASS (AT3.1) | Joining a controlled dedicated endpoint after the pings. |
| R21-01 | AT3-FABRIC-MULTIPLAYER | PASS (AT3.1) | The multiplayer part. |
| R21-02 | AT3-FABRIC-MULTIPLAYER | PASS (AT3.1) | Controlled dedicated endpoint ping. |
| TI-12 | — | Unexecuted | Paper parity of client-only Target Info data needs a Paper Target Info fixture. AT3-PAPER-TCP covers only the trial-spawner and Shulker lines. |
| IT-09 | — | Unexecuted | Inventory Tabs is Development-only and has no Paper protection fixture. |
| ES-02 | — | Unexecuted | Enhanced Statistics on Paper is not part of the AT3 brief. |
| QA1-03 | — | Unexecuted | The PO's own Paper server. Excluded: AT3 never touches personal servers. |
| QA1-05 | — | Unexecuted | As QA1-03. |

Hosted Linux CI: AT3-INTEGRATED-COMPANION and AT3-INTEGRATED-HOST PASS
([client run 49023046519](https://github.com/brener-fregulia/Unified/actions/runs/49023046519)).

Specification criteria: SC2-AC-1 to SC2-AC-8 and TI-AC-13 map to
AT3-FABRIC-TCP and AT3-FABRIC-NO-COMPANION (PASS (AT3.1)). FH-AC-13, KM-AC-18,
SP-AC-8 and SC-AC-15 still need feature-specific dedicated fixtures and
remain unexecuted.

## Hosted evidence

- [Linux acceptance job](https://github.com/brener-fregulia/Unified/actions/runs/48917202318/job/150447054977)
  ran six graphical cases with Xvfb, Mesa llvmpipe and OpenAL null audio.
- [Windows retry](https://github.com/brener-fregulia/Unified/actions/runs/48918748460)
  verified process cleanup and native null-audio preflight. Minecraft's
  OpenGL startup aborted in both graphical cases. The final runner
  classifies that startup prerequisite as BLOCKED. The historical artifact
  retains the original FAIL records. Neither case supplies Windows
  gameplay evidence.

## R4-S0 universal server spike (development evidence, not acceptance)

2026-12-12, run `build/acceptance/run-o3wsn1cp`, suite `r4-s0` (in no
profile). The R0.1 spike server JAR (SHA-256 `e5469613…4f04`) ran
unchanged on dedicated servers in the PO's fixtures.

| Case | Verdict | Notes |
| --- | --- | --- |
| R4S0-FABRIC | PASS | Own adapter only, Mixin PASS, clean shutdown |
| R4S0-PAPER | PASS | Own adapter only, one extracted library identical to the nested entry, class-loader isolation, clean shutdown |
| R4S0-NEOFORGE | BLOCKED | Fixture `neoforge-26.3` not created by the PO |

No QA register case depends on these runs; the
[discovery §24](../discovery/universal-jar-feasibility.md#24-r4-s0-dedicated-server-revisit-2026-12-12)
interprets them.

## R4-S1 universal Unified Server JAR (2026-12-14)

AT3 `run-_8lwfdf5`: 11/11 PASS with the universal JAR `b6d584ce…1781`
frozen once for the Fabric and Paper roles. Suite `r4-s1`
`run-zw5ldj3w`: 3/3 PASS. Details in
[server companion §22.8](../architecture/unified-server-companion.md#228-validation-2026-12-14-desktop-local-first).
