# Construction Vat ("Demiurgic Matrix"): design notes and handoff

Status: **Built, compiled and play-tested by the user** (phases 1 to 6, the instability and flawed-copy mechanic, redstone
modes and the event-mode safety setting). **Written but not yet built or tested:** the stability readout in the GUI, the
Jade goggles tooltip, and the price-list layout fix (section 22). The block, block entity, menu, screen, renderer and
registry are in `matrix/` and `client/`; the recipe and research entry are datapack JSON. Read this file first, then
`PROGRESS.md`. Sections 1 to 20 are the original design and per-phase notes; sections 21 and 22 record what changed since.

## 1. What we are building
An **Infusion Matrix altar with a Demiurgic Matrix block on top instead of the Infusion Matrix block.** Same shape and same
forming as the matrix. The Demiurgic Matrix holds one **archetype** item and, once formed, duplicates it by spending essentia
from nearby jars. The held item is both the source of the copy and the gate: you cannot build anything you have not
physically held.

Decision history: the glass-bottle idea (node-jar shape) was dropped. The bottle sealed the core where hoppers and
hands cannot reach; the matrix layout leaves the top block exposed, which is what the sided inventory needs.

## 2. Source tree (unchanged)
Reference `Thaumaturge-1.21.1` (v1.1.1; `TTIds`/`TTAspects`/`TTBlocks`). The addon is built and tested against it,
`neo_version=21.1.238` matches, and the API we need exists only there. The feat zip (v0.4.7, `TC*`) is not used.
The NeoForge and decompiled-Minecraft zips carry no version string; treat as 1.21.1 reference. The decompiled
Minecraft package root is `net/sourcecode/...`.

## 3. The altar (verified in `content/infusion/MatrixEnvironment`)
Positions relative to the top block M (the Demiurgic Matrix):
- **M-2, centre:** a `BlockPedestal` (the central pedestal).
- **M-2, four corners (+-1, +-1):** `BlockPillar`, and all four must be the same block for the pillar-set modifier.
- **M-3, four corners:** optional matrix-upgrade blocks (modifier data map).
- **M-1:** not checked. It is empty in a normal altar, so a hopper can sit directly under the Demiurgic Matrix.
- **Outer pedestals** within radius 8 (3 up, 7 down) are scanned for modifiers; the vat does not need them.
- Nothing is required above or beside M, so the Demiurgic Matrix's top and four sides are free.

`MatrixEnvironment.validLocation(level, pos)` only checks the central pedestal and the four pillars; it does not look
at the block at `pos`, so it works unchanged with the Demiurgic Matrix's position. `MatrixEnvironment.survey(level, pos)`
returns `cycleTime` (base 10, modified by pillar set, pedestals, upgrades), `costMult` (base 1.0, same sources),
`stabilityReplenish`, `pedestals`, `problemBlocks`. Both are public statics in the `content` package (not `api`), so
they can change in a Thaumaturge update.

**Forming** (verified, `BlockEntityInfusionMatrix.onRightClick`): `IInteractWithCaster.onCasterRightClick` (a wand or
caster right-click) sets `active=true` when `validLocation` passes. The server revalidates every 100 ticks idle and
every 20 while busy and clears `active` if the altar breaks. The matrix block itself is invisible
(`RenderShape.INVISIBLE`) and drawn by a renderer; the Demiurgic Matrix will be a visible translucent block.

## 4. Design

### 4.1 Block and forming
- New block `thaumaturge_solver:demiurgic_matrix` extending `BaseEntityBlock` (visible, translucent; like glass it should hide
  faces between identical blocks). Block entity implements `IInteractWithCaster`.
- Caster right-click: if not active and `validLocation`, set `active`, play a sound, sync (copy the matrix).
  If not valid, show action-bar `message.thaumaturge_solver.demiurgic_matrix.structure`.
- Plain right-click: if active, open the GUI (`useWithoutItem`); if dormant, show `vat.not_formed`.
- Periodic revalidation as above.

### 4.2 Inventory and sided access (standard `Capabilities.ItemHandler.BLOCK`)
One `ItemStackHandler`: slot 0 = **archetype** (limit 1), slots 1..N = **output** (N=4 recommended).

| Side queried | insert | extract |
|---|---|---|
| UP | archetype slot only | none |
| NORTH/SOUTH/EAST/WEST | archetype slot only | none |
| DOWN | none | output slots only |
| null | insert-only like a side; never unrestricted | none |

Verified hopper semantics (`VanillaInventoryCodeHooks`): a hopper pushing into a block queries side = opposite of the
hopper's facing, so a hopper above pushes with `UP`; a hopper pulling from the block above it queries `DOWN`. With the
altar this works physically: hoppers or pipes on top and sides insert, and a hopper at M-1 (directly under the
Demiurgic Matrix) pulls output. The addon already has the wrapper pattern (`DeconAutomation.InsertOnly`).
Archetype slot rules (`isItemValid`): slot empty, count 1, `AspectIndexAccess.of(stack)` not empty, stack **pristine**
(`getComponentsPatch().isEmpty()`), item not in tag `thaumaturge_solver:archetype_blacklist`. A hopper offering 64 gets 1
accepted. Automation cannot swap the archetype; only the player can (GUI slot), and the slot is locked while a job runs
so drained essentia is not wasted.

### 4.3 Job loop (copied from the matrix)
- **Cost:** `AspectIndexAccess.of(archetype)`, each amount times `max(0.5, env.costMult()) * config costMultiplier`,
  cast to int, zero entries dropped (this is exactly the matrix's `scaledCost`; its 0.5 floor is a private constant,
  so copy the value). So pillar sets and upgrades make the vat cheaper the same way they do infusion.
- **Speed:** one unit per `max(1, env.cycleTime()/2)` ticks, as the matrix does. So the same upgrades speed it up.
- Each cycle: for the first aspect still owed, `essentiaSources.drain(level, aspect, extend)`; on success reduce the
  owed list by 1 (`AspectList.reduce`). Snapshot cost and owed into a saved job (codecs: `AspectList.CODEC`,
  `ItemStack.CODEC`, as in `InfusionCraftJob`) so a reload mid-job changes nothing.
- When owed is empty: insert `new ItemStack(archetype.getItem())` into the first output slot with room (default
  components, count 1); if none has room, wait. Then start the next job (unlimited copies from one archetype).
  Redstone power pauses (recommended).
- **Starvation:** `EssentiaSources.drain` returns false then waits 200 ticks before polling again
  (`RETRY_DELAY_TICKS`). Show "starved of X"; call `invalidate()` when the player interacts to retry at once. Unlike
  the matrix there is no stability penalty in v1.
- **Stability/instability** (`InstabilityEvents`, `env.problemBlocks()`): ignored in v1, now implemented, see section 18.
- No owner or player binding: works offline and with automation. The decon table needs an owner; this does not.

### 4.4 Essentia sourcing
`new EssentiaSources(worldPosition)` (public constructor, default range 12; sorts candidates by `getSourcePriority()`
then distance; any block exposing `AspectCapabilities.CONTAINER` as an `IAspectSource`, including jars, which hold
250 each). Optional `.drainEffectTarget(Vec3)`; default target is the centre of `owner.below()`, so streams flow
toward the gap under the Demiurgic Matrix. It is in `content`, so a ~60 line fallback is scanning for
`AspectCapabilities.CONTAINER` and calling `drain(aspect, 1)`.

### 4.5 Gating
1. Possession: the archetype must be a real, pristine item the player held.
2. Crafting: gate the Demiurgic Matrix's own recipe behind a new research entry. Verified: entries are datapack JSON at
   `data/<ns>/thaumaturge/research_entry/<id>.json` with `category`, `name`, `parents`, `column`, `row`, `icons`,
   `stages[...]`. The infusion tree uses category `thaumaturge:infusion`; existing ids `thaumaturge:infusion`,
   `infusion_boost` (col -1,row 4), `infusion_stable` (col 1,row 4), `infusion_ancient` (0,6). A natural parent is
   `thaumaturge:infusion`. Free grid positions are not checked. **Recipe format not read** (recipes are generated in
   `data/recipe/TTRecipeProvider`, not stored as JSON).

## 5. Thought pass: balance, exploits, edge cases
- **Cost scale.** Base values are small (stick 1 herba; cobblestone 5 terra + 1 perditio; `#c:ingots/iron` 15
  metallum; 548 base entries plus recipe-derived). At the default cycle (about 5 ticks per unit) a 100-unit item takes
  about 25 s, faster with upgrades. A 64-stack of cobblestone is about 384 units, more than one jar. Essentia
  supply, not speed, is the limit. Start `costMultiplier=1.0`, tune in play.
- **Decon cannot feed a loop.** It reduces to primals and yields at most ONE pool aspect with probability
  `totalPrimals/80`, into the research pool, not essentia.
- **Component exploits.** Shulker contents, bundles, enchanted/damaged/named items, potions all carry a component
  patch, so "pristine only" rejects them, and output is rebuilt from the item type alone. Side effect: potions,
  tipped arrows and enchanted books cannot be templates. Relax later with an allow-list.
- **No-aspect items** are rejected. Modded items work only if they have base or recipe-derived aspects (links to
  idea #5 in PROGRESS.md).
- **Index timing.** The index is rebuilt on each server reload, synced on login, and returns `EMPTY` before first
  build. GUI shows "?" until then.
- **Compound aspects** are charged as themselves (jars hold them). Falling back to primals via `AspectPrimals.reduce`
  is a later option.
- **Server authority.** Menu only moves items; the block entity owns the job. Extend `AbstractSyncedBlockEntity`
  (`syncToClient()`, `setChangedAndSync()`).
- **Stalls.** Archetype slot full: a hopper holds its stack. Output full: job waits. Nothing is voided.
- **Chunk edges.** Jars in unloaded chunks are skipped; jobs pause.
- **Two vats sharing pedestals/pillars.** Not possible for the same M; separate altars are independent. A Demiurgic Matrix and
  a matrix cannot occupy the same M.
- **Hopper at M-1** sits in the space where the matrix would show the floating catalyst, but the vat does not use the
  central pedestal, so nothing conflicts. A pedestal item would be unrelated and ignored.

## 6. Verified API cheat sheet
- Register: `DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, id)`; blocks `BLOCKS.registerBlock(...)`; block
  items `ITEMS.registerSimpleBlockItem(block)` (`registry/TTBlocks`, `TTItems`, `TTBlockEntities`).
- Capability: `event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (be, side) -> handler)`.
- Menu pattern: `MenuDeconstructionTable extends AbstractTTMenu implements BlockMenu<BE>`, `SlotItemHandler`,
  `addInventoryExtendedSlots`, `addInventoryHotbarSlots`, `DataSlot`, client BE looked up from the buffer's BlockPos.
- Caster: `IInteractWithCaster.onCasterRightClick(Level, ItemStack casterStack, Player, BlockPos, Direction, InteractionHand)`.
- Aspects: `AspectIndexAccess.of(ItemStack)`; `AspectList.entries/amountOf/add/reduce/totalAmount/isEmpty`;
  `AspectInstance.aspect()/amount()`.
- Essentia: `EssentiaSources.drain(ServerLevel, Holder<IAspect>, int)`, `.invalidate()`; `IAspectContainer`,
  `IAspectSource`, `AspectCapabilities.CONTAINER`.
- Altar: `MatrixEnvironment.validLocation / survey`.
- `InfusionCraftedEvent` is posted by the matrix (not needed here).

## 7. Open decisions (recommended default first)
1. Output: internal 4-slot buffer pulled from below (recommended), or also place finished copies on the central
   pedestal like infusion does.
2. Archetype slot: removable only by the player, locked during a job (recommended).
3. Redstone: superseded by 18c (edge-triggered start/stop).
4. `costMultiplier` default 1.0 (stacks with the altar's `costMult`).
5. Research entry placement (parent `thaumaturge:infusion`) and the gated recipe (format unread).
6. Blacklist contents (tag exists, empty) and component allow-list beyond "pristine only".
7. Whether to use stability/instability later.
8. Demiurgic Matrix hitbox: full block or inset like the matrix (0.8 to 15.2).

## 8. Alternative (not chosen)
A portable "archetype item" holding a stack in a data component (bundle-style hooks `Item.overrideStackedOnOther` /
`overrideOtherStackedOnMe`). The vat's archetype slot could later accept either.

## 9. Files added (addon, under `src/main/resources`)
- `assets/thaumaturge_solver/textures/block/demiurgic_matrix.png` (16x16 translucent glass, inner and outer cube joined at the
  corners), `models/block/demiurgic_matrix.json` (cube_all, translucent), `models/item/demiurgic_matrix.json`,
  `blockstates/demiurgic matrix.json`.
- `data/thaumaturge_solver/loot_table/blocks/demiurgic_matrix.json`; `data/.../tags/item/archetype_blacklist.json` (empty).
- `lang/en_us.json`: block name and vat messages.
These reference an unregistered block; they do nothing until phase 1.

## 10. Phases
1. **[written, untested]** Register block, item, block entity (extends `AbstractSyncedBlockEntity`). Caster right-click forms the altar via
   `validLocation`; action-bar feedback. Build and look at it on top of an altar.
2. **[written, untested]** Sided `ItemStackHandler`, capability provider and archetype rules. Test hoppers on every face and at M-1.
3. Job loop with `EssentiaSources`, `survey` cost and speed, NBT save/load.
4. Menu and screen (archetype slot, output slots, cost and progress, "starved of X").
5. Research entry, gated recipe, config, JEI note, README/PROGRESS updates.
6. Polish: floating archetype renderer, particles, sounds, goggles readout (`IGogglesReadout`).

## 11. Phase 1 notes (what exists now)
- `/give @s thaumaturge_solver:demiurgic_matrix` or the Thaumaturge creative tab; no crafting recipe yet (phase 5).
- Wand/caster right-click on the Demiurgic Matrix: forms the altar if `MatrixEnvironment.validLocation` passes (action bar
  `vat.formed`), else shows `vat.structure`. Plain right-click shows `vat.formed` / `vat.not_formed` (placeholder for the
  phase 4 GUI). Idle revalidation every 100 ticks clears `active` if the altar breaks. `Active` is saved and synced.
- Test: build the altar as in section 12 (stone columns converted with Salis Mundus, then swap the matrix for the
  Demiurgic Matrix), then use a wand on the Demiurgic Matrix. Break a pillar and wait up to 5 s: right-click should now say dormant. Check it is translucent, that two
  adjacent Demiurgic Matrixs hide the face between them, and that it drops itself.
- Not done yet: sided inventory, jobs, GUI, recipe, research gate, renderer, sounds beyond the forming sound.

## 12. CORRECTION: the altar is built from stone and converted (verified in `BlueprintBootstrap`, `SalisMundusItem`)
Sections 3 and 11 described the *finished* altar. Players do not place pillars directly. Thaumaturge (like Thaumcraft 6)
has a **multiblock conversion**: build the shape from plain Arcane Stone, then right-click a block of it with **Salis
Mundus** dust. That runs `DustTriggerMultiblockRecipe` (recipe `infusion_altar`, gated by research `infusion`) against the
datapack `Blueprint` `thaumaturge:infusion_altar`, and every block of the shape changes at once (with effects).
Blueprint, 3x3x3, layers listed top to bottom (`' '` = ignored cell):
```
M    (top)       M-1               M-2 (bottom)
 .  .  .         A  .  A           E  .  N        I = Infusion Matrix (kept)
 .  I  .         .  .  .           .  P  .        A = Arcane Stone  -> becomes AIR
 .  .  .         A  .  A           S  .  W        E/N/S/W = Arcane Stone -> Arcane Pillar facing that way
                                                  P = Arcane Pedestal (kept)
```
So before conversion each corner column is **two Arcane Stone blocks tall** (M-1 and M-2). The lower one becomes the pillar
block (with a facing); the upper one disappears. The pedestal and the Infusion Matrix must already be placed. Variants
exist: `infusion_altar_ancient` and `infusion_altar_eldritch` (own stone, pillar, pedestal; gated `infusion_ancient` /
`infusion_eldritch`). The user remembered this from Thaumcraft ("form the shape, click, all blocks change, matrix
animates"); the matrix's forming animation is client-side (`InfusionClientAnimator`), and our Demiurgic Matrix has none yet.

**Consequences for the vat**
1. The stock blueprint requires `INFUSION_MATRIX` at the top (`'I'`), so Salis Mundus will not convert a shape that has a
   Demiurgic Matrix on top. Two ways: (a) **swap**: build and convert with a matrix, then break the matrix and place the Demiurgic Matrix
   (works today; `validLocation` only checks the pedestal and pillars); (b) **own blueprint and dust recipe**: ship a
   `Blueprint` datapack entry (`'I'` = Demiurgic Matrix) plus a dust-trigger recipe in the addon, gated by our research entry, so
   the vat has its own conversion. Not built; the blueprint and recipe JSON formats are unread (see below).
2. Add a forming animation to the polish phase (phase 6), modelled on `InfusionClientAnimator`.
3. Phase 1 testing needs the converted altar. The hopper slot under the Demiurgic Matrix (M-1 centre) is still free; only the
   four M-1 corner cells matter and they are air after conversion.

Still unread: how to register a `Blueprint` from a datapack (registry `thaumaturge:blueprint`, codec in
`api/recipe/Blueprint`), the dust-trigger recipe JSON shape and recipe type id, and which clicked block can start the
match (`MultiblockMatcher.find` anchors on the clicked block).

## 13. Visual direction (user request, for a later revision)
- **Look:** the Demiurgic Matrix should read as a **four-dimensional cube** (a demiurgic matrix / hypercube projection): a smaller inner
  cube inside a larger outer cube, with the matching corners joined by edges. The current block is a flat 16x16 translucent
  texture on a plain cube (`models/block/demiurgic_matrix.json`, `cube_all`), which only hints at this.
  - Cheap first step: a static block model with two nested `elements` (outer shell, inner cube) plus thin elements for the
    eight connecting edges, still translucent.
  - Full version: a `BlockEntityRenderer` drawing the inner cube rotating (and optionally the outer cube counter-rotating) so
    the hypercube "turns inside out" over time.
- **Animation:** animate it **like the Infusion Matrix**. The matrix is drawn by `client/render/blockentity/
  InfusionMatrixRenderer` (maths in `InfusionMatrixRenderMath`, registered in `TTBlockEntityRenderers`). It has a wake-up
  ramp: `InfusionClientAnimator.startUp / startUpAt` (package-private, so the addon cannot call it; copy the idea) driven by
  the synced `active` flag and an `activeSince` game time. The Demiurgic Matrix needs the same: store and sync `activeSince`
  alongside `Active` in `BlockEntityDemiurgicMatrix`, and register an addon renderer on the client mod bus
  (`EntityRenderersEvent.RegisterRenderers`). Dormant = still and dim, forming = spin up, working = full speed, starved =
  slow or flicker.
- This is the planned phase 6 polish; the block entity already syncs `Active`, so only `activeSince` and the renderer are new.

## 14. Testing notes from the user
- Placing the pillars by hand (instead of converting stone with Salis Mundus) works for the forming check, as expected,
  because `validLocation` only looks at the pedestal and the four pillar blocks.

## 15. Phase 2 notes (what exists now)
- Inventory: 5 slots in `BlockEntityDemiurgicMatrix` (0 = archetype, limit 1; 1 to 4 = output). Saved under `Inventory`
  (standard `ItemStackHandler` NBT) and spilled when the block is broken (`BlockDemiurgicMatrix.onRemove`).
- Automation: `DemiurgicItemAccess` via `Capabilities.ItemHandler.BLOCK` (registered in `DemiurgicRegistry`). Bottom face = take
  output only; every other face and `null` = offer an archetype only; nothing else is ever exposed. Only a **formed** vat
  has a handler; forming or un-forming calls `invalidateCapabilities()` so hoppers notice.
- Archetype rules (`ArchetypeRules`): not empty, pristine (`getComponentsPatch().isEmpty()`), not in tag
  `thaumaturge_solver:archetype_blacklist`, and has aspects (`AspectIndexAccess.of`, treated as "no aspects" if the index is
  unbound or empty). A stack of 64 offered by a hopper gets exactly 1 accepted.
- Player interaction (interim until the phase 4 GUI): right-click holding an item = set it as the archetype (consumes
  one, except in creative); right-click empty hand = status line; sneak + empty hand = take the archetype and any outputs.
  Sneak to place blocks against a formed vat. Wands and casters are passed through to their own handling.
- Phase 1 fix folded in: plain right-click now returns PASS for a caster in the main hand, because returning SUCCESS from
  `useWithoutItem` would stop vanilla from running the wand's own use handling.
- Output slots refuse outside insertion on purpose; the phase 3 job loop must fill them by setting stacks directly.
- Archetype lock during a job is phase 3.

**Test plan**
1. Form the altar (wand). Empty-hand right-click: "No archetype".
2. Hold cobblestone, right-click: "Archetype set", one consumed. Right-click another item: "Remove the current archetype".
3. Try an enchanted or renamed item (not pristine) and an item with no aspects. Sneak + empty hand returns the archetype.
4. Hopper above, then beside, feeding a full stack: exactly one item enters, the slot then refuses more.
   A hopper on the bottom face must not insert, and no face may pull the archetype out.
5. Output: put items in an output slot with
   `/data merge block <x> <y> <z> {Inventory:{Items:[{Slot:1,id:"minecraft:stick",count:3}]}}` (untested format; Slot 1 to 4).
   A hopper directly under the Demiurgic Matrix should pull them; hoppers on other faces must not. Empty-hand status shows "(3 finished)".
6. Break a pillar and wait up to 5 s: hoppers stop interacting. Break the Demiurgic Matrix: contents drop.

## 16. Phase 3 notes (what exists now)
- The job loop is ported from the earlier session's transcript (`working text.txt`), with every Thaumaturge API it uses
  checked against the source: `EssentiaSources.drain`, `MatrixEnvironment.survey / cycleTime / costMult / validLocation`,
  `AspectList.reduce / entries / totalAmount`, `AspectPools.idOf`, `TTNbt.read / storeNullable`. GUI, menu and cost quote
  from that session are NOT included (phase 4).
- Behaviour: with a formed altar and a valid archetype it snapshots a `DemiurgicJob` (result, total, owed), drains one
  essentia unit per cycle from nearby jars (same `EssentiaSources` the Infusion Matrix uses), then places one plain copy in
  an output slot. The archetype is never consumed and is locked while a job runs. A full output keeps the paid copy and
  retries. (Redstone no longer pauses it; see 18c: redstone starts and stops it.) Cost = base aspects x max(0.5, altar cost multiplier) x config multiplier, minimum
  1 per aspect. Job state, status and the starved aspect are saved.
- Config (`thaumaturge_solver-common.toml`): `demiurgicMatrix.enabled`, `demiurgicMatrix.costMultiplier`.
- Test: set an archetype with a cheap aspect item (e.g. cobblestone), put essentia jars with the right aspects within range
  (as for infusion). Empty-hand right-click shows "Duplicating: N%" then "(1 finished)". Remove a jar: it should show
  "starved of <aspect> essentia". Fill the outputs: "Output is full" and the copy is kept. Power it with redstone: paused.
  A hopper under the Matrix should collect copies. Break it mid-job: the contents drop, the paid essentia is lost.
- Known limits: no cost quote or progress display until the GUI; breaking the block mid-job loses what was paid.

## 17. Phase 4 notes (what exists now)
- Plain right-click on a formed Matrix opens the GUI (`DemiurgicMatrixMenu`, screen `client/DemiurgicMatrixScreen`, menu type
  registered in `DemiurgicRegistry`, screen in `ClientSetup.onRegisterScreens`). Right-click with an item still sets the
  archetype as a shortcut; sneak + empty hand still empties it. Dormant: shows "dormant".
- Slots: archetype (rules-checked, frozen while a job runs), four take-only output slots, player inventory. Shift-click moves
  between them. No texture: the panel, slots and progress bar are drawn in code (`renderBg`), so art can come later.
- Shows: status line (idle, duplicating N%, starved of X, output full, paused), progress bar, and the essentia price per copy
  (before a job: "xN"; during a job: "paid/total"). The price comes from a synced `quote` kept current on the server
  (`refreshQuote`), saved under `Quote`, so the client never needs the altar survey.
- Test: form the altar, right-click: GUI opens. Drop an item in the archetype slot: its price appears. Start copying and
  watch the bar. The archetype slot should refuse changes while a copy is in progress. Take outputs by clicking or shift-click.
  Close the GUI by walking away or breaking the block (menu closes via `stillValid`).
- Not built: slot/pedestal art, aspect icons in the price list (text only), the research gate and recipe (phase 5), the 4D
  cube model and animated renderer (phase 6).

## 18. Instability and flawed copies (user idea, built after phase 4)
Mirrors the Infusion Matrix (`BlockEntityInfusionMatrix.craftCycle`), with every API checked against the source:
- State: `stability`, saved as `Stability`, range -100 to `BlockEntityInfusionMatrix.STABILITY_CAP` (25). It starts at 0 and
  recovers while idle (`replenishStability`, same cadence and `env.stabilityReplenish()` as infusion).
- While a copy runs, each work cycle (`stabilityCycle`): stability falls by a random share of the copy's instability,
  `(1 + total essentia / 50) x config instability`, divided by the same 5/6/7/8 stability modifier infusion uses; it then
  recovers by the altar's replenish rate. Below zero, each cycle risks an event with the infusion odds (`rand(1500) <=
  |stability|`). Big copies and poor altars (few or mismatched stabilisers) are the risky ones.
- An event calls `InstabilityEvents.trigger(level, pos, env.pedestals(), stability)`: Thaumaturge's own outcomes (warp,
  flux and so on, plus its research hint), then stability gets the same +5 to +10 bump infusion applies.
- **Flawed copy:** the first event in a job (when `flawedOutputs` is on) replaces the job's result with `FlawedOutput.roll`:
  a random item, different from the original, taken from one of the **three smallest item tags** the original belongs to
  (small tags are the most alike), skipping air and the `archetype_blacklist` tag. If the original has no tag with two or
  more items, the copy **collapses**: the essentia is spent and nothing comes out. The job keeps the flawed result through
  reloads (`DemiurgicJob.flawed`, result now saved with `ItemStack.OPTIONAL_CODEC`). The GUI status shows "(flawed)".
- Config: `demiurgicMatrix.instability` (default 1.0; 0 disables the whole system) and `demiurgicMatrix.flawedOutputs`
  (default true; off keeps the normal copy and only fires the effects).
- Tuning is a guess: a 100-essentia copy is instability 3, so on a weak altar it should fail sometimes and on a well
  stabilised one rarely. Raise or lower `instability` after testing. The 50 divisor is a constant in the block entity.
- Test: run a large item on a bare altar and a small one on a good altar; watch for warp or flux events and the
  "(flawed)" status. Check a flawed result is a relative of the original (e.g. a sapling becomes another sapling), and that
  an item with no shared tag collapses. Try `instability = 0` and `flawedOutputs = false`.
- Not done: showing stability in the GUI, stabilisation tips, and per-aspect risk (a possible later tie-in with warp).

## 18b. Instability fix and gentler events (after a playtest report)
**Bug found:** a valid archetype started a copy the moment the altar was formed, and `stabilityCycle` ran every work
cycle while `job != null`, including while the job was STARVED (no essentia) or OUTPUT_FULL. So a matrix with just a
plank in it, no essentia anywhere, wore its stability down to the floor and rolled instability events forever, hitting
players within 10 blocks (Thaumaturge's `InstabilityContext.EVENT_RANGE`).
**Fixes (all in `BlockEntityDemiurgicMatrix`):**
- `drainOne` now returns whether it moved essentia, and `stabilityCycle` only runs on a cycle where it did. No essentia,
  no wear, no events.
- `replenishStability` now also recovers while a job is waiting (status not WORKING), not only when fully idle.
- Events go through `fireInstability`, controlled by config `demiurgicMatrix.eventMode`:
  `WARP_ONLY` (default: our own `WarpEffect`, 1 permanent with chance `permanentWarpChance`=0.1, else 2 to 5 temporary,
  to one random nearby player; no damage), `NON_LETHAL` (Thaumaturge's weighted outcomes, rerolled up to 8 times to skip
  `ZapEffect`, `HarmEffect`, `ExplodeEffect` and eject-with-EXPLODE), `FULL` (unchanged `InstabilityEvents.trigger`).
- `eventCooldownSeconds` (default 300): at most one side effect per matrix per 5 minutes. The copy is still flawed when
  an event is rolled; only the effect on bystanders is throttled. Cooldown is not saved across reloads.
- Default `instability` lowered from 1.0 to 0.5.
Side effect: outside FULL mode the "instability" research discovery that `InstabilityEvents` grants is not given.
**Not compiled or run** (no Thaumaturge jar in the authoring sandbox). Test: unfed matrix with a plank for several
minutes (no events, status STARVED); a fed copy of a big item on a bare altar (flawed copy, one warp at most per 5
minutes, stat via Thaumaturge's warp display); `eventMode=FULL` still behaves like infusion.

## 18c. Redstone control (GUI button; the wand only forms the altar)
The wand start/stop toggle was dropped: it was an emergency pause, and redstone automates that. A **Redstone** button in
the Matrix screen cycles the usual tech-mod modes (Mekanism and similar use Ignored/Disabled, High, Low; some add Pulse):
- **Ignored** (default): redstone has no effect; it works whenever it holds an archetype.
- **High**: works only while a signal is present. **Low**: works only while no signal is present.
- **Pulse**: each rising signal makes exactly one copy; a held signal does not repeat it.
Manual off: set High with no signal (or Low with a signal). Wand right-click now only forms the altar (on a formed one it
just says so).
- State: saved `RedstoneMode` (ordinal, `RedstoneMode.java`), `Running` (the effective switch, recomputed every tick by
  `applyRedstone`) and `Powered` (last seen signal, so a reload is not a rising edge). Mode changes apply immediately;
  entering Pulse disarms.
- A held-off matrix shows status "Waiting for a redstone signal / Held off by a redstone signal / Waiting for a redstone
  pulse", keeps any unfinished copy, keeps its price quote, and recovers stability.
- Archetype lock applies only while running with a copy in progress; swapping the archetype of a held-off matrix
  abandons its unfinished copy (paid essentia is lost), so it can never be stuck.
- The `repeat` config from the earlier draft was removed; Pulse mode covers one-copy-per-signal.
- Button: vanilla menu-button packet (`handleInventoryButtonClick` -> `DemiurgicMatrixMenu.clickMenuButton`, id 0), label
  and tooltip refreshed when the synced mode changes. Placed at (104, 86) in the 176x214 screen, caption above it.
- Existing saved matrices load as Ignored, so they run as before.
- Not compiled or run. Test: cycle all four modes with a lever; Pulse with a clock gives one copy per rising edge; Low
  with the signal on holds it off mid-copy and it resumes when the signal drops; swap the archetype while held off; reload
  with the signal held (no restart in Pulse); the button label updates and the tooltip matches.

## 19. Phase 5: research gate and recipe, gated behind the Infusion Matrix (what exists now)
Two data files and some lang, no Java:
- **Research entry** `data/thaumaturge_solver/thaumaturge/research_entry/demiurgic_matrix.json`: category
  `thaumaturge:infusion`, parent `thaumaturge:infusion@2` (the final stage of the infusion entry, so the player must have
  finished it), grid position column 2, row 4 (checked free among the 19 entries in that category). Stage 0 needs the player
  to **obtain an Infusion Matrix** (`thaumaturge:infusion_matrix`) plus one observation and one theory knowledge in the
  infusion category. Stage 1 unlocks the recipe. Note aspects praecantatio, fabrico and ordo 4 each; complexity 2.
- **Recipe** `data/thaumaturge_solver/recipe/arcane_workbench/demiurgic_matrix.json`, type
  `thaumaturge:arcane_workbench_shaped`: `ADA / DMD / ADA` with A = amethyst shard, D = diamond, **M = Infusion Matrix**,
  300 vis and 4 of each primal crystal. `research` gate = our entry at stage 1 (`ResearchManager` uses `hasReachedStage`,
  so stage 1 or later passes).
- So the Demiurgic Matrix is gated three ways behind infusion: the parent research, an Infusion Matrix to start the entry,
  and an Infusion Matrix consumed in the craft. Its altar is the infusion altar.
- Lang: `research.thaumaturge_solver.demiurgic_matrix.title / stage_0 / stage_1` (lore text, edit freely).
- **Guesses to tune:** the vis cost (300) and crystal counts (4 each) are mine; the Infusion Matrix itself costs 150 vis and
  one of each primal. The A and D ingredients are a thematic choice. `meta` flags such as `hidden` are not set because their
  exact meaning was not checked. Whether `obtain` consumes the item or only checks for it was not checked.
- Verified: recipe codec fields (`vis`, `research`, `crystals`, `key`, `pattern`, `result`), serializer id
  `arcane_workbench_shaped`, `ResearchGate` JSON shape, research entry fields, aspect ids (`thaumaturge:aer` and so on).
- Test: on a fresh survival world, complete the infusion research; the new entry should appear near the infusion entry.
  Do stage 0, then the recipe appears in the arcane workbench; without the research it must stay locked. Craft it with an
  Infusion Matrix in the centre, place it on an infusion altar, form it with a wand. If the entry does not appear, check the
  log for a research registry error naming `demiurgic_matrix`; the likeliest causes are the `@2` parent syntax or a flag.
- Not done: a JEI note, and a config to turn the gate off for creative packs (use `/give` for now).

## 20. Phase 6: look and animation (what exists now)
The glass block model is unchanged; a block entity renderer (`client/DemiurgicMatrixRenderer`, registered in
`ClientSetup.onRegisterRenderers`) draws inside it:
- **Wireframe tesseract:** an outer cube (half-size 0.43) and an inner cube (0.19) drawn as lines (`RenderType.lines()`), with
  the eight matching corners joined, which is the standard flat picture of a hypercube. The inner cube turns about three axes;
  the outer cube counter-turns slowly. All geometry is computed per frame (`Vector3f` corners rotated by a `Quaternionf`).
- **Floating archetype:** the held item hovers and turns at the centre while the altar is formed (`ItemRenderer.renderStatic`).
- **Animation like the Infusion Matrix:** client-only state in the block entity (`spin`, `spinSpeed`, `wake`), driven by a
  new client ticker (`BlockDemiurgicMatrix.getTicker` now returns one on the client). `wake` eases from 0 to 1 over a few
  seconds after forming (about 2 percent per tick) and falls faster when dormant; the spin speed eases toward 9 degrees per
  tick while copying, 2 idle, 1.5 starved, 0.5 when paused or output full. Brightness follows `wake`, and flickers when
  starved of essentia. Everything it reads (`active`, `status`, archetype) was already synced.
- Not copied exactly: the Infusion Matrix uses a package-private `InfusionClientAnimator` (`startUp / startUpAt`) that the
  addon cannot call, so the ramp is an exponential ease instead of its curve. Easy to tune: the constants in `animate()`.
- Test: form the altar and watch it wake up over a couple of seconds; put an archetype in (it should float and turn); start a
  copy (spin speeds up); remove a jar (flicker); break a pillar (it should wind down and go dim). Look at it from all angles
  and through the glass; check the lines are not clipped by the block edge and not too bright in daylight.
- Not built: particles and extra sounds (only the forming chime and finish chime exist), a goggles readout (`IGogglesReadout`),
  and replacing the flat glass texture with a custom one. If the lines render too thin or too faint, thicker lines need a
  custom render type rather than `lines()`.

## 21. Changes made in the repo since the phase notes (read from the user's repo; the user made these in other sessions)
These replace or extend behaviour described in earlier sections.
- **Redstone modes** (`matrix/RedstoneMode`, GUI button): `IGNORED` (default), `HIGH` (only while powered), `LOW` (only while
  unpowered), `PULSE` (each rising edge makes exactly one copy). The mode, `Running` and `Powered` are saved. The GUI button
  sends menu button id `BUTTON_REDSTONE` (0) through the vanilla menu-button packet (`clickMenuButton`). This replaces the
  old plain "powered = paused" rule: the status is now `STOPPED` (was `PAUSED`) with a wait-for-high/low/pulse message, an
  unfinished copy is kept and resumes, and swapping the archetype of a stopped Matrix abandons its unfinished copy (paid
  essentia is lost). `isLocked()` is now "job != null && running".
- **Instability tuning** (section 18 still describes the base mechanic): default `instability` is now **0.5** (was 1.0).
  Stability now wears **only on a work cycle that actually moved essentia** (`drainOne` returns whether it did), so a starved
  or empty altar never destabilises, and idle recovery also runs while a job is stopped or starved.
- **Event mode and cooldown** (`CommonConfig.EventMode`): `eventMode` is `WARP_ONLY` (default: adds 2 to 5 temporary warp,
  or 1 permanent with `permanentWarpChance`, default 0.1, to a nearby player; no damage), `NON_LETHAL` (Thaumaturge's own
  outcomes except zaps, harm and explosions, rerolled up to eight times) or `FULL` (exactly Thaumaturge's infusion events,
  which can hurt or kill). `eventCooldownSeconds` (default 300, 0 = none, held in memory so a reload resets it) limits how
  often an event can fire; a flawed copy is still made either way. This fixed the random damage near the Matrix.
- Forming: a wand used on an already formed Matrix now says so (`wand_formed`) instead of doing nothing.

## 22. Stability readout, Jade goggles tooltip, price-list layout (written, not yet built)
- **`matrix/StabilityTier`:** a readable name and colour for the stability number: Stable above 12.5 (half the cap), Steady
  from 0, Strained down to -25, Unstable down to -60, Critical below. The first three cut-offs match the stability modifier.
- **GUI:** the menu now carries the stability to the client with a `DataSlot` (stability x 10, refreshed in `broadcastChanges`),
  read with `menu.stability()`. The screen shows "Stability: <tier>" under the status line; hovering it shows the exact value
  and a two-line hint. The redstone button moved to sit under the progress bar and the panel is taller (238) to make room.
- **Price list:** now two columns of small text, six rows (12 entries). If there are more than 12, the last cell says "+N more"
  with N at least 2, so a single leftover is never hidden. Long status text is shrunk to fit instead of running off the panel.
- **Other "more" text:** the aspect-hover combo list (`AspectHints`) now shows up to 8 entries before cutting (it used to cut at
  6 and say "and 1 more"), and the wording is "+N more". A phrase like "and 1 additional" that is not in this addon comes from
  another mod's tooltip and is not changed here.
- **Jade (optional):** `compat/jade/` has `DemiurgicJadePlugin` (found by Jade itself, so it only loads when Jade is installed),
  `DemiurgicDataProvider` (sends stability to the client on demand) and `DemiurgicComponentProvider` (status, archetype and
  stability; the number too while sneaking). It only shows for a player wearing goggles or other revealing gear
  (`GogglesAccess.wearsRevealingGear`), the same rule as Thaumaturge's own readouts. Registered against `Block.class` like
  Thaumaturge's plugin, with the provider filtering by block entity. Build: `build.gradle` adds `compileOnly` and `runtimeOnly`
  `maven.modrinth:jade:${jade_version}` and `gradle.properties` adds `jade_version=15.10.5+neoforge`, the version Thaumaturge's
  own build uses. Jade is not a hard dependency, but it is now on the dev runtime classpath.
- **Not verified here:** the Jade API itself (only its use in Thaumaturge's own providers was read), so the build is the first check.
- **Test:** open the GUI on a Matrix, check the stability line and its tooltip, and that a many-aspect item shows all its
  entries in two columns. Wear goggles and look at a Matrix with Jade installed: status, archetype and stability appear; take
  the goggles off and they do not. Sneak to see the number. Run a heavy copy on a weak altar and watch the tier fall.
