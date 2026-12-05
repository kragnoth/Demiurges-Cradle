package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.SolverConfig;
import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.example.thaumaturgesolver.solver.HexSolver;
import com.example.thaumaturgesolver.solver.NotePlanner;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.content.research.note.HexGrid;
import com.leclowndu93150.thaumaturge.content.research.note.NoteRules;
import com.leclowndu93150.thaumaturge.content.research.note.ResearchNoteData;
import com.leclowndu93150.thaumaturge.content.research.table.MenuResearchTable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Predicate;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Client-side session for the research table: watches the note, runs the solver off-thread, and holds the
 * current {@link Suggestion}. Everything here is touched only from the client thread except the worker lambda,
 * which only reads immutable snapshots and publishes through a volatile field.
 */
final class SolverState {
    private static final Logger LOGGER = LoggerFactory.getLogger(ThaumaturgeSolverMod.MOD_ID);

    private record Done(long generation, ProblemBuilder.Built built, NotePlanner.Plan plan) {}

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(runnable -> {
        Thread t = new Thread(runnable, "thaumaturge-solver");
        t.setDaemon(true);
        return t;
    });

    static boolean overlayVisible = true;
    static Suggestion suggestion = Suggestion.of(Suggestion.Status.NO_NOTE);

    /** Ghosts clicked in the last moments: hex to the time (ms) the click was sent. Stops double-sends before the server syncs. */
    static final Map<HexGrid.Hex, Long> pending = new HashMap<>();

    private static int seed;
    private static int lastSignature;
    private static boolean solvedOnce;
    private static boolean forceNext;
    private static long generation;
    private static @Nullable ResourceLocation lastEntry;
    private static int lastIndex = -1;
    private static volatile @Nullable Done done;

    private SolverState() {}

    /** Called when the table screen is not open. */
    static void leave() {
        generation++;
        done = null;
        lastSignature = 0;
        lastEntry = null;
        lastIndex = -1;
        solvedOnce = false;
        forceNext = false;
        seed = 0;
        pending.clear();
        suggestion = Suggestion.of(Suggestion.Status.NO_NOTE);
    }

    static void requestSolve() {
        forceNext = true;
    }

    static void requestVariant() {
        seed = suggestion.variant() + 1;
        forceNext = true;
    }

    static void tick(MenuResearchTable menu, LocalPlayer player) {
        ProblemBuilder.Built built = ProblemBuilder.build(menu, player);
        if (built == null) {
            ResearchNoteData onTable = ProblemBuilder.currentNote(menu);
            Suggestion.Status target = onTable != null && onTable.complete()
                    ? Suggestion.Status.COMPLETE
                    : Suggestion.Status.NO_NOTE;
            if (lastEntry != null || suggestion.status() != target) {
                leave();
                suggestion = Suggestion.of(target);
            }
            return;
        }
        boolean newNote = !built.data().entry().equals(lastEntry) || built.data().index() != lastIndex;
        if (newNote) {
            leave();
            lastEntry = built.data().entry();
            lastIndex = built.data().index();
        }

        Done finished = done;
        if (finished != null && finished.generation() == generation) {
            done = null;
            suggestion = toSuggestion(finished.built(), finished.plan(), seed, player);
            pending.clear();
        }

        boolean changed = built.signature() != lastSignature;
        boolean auto = SolverConfig.AUTO_SOLVE.get();
        if (!(forceNext || (changed && (auto || solvedOnce)))) {
            if (!solvedOnce && suggestion.status() == Suggestion.Status.NO_NOTE) {
                suggestion = Suggestion.of(Suggestion.Status.MANUAL);
            }
            return;
        }
        forceNext = false;
        lastSignature = built.signature();
        solvedOnce = true;

        if (built.anchorUnknown()) {
            generation++;
            suggestion = Suggestion.of(Suggestion.Status.ANCHOR_UNKNOWN);
            return;
        }
        if (suggestion.status() == Suggestion.Status.NO_NOTE || suggestion.status() == Suggestion.Status.MANUAL) {
            suggestion = Suggestion.of(Suggestion.Status.PLANNING);
        }
        submit(built);
    }

    private static void submit(ProblemBuilder.Built built) {
        final long mine = ++generation;
        final int requestedSeed = seed;
        WORKER.submit(() -> {
            NotePlanner.Plan plan;
            try {
                plan = NotePlanner.plan(built.layout(), built.usable(), built.available(), requestedSeed);
            } catch (Throwable t) {
                LOGGER.error("Research solver failed", t);
                plan = new NotePlanner.Plan(HexSolver.Status.CONFLICT, Map.of(), Map.of(), 0);
            }
            done = new Done(mine, built, plan);
        });
    }

    private static Suggestion toSuggestion(
            ProblemBuilder.Built b, NotePlanner.Plan plan, int requestedSeed, LocalPlayer player) {
        switch (plan.status()) {
            case NO_PATH:
                return Suggestion.of(Suggestion.Status.NO_PATH);
            case TOO_MANY_ANCHORS:
                return Suggestion.of(Suggestion.Status.TOO_MANY);
            case CONFLICT:
                return Suggestion.of(Suggestion.Status.FAILED);
            default:
                break;
        }
        Predicate<Holder<IAspect>> known = ProblemBuilder.discovered(player);

        List<Suggestion.Ghost> ghosts = new ArrayList<>();
        ResearchNoteData proposed = b.data();
        for (Map.Entry<Integer, Integer> e : plan.placements().entrySet()) {
            HexGrid.Hex hex = b.hexes().get(e.getKey());
            Holder<IAspect> aspect = b.aspects().get(e.getValue());
            ghosts.add(new Suggestion.Ghost(hex, aspect));
            proposed = proposed.withCell(hex, ResearchNoteData.TYPE_PLACED, aspect);
        }
        if (ghosts.isEmpty()) {
            return new Suggestion(Suggestion.Status.CONNECTED, List.of(), List.of(), Map.of(), Map.of(), requestedSeed);
        }
        // Final safety net: ask the game's own completion rule whether this layout would finish the note.
        if (!NoteRules.checkCompletion(proposed, known).complete()) {
            LOGGER.warn("Solver produced a layout the game would not accept; discarding it");
            return Suggestion.of(Suggestion.Status.FAILED);
        }

        Map<HexGrid.Hex, Holder<IAspect>> all = new HashMap<>();
        for (ResearchNoteData.Cell cell : b.data().cells()) {
            if (cell.active()) {
                all.put(cell.hex(), cell.aspectOrNull());
            }
        }
        Map<HexGrid.Hex, Boolean> isGhost = new HashMap<>();
        for (Suggestion.Ghost g : ghosts) {
            all.put(g.hex(), g.aspect());
            isGhost.put(g.hex(), true);
        }
        List<Suggestion.Segment> segments = new ArrayList<>();
        for (Map.Entry<HexGrid.Hex, Holder<IAspect>> e : all.entrySet()) {
            for (int dir = 0; dir < 3; dir++) {
                HexGrid.Hex other = e.getKey().neighbour(dir);
                Holder<IAspect> otherAspect = all.get(other);
                if (otherAspect == null || !(isGhost.containsKey(e.getKey()) || isGhost.containsKey(other))) {
                    continue;
                }
                if (NoteRules.connects(e.getValue(), otherAspect, known)) {
                    segments.add(new Suggestion.Segment(e.getKey(), other));
                }
            }
        }

        Map<Holder<IAspect>, Integer> needs = new LinkedHashMap<>();
        for (Suggestion.Ghost g : ghosts) {
            needs.merge(g.aspect(), 1, Integer::sum);
        }
        Map<Holder<IAspect>, Integer> shortages = new LinkedHashMap<>();
        plan.shortages().forEach((idx, over) -> shortages.put(b.aspects().get(idx), over));
        Suggestion.Status status = shortages.isEmpty() ? Suggestion.Status.READY : Suggestion.Status.SHORT;
        return new Suggestion(status, List.copyOf(ghosts), List.copyOf(segments), needs, shortages, requestedSeed);
    }
}
