# Thaumaturge Research Assistant addon: progress and handoff

Target: NeoForge 1.21.1, Thaumaturge `thaumaturge-1.21.1-NeoForge-1.1.1.jar` (in `libs/`). Build: `./gradlew build`.
Read `BUILD-NOTES.md` first if the build breaks. Package: `com.example.thaumaturgesolver`.

## Working (tested in game by the user)
| Feature | Side | Where | Config |
|---|---|---|---|
| Research table solver overlay (ghost aspects, panel, Place all) | client | `client/Overlay`, `SolverState`, `solver/*` | client config |
| Hover hints: "combines with" on table palette/note; aspect-page tooltips incl. how to discover `?` aspects | client | `client/AspectHints`, `TooltipHints`, `AspectPageHints`, `Recipes` | `hoverHints`, `revealUndiscoveredNames` |
| Deconstruction Table accepts hoppers/pipes (insert-only) | server | `decon/DeconAutomation` | `hopperInput` |
| Deconstruction Table auto-collects results to the placer's pool | server | `decon/DeconAutomation`, `DeconOwners` (SavedData) | `autoCollect`, `pollTicks` |
| Container contents tooltip (shulker, bundle, backpack item handlers) | client | `client/ContainerTooltip` | `containerContentsTooltip` |

The addon is no longer client-only: install it on the server too (decon automation). Common config:
`thaumaturge_solver-common.toml`; client config holds the rest.

## Known limits
- Auto-collect needs the owner online, and tables placed before install (or moved by pistons) have no owner.
- Hover hints read private Thaumaturge internals by reflection (`DeferredTooltip.lines`, `EntryDetailScreen.showingAspects`
  / `aspectsPage`) and mirror private layout constants of the aspect page. A Thaumaturge update can break these; they log
  one warning and disable themselves. Re-check after updating Thaumaturge.
- The table-tooltip hook assumes the table sets its tooltip during `renderBg`, before the container Foreground event.
- Backpack tooltip support depends on each backpack mod exposing `Capabilities.ItemHandler.ITEM` on the client.

## Facts learned from the Thaumaturge source (paths under `com/leclowndu93150/thaumaturge/`)
- Deconstruction Table: `content/research/decon/BlockEntityDeconstructionTable`. 40-tick break, ~1-in-80 per primal point
  yields one pending `resultAspect`; table stalls until `collect(ServerPlayer)` (public) grants it to the player's pool.
  It had no item handler and no owner. Jars hold essentia (`api/essentia`), a separate system from research aspects.
- Scanning: `api/research/scan/ScanningManager` scans stacks inside targets via package-private `ScanInventories`
  (item handler or Container, one level). NeoForge registers a player item handler (`PlayerInvWrapper`).
- Extension points seen but not used yet: `api/aspect/RegisterAspectContributorsEvent`, `IAspectRecipeContributor`,
  `AspectIndexAccess.index()`, `AspectChipsTooltip`.
- Spells are trees of parts (delivery / effect / modifier / flow); registry keys in `api/spell/TTSpellParts`. Not studied
  in depth: costs and behaviour are unverified.

## Ideas, not started (user prefers one step at a time, easiest first)
1. **Combine panel** for the solver: one-click "discover this anchor" / "make the aspect you're short of" using
   `ServerboundTableCombinePayload(pos, first, second, bonusFirst, bonusSecond)`. Design notes: the server combines one of each
   input, from the player's pool or the table's bonus aspects, chosen per input. `Recipes` already has the chain-walking helpers.
2. **Deconstruction Table, Step 3 (optional):** push results into an adjacent essentia jar via
   `EssentiaCapabilities.STORAGE` (`IEssentiaStorage.insert`). Changes what the table produces, so confirm with the user.
3. **Deep player scan:** a read-only player item-handler view that flattens nested backpacks and Curios. Risk: NeoForge
   registers its own player handler first, so ours may need highest listener priority. Unverified.
4. **In-game config screen** (NeoForge 1.21 mod-list config UI).
5. **Auto-aspects for modded items** (conditional datapack JSON or recipe-derived aspects). Start by reading
   `content/aspect/AspectIndexBuilder` and `RegisterAspectContributorsEvent`.
6. Focal Manipulator (spell editor) helpers, golem presets, taint presets: brainstorm only, nothing verified.
7. **Demiurgic Matrix (the construction vat)** (built, compiled and play-tested by the user): an infusion altar with a Demiurgic
   Matrix block on top in place of the Infusion Matrix. It holds an archetype item and duplicates it for essentia drained from
   nearby jars, reusing the matrix's structure check, forming, cost and speed. Has a GUI, hopper access (insert on every side but
   the bottom, take output from the bottom), redstone modes, infusion-style instability with flawed copies, a research entry and
   an Infusion-Matrix-gated recipe, and an animated wireframe-tesseract renderer. Full design, per-phase notes and the changes
   made since are in `DEMIURGIC-MATRIX-DESIGN.md` (sections 16 to 22). Written but not yet built or tested: the GUI stability
   readout, the Jade goggles tooltip and the price-list layout fix (section 22).
   `archetype_blacklist` is deliberately left empty: nothing with aspects is progression-critical.

## Working notes
- No Gradle build was possible in the authoring sandbox (maven not reachable); every build/compile error came from the user's
  machine. Verify new APIs against the uploaded sources (Thaumaturge, NeoForge, decompiled Minecraft) before using them.

## Facts learned for the vat (see VAT-DESIGN.md for detail)
- Altar (`MatrixEnvironment`): central `BlockPedestal` at M-2, four same-type `BlockPillar` at (+-1,-2,+-1), optional
  upgrades at (+-1,-3,+-1). `validLocation(level,pos)` ignores the block at `pos`, so it works for the Demiurgic Matrix.
  M-1 is unchecked, so a hopper can sit under the top block.
- Forming = caster right-click sets `active` if valid; revalidated every 100 (idle) / 20 (busy) ticks.
- `survey` gives `cycleTime` (base 10), `costMult` (base 1.0) and stability from pillars, pedestals and upgrades; the
  matrix drains one unit per `max(1,cycleTime/2)` ticks via `EssentiaSources` (range 12; retries only every 200 ticks
  after a failure) and keeps a saved `InfusionCraftJob`.
- `AspectIndexAccess.of(stack)` gives any item's aspects; base values are small (stick 1, cobblestone 6, iron ingot 15
  via tag). Jars hold 250.
- Decon yields at most one pool aspect with probability totalPrimals/80, so it cannot feed a dupe loop.
- Hoppers: pushing from above queries side UP; pulling from the block above a hopper queries side DOWN.
- Research entries are datapack JSON (`data/<ns>/thaumaturge/research_entry/*.json`); the infusion tree category is
  `thaumaturge:infusion`. Recipe JSON format not yet read.
- **Altar conversion (verified, see VAT-DESIGN.md section 12):** the infusion altar is built from Arcane Stone columns two
  blocks tall at the four corners, an Arcane Pedestal in the centre two below the top, and an Infusion Matrix on top. A
  Salis Mundus right-click converts it (lower stone becomes a Pillar, upper stone becomes air). The stock blueprint wants a
  matrix on top, so a Demiurgic Matrix altar is built with a matrix then swapped, unless the addon adds its own blueprint and
  dust recipe.
- **Vat visuals (user request, see VAT-DESIGN.md section 13):** make the Demiurgic Matrix look like a 4D cube (inner cube inside an
  outer cube, corners joined) and animate it like the Infusion Matrix (wake-up ramp, then spinning). Needs `activeSince`
  synced and a block entity renderer.
- **Matrix instability (built after phase 4, see DEMIURGIC-MATRIX-DESIGN.md section 18):** infusion-style stability; an
  unstable altar fires Thaumaturge's instability events and flaws the copy into a random item from one of the original's
  smallest item tags (or nothing). Config `instability` and `flawedOutputs`. Phase 5 (research entry and Infusion-Matrix-gated recipe, DEMIURGIC-MATRIX-DESIGN.md section 19) is written but untested.
- **Vat visuals done (DEMIURGIC-MATRIX-DESIGN.md section 20):** wireframe 4D cube, floating archetype, matrix-style wake-up. Still open: particles, extra sounds, a custom glass texture, aspect icons in the price list. (The goggles readout is now a Jade tooltip, section 22.)

## Instability fix (latest)
- Unfed matrix with an item in it was wearing stability and firing events (zaps, warp) at nearby players. Fixed: wear only
  on cycles that move essentia. Events now default to `WARP_ONLY` with a 300 s cooldown; see DEMIURGIC-MATRIX-DESIGN.md 18b.
  New config: `eventMode`, `eventCooldownSeconds`, `permanentWarpChance`; `instability` default now 0.5. Not compiled yet.

## Redstone control (latest)
- Wand start/stop removed (wand only forms). A GUI Redstone button cycles Ignored/High/Low/Pulse. `repeat` config removed.
  See DEMIURGIC-MATRIX-DESIGN.md 18c. Existing matrices load as Ignored. Not compiled yet.
- **Redstone modes, event-mode safety setting, stability readout, Jade goggles tooltip, price-list layout fix:** see DEMIURGIC-MATRIX-DESIGN.md sections 21 and 22.
