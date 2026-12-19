# SA4 Paper safety gate · 2026-12-19

**Status: BLOCKED at the SA4 §3 safety gate. PO decision required.**
No Paper mutation was implemented and no capability is advertised. Unified
Server Paper is unchanged and stays read-only, with Shulker Preview and
Shulker Summary only. Starting HEAD `144a70f`.

The PO brief "SA4 — Paper Shulker Access" (2026-12-19) asks for the same
qualified experience as dedicated Fabric on Paper 26.3. It requires the
Paper transaction boundary to be demonstrated first. It does not allow NMS,
reflection on private implementation details, escrow or journaling without
explicit approval. This document records why the supported Paper API cannot
meet the existing contract unchanged. It sets out three alternatives and the
minimum decision needed.

Evidence labels follow the [engineering knowledge base](../engineering/README.md):
**Static** means bytecode or API inspection, not a live run.

## Inputs inspected

| Input | Identity |
| --- | --- |
| Paper API | `io.papermc.paper:paper-api:26.3.build.273-stable` (the module's `paper_api_version`) |
| Paper server (Mojang-mapped, patched) | `tests/server-runtime/build/paper-cache/26.3-273/versions/26.3/paper-26.3.jar`, SHA-256 `8f7a7e5bcf7c0554866b8786aa91255355f4e2f51c7b37dfb04c28a4b6488de8` |
| Fabric engine and storage | `server/common/.../shulker/ShulkerEngine.java`, `VanillaStorage.java` at `144a70f` |
| Client schema 2 handling | `client/fabric/.../shulkeraccess/ShulkerAccessClient.java` at `144a70f` |
| SA1 Paper prototype | `tests/server-runtime/src/sa1paper/.../Sa1PaperPrototype.java` (setters plus rollback) |

All bytecode was read with `javap -p -c`, from the `.class` files extracted
from the server JAR above.

## Blocker 1: the Paper API cannot answer the existing observation contract

**Static.** Schema 2 of `unified:shulker_access` has three parts that need
vanilla menu internals:

1. **The menu state id.** `SA_STATE` and `SA_RESULT` carry the server's
   state id ([protocol draft §2.1](../specifications/shulker-access-protocol-v1-draft.md#21-fields)).
   The client uses it for currency and completion.
   - `ShulkerAccessClient` stores `ownState = state.stateId()`.
   - It treats an observation as current only while `current.getStateId() == ownState`.
   - It completes an `OK` only once `ShulkerAccessLimits.reached(current.getStateId(), awaitState)`.

   Paper API 26.3.build.273 exposes no state id. `InventoryView`,
   `Inventory` and `HumanEntity` have no accessor, and no class in the API
   JAR mentions one.
2. **The cursor digest.** The action carries a fold of vanilla's
   per-component hashes (CRC32C `HashOps`, §4.2). The server must compute
   the same value. The draft already says that Paper "must provide an
   equivalent from the Bukkit API or an approved alternative". The API has
   no such hash. Rebuilding vanilla's hash encoding of every data component
   through Paper's data-component API would be a re-implementation of
   internal codecs, not API use.
3. **Ordering.** `Player.updateInventory()` gives a full synchronization
   (`CraftPlayer.updateInventory` → `AbstractContainerMenu.sendAllDataToRemote`).
   That call increments the state id, but its value is not visible to the
   plugin.

**Consequence.** A Paper engine on the public API can send a correct
full synchronization, but it cannot fill the `stateId` field the existing
client checks. With a guessed value, every `OK` reaches the client's 5 s
unknown-outcome path, or every observation looks stale. A guess based on
the client's own claim (claimed id + 1) would depend on an increment
count that the API does not specify. This is not a loss or duplication
risk, because the server never trusts either value. It does break the
client contract, which only a protocol decision can change.

## Blocker 2: Bukkit container setters run third-party code between writes

**Static**, Paper 26.3 build 273. Every public container write ends in
Minecraft's own setter, followed by block notification:

```
CraftInventory.setItem(i, item)
  → Container.setItem(i, CraftItemStack.asNMSCopy(item))
RandomizableContainerBlockEntity.setItem
  → unpackLootTable(null)                     (loot generation, if a table is pending)
  → BaseContainerBlockEntity.setItem
      → getItems().set(i, stack)              (the write)
      → stack.limitSize(getMaxStackSize(stack))
      → setChanged()
          → Level.blockEntityChanged(pos)
          → Level.updateNeighbourForOutputSignal(pos, block)
              → for a comparator beside the block, or behind a redstone conductor:
                Level.neighborChanged(...) → NeighborUpdater.executeUpdate
                  → new BlockPhysicsEvent(...); PluginManager.callEvent(...)   (plugin listeners)
                  → BlockState.handleNeighborChanged → DiodeBlock.neighborChanged
                      → checkTickOnNeighbor, or dropResources + removeBlock
```

The listener runs synchronously **after** the slot has changed and
**before** the setter returns. Plugin exceptions are caught by the event
manager. A `ReportedException` from block code still propagates after the
write.

**Counterexample (control flow).** Take a chest with a comparator beside
it. Slot 0 holds 8 named stones and slot 1 holds a Shulker Box. A
`QUICK_MOVE_IN` (Alt + Shift + left) moves the stones into the box. Through
Bukkit setters that takes two block-entity writes.

1. `setItem(0, empty)` fires `BlockPhysicsEvent`. A listener, such as a
   sorting, hopper-emulation or protection plugin, sees the chest with the
   stones gone and the box still unchanged. Suppose it puts its own copy
   of the 8 stones back in slot 0, or moves the box to slot 5.
2. `setItem(1, boxWith8)` then publishes. In the first case the stones are
   duplicated (8 in slot 0 and 8 in the box). In the second case an
   unchanged box stays in slot 5 and a credited box appears in slot 1,
   which also duplicates the stones.

Revalidating between the writes does not help. If it fails after write 1,
the engine must restore slot 0 after a listener has observed the change.
That is the compensation the SA3 rules forbid
([SA3 failure model](sa3.md#failure-model-and-executable-counterexamples)).
The SA1 prototype's rollback (`view.setItem(raw, beforeBox)`,
`view.setCursor(beforeCursor)`) is exactly that path.

The same holds for any plan with two block-entity cells. With a single
block-entity cell, a narrower boundary is conceivable (alternative A1):
write the cells that fire no callbacks first, then the one block-entity
cell last, and check comparators beforehand. That rests on the call graph
above, not on an API guarantee.

Writes to the player's own storage fire no plugin events in this build:

- `Inventory.setItem` is `NonNullList.set`, or `EntityEquipment.set` for the offhand.
- `CraftHumanEntity.setItemOnCursor` calls `setCarried` and then sends the cursor packet at once (`broadcastCarriedItem`).

## Blocker 3: identity is weaker than the qualified Fabric adapter

**Static.**

- **Shared stack references.** `CraftInventory.getItem` returns mirrors, so
  the API cannot show when two cells share one stack object. Fabric's
  `VanillaStorage` rejects shared stack references before any write (the
  [SA3 alias counterexample](sa3.md#failure-model-and-executable-counterexamples)).
  On Paper they could not be detected. Writes that replace whole stacks
  would split a shared stack and duplicate it. Vanilla does not produce
  this state; only a faulty plugin or NMS code would.
- **Storage provenance.** Plugin inventories (shop menus, `/invsee`,
  backpacks) can open a 27-slot `CHEST` view whose `getHolder()` is a
  real `Chest`. Through the API a view can be tied to the live block by
  comparing `view.getTopInventory()` with `block.getState(false)`'s
  inventory. `CraftInventory.equals` delegates to the underlying
  `Container.equals`, which is identity for block entities. That is
  implementation behavior, not documented API, but it is workable.
- **Backing type.** The exact backing-class checks that Fabric needs, and
  that rejected Lithium's `LithiumStackList`, are not expressible. Paper
  ships no such alternate list, but forks and NMS plugins can.

## What does work on the public API

**Static**, Paper 26.3 build 273:

- **Generation from events.** Every serverbound click fires
  `InventoryClickEvent` in `handleContainerClick`, including clicks the
  client predicted correctly. `InventoryOpenEvent`, `InventoryCloseEvent`,
  `InventoryDragEvent`, `InventoryCreativeEvent`, `InventoryMoveItemEvent`
  and `InventoryPickupItemEvent` cover the other vanilla paths. Direct
  `setItem` calls by plugins fire nothing. The semantic snapshot comparison
  still catches every visible change, with the same accepted limit as
  Fabric: a change restored before the next comparison is not seen.
- **Full synchronization before an answer** (`Player.updateInventory()`), on
  the same connection as the plugin message.
- **Policy and permission.** Q-SA6 is already decided: a cancellable
  Unified event, no synthetic click events, a startup warning, and
  `unified.shulker_access` with default `false`.

## Alternatives for the PO

### A1: Bukkit API only, with a new observation schema and a narrower write boundary

- **Protocol.** Add schema 3 of `unified:shulker_access` under Protocol V1,
  with no new frame layout, and declare it explicitly in `SCHEMAS`.
  - The server sends a full vanilla synchronization immediately before every `SA_STATE` and `SA_RESULT`, on the same connection.
  - The `stateId` the server sends is 0 and ignored. On processing the answer, the client adopts its own menu state id as the revision's state.
  - The server does not check the observed state id and cursor digest. Under schema 2 they are already mismatch checks only. The guarantee rests on the single-use revision bound to an event-driven generation and full semantic snapshots.
  - Fabric keeps schema 2. The client gains a schema 3 path.
- **Writes.**
  - Callback-free cells first: the player's main inventory, hotbar and offhand, and the Ender Chest after its listeners are verified.
  - The cursor next, then at most one block-entity cell, last.
  - Refuse every plan that changes two block-entity cells. That is `QUICK_MOVE_IN` from a chest or barrel slot into a box in the same container. It could be allowed only when no comparator is within range.
  - No restoration after the first write. A read-back mismatch is `FAULT`.
- **Relies on** the behavior of Paper 26.3 traced above, which the API
  does not promise. It needs a supported-build guard (refuse on other
  builds or forks) and re-inspection on every Paper update.
- **Limits.** Shared stack references cannot be detected. One documented
  interaction is refused that Fabric allows.
- **Cost.** Protocol and client work as well as the plugin.

### A2: approved Paper NMS adapter (Mojang-mapped), reusing the Fabric engine

- Paper 26.3 runs with Mojang mappings, the same names `server/common` is
  compiled against.
- A Paper adapter would reuse `ShulkerEngine` and `VanillaStorage`:
  - exact-class and backing-list checks;
  - shared-reference alias rejection;
  - the menu state id and `CursorDigest`;
  - publication by reference without callbacks;
  - `setChanged` only after commit.
- Bukkit events replace the Fabric Mixins for the menu generation
  (`InventoryClickEvent`, open and close).
- Schema 2 and the client stay unchanged, and parity with dedicated Fabric
  is complete, including two-block-entity plans.
- **Needs approval of:**
  - NMS in `:plugins:paper` (the companion architecture's module rules and Shulker Access §9 both reserve this for the PO);
  - build tooling: paperweight-userdev, or reuse of the Loom Mojang-mapped inputs, which the module does not use today;
  - re-qualifying Paper's patched vanilla classes on every supported build.
- The plugin is already released per Minecraft version (`26.3.x`), so a
  per-version lock fits the existing version scheme.

### A3: keep Paper read-only for REL1

- No change. Shulker Preview, Shulker Summary and the existing
  availability rules continue, and Inventory Tabs stays hidden on Paper.
- The PO's personal server keeps read-only previews.
- SA4 moves after SA5 or after REL1.

## Recommendation and minimum decision

**Recommendation: A2.** It is the only option that keeps the boundary
already qualified on Fabric, with:

- reference publication without callbacks;
- shared-alias rejection;
- the state id and cursor digest;
- schema 2 without a client change.

It confines the new risk to a reviewed dependency instead of an informal
reliance on Paper's call graph. A1 is feasible but weaker. It still
depends on implementation behavior, adds a protocol schema and refuses one
interaction. A3 is the safe default if neither is acceptable.

**Minimum decision needed:** choose A1, A2 or A3.

- **For A2,** also approve:
  - Mojang-mapped NMS in Unified Server Paper, limited to the Shulker Access adapter;
  - the build approach, paperweight-userdev or the Loom Mojang-mapped inputs (a new Gradle plugin or dependency needs approval under AGENTS.md).
- **For A1,** also approve:
  - schema 3 (the semantics above);
  - the supported-build guard;
  - the refusal of plans with two block-entity cells;
  - the shared-reference limitation.

## Not done in this milestone

No Paper code, protocol, client, configuration, permission or packaging
change. No acceptance run. No Paper scenario can pass without an engine,
and the existing Paper regressions (`SA32-PAPER`) cover unchanged bytes.
No installation guide is given, because there is nothing new to install.
The consolidated manual PO regression and the SA3.5 focus-monitor incident
remain open, as recorded in [SA3](sa3.md#sa35-transactional-interaction-completion).

## Handoff

For whoever resumes SA4 after the PO's decision:

- **Already established (Static, Paper 26.3 build 273), no need to repeat:**
  the three blockers and the "What does work" section above.
- **Paper fixture:** `paper-26.3` (created by the PO). The server JAR is in
  `tests/server-runtime/build/paper-cache/26.3-273/`. Paper 26.4 still has
  no qualified fixture.
- **SA1 prototype** for the event and token shape: `tests/server-runtime/src/sa1paper/`.
  Do not reuse its rollback.
- **Next step if A2 is chosen:**
  - Choose the Mojang-mapped compile path.
  - Run `javap` on Paper's patched `ChestBlockEntity`, `BarrelBlockEntity`, `CompoundContainer`, `PlayerEnderChestContainer`, `Inventory` and `AbstractContainerMenu` against `VanillaStorage`'s assumptions.
  - Add generation listeners for Bukkit events.
  - Attach `ShulkerEngine` through `PaperCompanion`, with the policy `providers.shulker_access` and the permission `unified.shulker_access`.
- **Next step if A1 is chosen:**
  - Specify schema 3 in the protocol draft and get it approved.
  - Implement the client path, then the Paper adapter with the write order above.
