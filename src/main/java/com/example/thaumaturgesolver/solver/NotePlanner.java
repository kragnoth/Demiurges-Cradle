package com.example.thaumaturgesolver.solver;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Wraps {@link HexSolver} with the one thing the standalone tool could not know: how many of each aspect the
 * player actually owns.
 *
 * <p>The Steiner search has no notion of "at most N of aspect X", so it is run repeatedly. Aspects the player has
 * none of start out heavily penalised, and any aspect the previous answer used more often than the player can
 * afford has its penalty raised before the next run. If the best answer still overspends something, the
 * shortfall is reported so the UI can say what to combine or collect.
 */
public final class NotePlanner {
    private static final double SHORT_PENALTY = 60.0;
    private static final double OVERUSE_STEP = 12.0;
    private static final int MAX_ROUNDS = 10;

    /** Per-cell nudge towards plentiful aspects; tiny so it can never outweigh using one fewer cell. */
    private static final double SCARCITY_TIEBREAK = 0.004;

    private NotePlanner() {}

    /**
     * @param status outcome of the search
     * @param placements cell index to aspect index to write on blank cells
     * @param shortages aspect index to how many more the player needs than they have
     * @param variant the seed that produced this answer, pass {@code variant + 1} to ask for another
     */
    public record Plan(
            HexSolver.Status status, Map<Integer, Integer> placements, Map<Integer, Integer> shortages, int variant) {
        public boolean affordable() {
            return status == HexSolver.Status.OK && shortages.isEmpty();
        }
    }

    /**
     * @param usable whether each aspect may be used at all (discovered); unusable aspects are forbidden
     * @param available how many of each aspect the player can spend right now
     */
    public static Plan plan(HexSolver.Problem layout, boolean[] usable, int[] available, int seed) {
        int count = layout.aspectCount();
        double[] extra = new double[count];
        HexSolver.Result best = null;
        Map<Integer, Integer> bestShort = Map.of();
        int bestShortTotal = Integer.MAX_VALUE;

        for (int round = 0; round < MAX_ROUNDS; round++) {
            double[] cost = new double[count];
            for (int a = 0; a < count; a++) {
                if (!usable[a]) {
                    cost[a] = Double.POSITIVE_INFINITY;
                    continue;
                }
                int have = Math.max(0, available[a]);
                cost[a] = 1.0 + SCARCITY_TIEBREAK / (1 + Math.min(have, 20)) + (have == 0 ? SHORT_PENALTY : 0.0) + extra[a];
            }
            HexSolver.Problem p = new HexSolver.Problem(
                    layout.cellQ(), layout.cellR(), layout.fixed(), layout.root(), count, layout.links(), cost);
            HexSolver.Result result = HexSolver.solve(p, seed);
            if (result.status() != HexSolver.Status.OK) {
                return new Plan(result.status(), Map.of(), Map.of(), 0);
            }
            if (!HexSolver.connected(layout, result.placements())) {
                return new Plan(HexSolver.Status.CONFLICT, Map.of(), Map.of(), 0);
            }
            Map<Integer, Integer> used = new HashMap<>();
            result.placements().values().forEach(a -> used.merge(a, 1, Integer::sum));
            Map<Integer, Integer> shortages = new HashMap<>();
            used.forEach((a, n) -> {
                int over = n - Math.max(0, available[a]);
                if (over > 0) {
                    shortages.put(a, over);
                }
            });
            int total = shortages.values().stream().mapToInt(Integer::intValue).sum();
            if (best == null || total < bestShortTotal) {
                best = result;
                bestShort = shortages;
                bestShortTotal = total;
            }
            if (shortages.isEmpty()) {
                break;
            }
            shortages.forEach((a, over) -> extra[a] += OVERUSE_STEP * over);
        }
        return new Plan(HexSolver.Status.OK, best.placements(), bestShort, best.variant());
    }

    /** Convenience for tests: everything usable, plenty of everything. */
    public static Plan planUnlimited(HexSolver.Problem layout, int seed) {
        boolean[] usable = new boolean[layout.aspectCount()];
        Arrays.fill(usable, true);
        int[] plenty = new int[layout.aspectCount()];
        Arrays.fill(plenty, 999);
        return plan(layout, usable, plenty, seed);
    }
}
