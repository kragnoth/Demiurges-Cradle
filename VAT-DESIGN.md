# Construction Vat ("Tesseract"): design notes and handoff

Status: **Phase 1 written, untested.** Block, item and block entity are registered (`vat/VatRegistry`, `BlockTesseract`,
`BlockEntityTesseract`); caster right-click forms the altar. Phases 2 to 6 are not built. Nothing is compiled in the
authoring sandbox, so the user builds and tests. Read this file first, then `PROGRESS.md`.

## 1. What we are building
An **Infusion Matrix altar with a Tesseract block on top instead of the Infusion Matrix block.** Same shape and same
forming as the matrix. The Tesseract holds one **template** item and, once formed, duplicates it by spending essentia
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
Positions relative to the top block M (the Tesseract):
- **M-2, centre:** a `BlockPedestal` (the central pedestal).
- **M-2, four corners (+-1, +-1):** `BlockPillar`, and all four must be the same block for the pillar-set modifier.
- **M-3, four corners:** optional matrix-upgrade blocks (modifier data map).
- **M-1:** not checked. It is empty in a normal altar, so a hopper can sit directly under the Tesseract.
- **Outer pedestals** within radius 8 (3 up, 7 down) are scanned for modifiers; the vat does not need them.
- Nothing is required above or beside M, so the Tesseract's top and four sides are free.

`MatrixEnvironment.validLocation(level, pos)` only checks the central pedestal and the four pillars; it does not look
at the block at `pos`, so it works unchanged with the Tesseract's position. `MatrixEnvironment.survey(level, pos)`
returns `cycleTime` (base 10, modified by pillar set, pedestals, upgrades), `costMult` (base 1.0, same sources),
`stabilityReplenish`, `pedestals`, `problemBlocks`. Both are public statics in the `content` package (not `api`), so
they can change in a Thaumaturge update.

**Forming** (verified, `BlockEntityInfusionMatrix.onRightClick`): `IInteractWithCaster.onCasterRightClick` (a wand or
caster right-click) sets `active=true` when `validLocation` passes. The server revalidates every 100 ticks idle and
every 20 while busy and clears `active` if the altar breaks. The matrix block itself is invisible
(`RenderShape.INVISIBLE`) and drawn by a renderer; the Tesseract will be a visible translucent block.

## 4. Design

### 4.1 Block and forming
- New block `thaumaturge_solver:tesseract` extending `BaseEntityBlock` (visible, translucent; like glass it should hide
  faces between identical blocks). Block entity implements `IInteractWithCaster`.
- Caster right-click: if not active and `validLocation`, set `active`, play a sound, sync (copy the matrix).
  If not valid, show action-bar `message.thaumaturge_solver.vat.structure`.
- Plain right-click: if active, open the GUI (`useWithoutItem`); if dormant, show `vat.not_formed`.
- Periodic revalidation as above.

### 4.2 Inventory and sided access (standard `Capabilities.ItemHandler.BLOCK`)
One `ItemStackHandler`: slot 0 = **template** (limit 1), slots 1..N = **output** (N=4 recommended).

| Side queried | insert | extract |
|---|---|---|
| UP | template slot only | none |
| NORTH/SOUTH/EAST/WEST | template slot only | none |
| DOWN | none | output slots only |
| null | insert-only like a side; never unrestricted | none |

Verified hopper semantics (`VanillaInventoryCodeHooks`): a hopper pushing into a block queries side = opposite of the
hopper's facing, so a hopper above pushes with `UP`; a hopper pulling from the block above it queries `DOWN`. With the
altar this works physically: hoppers or pipes on top and sides insert, and a hopper at M-1 (directly under the
Tesseract) pulls output. The addon already has the wrapper pattern (`DeconAutomation.InsertOnly`).
Template slot rules (`isItemValid`): slot empty, count 1, `AspectIndexAccess.of(stack)` not empty, stack **pristine**
(`getComponentsPatch().isEmpty()`), item not in tag `thaumaturge_solver:vat_blacklist`. A hopper offering 64 gets 1
accepted. Automation cannot swap the template; only the player can (GUI slot), and the slot is locked while a job runs
so drained essentia is not wasted.

### 4.3 Job loop (copied from the matrix)
- **Cost:** `AspectIndexAccess.of(template)`, each amount times `max(0.5, env.costMult()) * config costMultiplier`,
  cast to int, zero entries dropped (this is exactly the matrix's `scaledCost`; its 0.5 floor is a private constant,
  so copy the value). So pillar sets and upgrades make the vat cheaper the same way they do infusion.
- **Speed:** one unit per `max(1, env.cycleTime()/2)` ticks, as the matrix does. So the same upgrades speed it up.
- Each cycle: for the first aspect still owed, `essentiaSources.drain(level, aspect, extend)`; on success reduce the
  owed list by 1 (`AspectList.reduce`). Snapshot cost and owed into a saved job (codecs: `AspectList.CODEC`,
  `ItemStack.CODEC`, as in `InfusionCraftJob`) so a reload mid-job changes nothing.
- When owed is empty: insert `new ItemStack(template.getItem())` into the first output slot with room (default
  components, count 1); if none has room, wait. Then start the next job (unlimited copies from one template).
  Redstone power pauses (recommended).
- **Starvation:** `EssentiaSources.drain` returns false then waits 200 ticks before polling again
  (`RETRY_DELAY_TICKS`). Show "starved of X"; call `invalidate()` when the player interacts to retry at once. Unlike
  the matrix there is no stability penalty in v1.
- **Stability/instability** (`InstabilityEvents`, `env.problemBlocks()`): deliberately ignored in v1; the vat just
  uses cost and speed. A later option is to let an unstable altar waste essentia or fail jobs.
- No owner or player binding: works offline and with automation. The decon table needs an owner; this does not.

### 4.4 Essentia sourcing
`new EssentiaSources(worldPosition)` (public constructor, default range 12; sorts candidates by `getSourcePriority()`
then distance; any block exposing `AspectCapabilities.CONTAINER` as an `IAspectSource`, including jars, which hold
250 each). Optional `.drainEffectTarget(Vec3)`; default target is the centre of `owner.below()`, so streams flow
toward the gap under the Tesseract. It is in `content`, so a ~60 line fallback is scanning for
`AspectCapabilities.CONTAINER` and calling `drain(aspect, 1)`.

### 4.5 Gating
1. Possession: the template must be a real, pristine item the player held.
2. Crafting: gate the Tesseract's own recipe behind a new research entry. Verified: entries are datapack JSON at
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
- **Stalls.** Template slot full: a hopper holds its stack. Output full: job waits. Nothing is voided.
- **Chunk edges.** Jars in unloaded chunks are skipped; jobs pause.
- **Two vats sharing pedestals/pillars.** Not possible for the same M; separate altars are independent. A Tesseract and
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
2. Template slot: removable only by the player, locked during a job (recommended).
3. Redstone: powered = paused (recommended).
4. `costMultiplier` default 1.0 (stacks with the altar's `costMult`).
5. Research entry placement (parent `thaumaturge:infusion`) and the gated recipe (format unread).
6. Blacklist contents (tag exists, empty) and component allow-list beyond "pristine only".
7. Whether to use stability/instability later.
8. Tesseract hitbox: full block or inset like the matrix (0.8 to 15.2).

## 8. Alternative (not chosen)
A portable "template item" holding a stack in a data component (bundle-style hooks `Item.overrideStackedOnOther` /
`overrideOtherStackedOnMe`). The vat's template slot could later accept either.

## 9. Files added (addon, under `src/main/resources`)
- `assets/thaumaturge_solver/textures/block/tesseract.png` (16x16 translucent glass, inner and outer cube joined at the
  corners), `models/block/tesseract.json` (cube_all, translucent), `models/item/tesseract.json`,
  `blockstates/tesseract.json`.
- `data/thaumaturge_solver/loot_table/blocks/tesseract.json`; `data/.../tags/item/vat_blacklist.json` (empty).
- `lang/en_us.json`: block name and vat messages.
These reference an unregistered block; they do nothing until phase 1.

## 10. Phases
1. **[written, untested]** Register block, item, block entity (extends `AbstractSyncedBlockEntity`). Caster right-click forms the altar via
   `validLocation`; action-bar feedback. Build and look at it on top of an altar.
2. Sided `ItemStackHandler`, capability provider and template rules. Test hoppers on every face and at M-1.
3. Job loop with `EssentiaSources`, `survey` cost and speed, NBT save/load.
4. Menu and screen (template slot, output slots, cost and progress, "starved of X").
5. Research entry, gated recipe, config, JEI note, README/PROGRESS updates.
6. Polish: floating template renderer, particles, sounds, goggles readout (`IGogglesReadout`).

## 11. Phase 1 notes (what exists now)
- `/give @s thaumaturge_solver:tesseract` or the Thaumaturge creative tab; no crafting recipe yet (phase 5).
- Wand/caster right-click on the Tesseract: forms the altar if `MatrixEnvironment.validLocation` passes (action bar
  `vat.formed`), else shows `vat.structure`. Plain right-click shows `vat.formed` / `vat.not_formed` (placeholder for the
  phase 4 GUI). Idle revalidation every 100 ticks clears `active` if the altar breaks. `Active` is saved and synced.
- Test: build an infusion altar (pedestal at M-2, four matching pillars at the corners), put the Tesseract at M, use a
  wand on it. Break a pillar and wait up to 5 s: right-click should now say dormant. Check it is translucent, that two
  adjacent Tesseracts hide the face between them, and that it drops itself.
- Not done yet: sided inventory, jobs, GUI, recipe, research gate, renderer, sounds beyond the forming sound.
