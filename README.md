> Status, known limits and next ideas are in PROGRESS.md. Build fixes are in BUILD-NOTES.md.

# Thaumaturge Research Assistant (addon)

Client-side addon for **Thaumaturge (NeoForge 1.21.1)** that solves research notes live on the research table.
It is the standalone "Research Note Solver" HTML tool, ported into the game and wired to the real table.

## What it does
- Reads the note in the table (anchors, holes, anything you already placed) and your aspect stock.
- Draws the aspects still to place as **ghosts** on the note, with dotted links, in a cyan frame.
- A side panel lists the aspects needed with counts; buttons: **Solve**, **Other layout**, **Place all**, **Hide ghosts**.
- **Click a ghost** to write it (same packet the table's drag-and-drop sends; the server still validates everything).
- Re-solves automatically whenever the note or your stock changes, so it follows manual placements.
- Only uses aspects you have **discovered** (never spoils undiscovered ones). If you are short of an aspect it routes
  around it where possible, otherwise shows it in red with "Combine X + Y".

## Build
1. Build Thaumaturge from its source zip (`./gradlew build`) and copy the jar to `libs/thaumaturge-1.1.1.jar`
   (or change `thaumaturge_jar` in `gradle.properties`).
2. `./gradlew build` -> `build/libs/thaumaturge_solver-1.0.0.jar`. Drop it in `mods/` next to Thaumaturge.
3. `./gradlew runClient` for a dev client. `./gradlew solverCheck` runs the pure-Java solver tests.

## Config (`thaumaturge_solver-client.toml`)
`enabled`, `autoSolve`, `allowPlacing` (false = hints only, nothing is ever sent), `ghostOpacity`, `panelSide`
(AUTO/LEFT/RIGHT; use LEFT if it collides with JEI). Keys (Controls > Thaumaturge Research Assistant): `V` toggles
ghosts; "Other layout" and "Place all" are unbound by default.

## Maintenance notes
- Table geometry (sheet position, hex origin/size) is copied from Thaumaturge's private constants into
  `client/TableLayout.java`. If Thaumaturge moves the sheet, edit only that file.
- Link rules come from Thaumaturge's own `NoteRules.connects`, and every layout is re-checked with
  `NoteRules.checkCompletion` before it is shown.
- No mixins, no registries, no network payloads of its own.

## Hover hints for newcomers

- **Research table:** hovering a discovered aspect in the palette or on the note now also lists the aspects it
  combines with and what each pair makes. Results you have not discovered yet show as `???` (marked undiscovered).
- **Thaumonomicon aspect page:** hover a known aspect to see the same list. Hover a greyed-out `?` component to see
  how to discover it: the two aspects to combine on the table, or the first stepping stone if it is several steps away.
- Config: `hoverHints` turns this off; `revealUndiscoveredNames` shows real names instead of `???`.
- These read two private bits of Thaumaturge by reflection. If a Thaumaturge update changes them, the hints log one
  warning and disable themselves; nothing else is affected.

## Deconstruction Table automation

Findings from the Thaumaturge source: the table has no automation. Each break leaves one pending result aspect that
a player must click to collect (it goes to the clicker's personal pool), and the table stops until then. It has no
item handler, records no owner, and has no jar output. Jars hold essentia, a separate system from research aspects.

- **Step 1 (done):** hoppers/pipes can insert items (insert-only). Config: `hopperInput` in the common config.
  Install the addon on the server too. Alone this still stalls after each yield until someone collects.
- **Step 2 (done):** the placer is saved per world; every `pollTicks` ticks each loaded table with a finished result
  is collected into that player's pool. Needs the owner online; tables placed before install have no owner and still
  need a click. Config: `autoCollect`, `pollTicks`. A table moved by a piston loses its owner.
- **Step 3 (optional, not built):** push results into an adjacent essentia jar instead.

## Container contents tooltip

Hovering a shulker box, bundle, or backpack-style item (anything exposing an item handler) adds a "Contents hold:"
aspect row with the combined aspects of everything inside, nested containers included (3 levels, 600 stacks max).
Shown by the same shift/always rule as Thaumaturge's own aspect row. Config: `containerContentsTooltip`.

## Planned: Construction Vat

A designed-but-unbuilt feature: an Infusion Matrix altar with a Demiurgic Matrix block on top that holds a archetype item and
duplicates it using essentia from nearby jars. See `VAT-DESIGN.md`. Its assets already ship in the jar but the block is
not registered yet, so nothing appears in game.
