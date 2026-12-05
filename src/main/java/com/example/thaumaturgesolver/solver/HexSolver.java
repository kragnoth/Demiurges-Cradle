package com.example.thaumaturgesolver.solver;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Minimum-cost connection of research-note anchors on a hex grid.
 *
 * <p>This is a Steiner-tree search over (cell, aspect) states: a state may step to a neighbouring cell
 * holding any aspect that is linked to its own. It is pure Java with no Minecraft types so it can be unit
 * tested and run on a worker thread.
 *
 * <p>Ported from the standalone Thaumaturge Research Note Solver (HTML), with two in-game changes:
 * costs come from a per-aspect array (so the caller can forbid undiscovered aspects and penalise ones the
 * player has run out of), and the grid is read from the live note instead of being entered by hand.
 */
public final class HexSolver {
    /** Same direction order as the game's {@code HexGrid.NEIGHBOURS}. */
    public static final int[][] NEIGHBOURS = {{1, 0}, {1, -1}, {0, -1}, {-1, 0}, {-1, 1}, {0, 1}};

    /** Anchors above this many make the exact search too heavy, so the caller is told it is unsupported. */
    public static final int MAX_ANCHORS = 10;

    /** Tie-breaking retries before falling back to branch and bound (same count as the standalone tool). */
    private static final int NOISE_RETRIES = 14;

    /** Most DP solves the branch-and-bound fallback may spend. */
    private static final int BRANCH_BUDGET = 160;

    private HexSolver() {}

    /**
     * One puzzle.
     *
     * @param cellQ axial q of every cell that exists on the sheet (holes are simply absent)
     * @param cellR axial r of every cell that exists on the sheet
     * @param fixed aspect index already on the cell (anchor or placed), or -1 for a blank cell
     * @param root whether the cell is an anchor that must end up connected
     * @param aspectCount number of aspects
     * @param links {@code links[a]} lists aspects that connect to {@code a} (symmetric)
     * @param aspectCost cost of writing aspect {@code a} on a blank cell, {@link Double#POSITIVE_INFINITY} to forbid it
     */
    public record Problem(
            int[] cellQ,
            int[] cellR,
            int[] fixed,
            boolean[] root,
            int aspectCount,
            int[][] links,
            double[] aspectCost) {
        public int cells() {
            return cellQ.length;
        }
    }

    public enum Status {
        /** A connection was found; {@link Result#placements()} lists what to write (may be empty). */
        OK,
        /** No arrangement of usable aspects connects every anchor. */
        NO_PATH,
        /** Too many anchors for the exact search. */
        TOO_MANY_ANCHORS,
        /** The search kept producing conflicting aspects for one cell. */
        CONFLICT
    }

    /** @param placements cell index to aspect index, only for cells that are currently blank */
    public record Result(Status status, Map<Integer, Integer> placements, int variant) {
        static Result of(Status status) {
            return new Result(status, Map.of(), 0);
        }
    }

    /** Solves with the given variant seed (0 is the canonical answer, higher seeds give alternatives). */
    public static Result solve(Problem p, int seed) {
        int c = p.cells();
        List<Integer> terminals = new ArrayList<>();
        for (int i = 0; i < c; i++) {
            if (p.root()[i] && p.fixed()[i] >= 0) {
                terminals.add(i);
            }
        }
        if (terminals.size() < 2) {
            return new Result(Status.OK, Map.of(), seed);
        }
        if (terminals.size() > MAX_ANCHORS) {
            return Result.of(Status.TOO_MANY_ANCHORS);
        }
        int[][] adjacency = adjacency(p);
        boolean sawFailure = false;
        for (int attempt = 0; attempt < NOISE_RETRIES; attempt++) {
            int s = seed + attempt;
            double amplitude = s == 0 ? 0.0 : noiseAmplitude(c);
            Outcome out = solveOnce(p, adjacency, terminals, s, amplitude, noneForced(c), new boolean[c * p.aspectCount()]);
            if (out.kind == Kind.OK) {
                return new Result(Status.OK, out.placements, s);
            }
            if (out.kind == Kind.NO_PATH) {
                return Result.of(Status.NO_PATH);
            }
            sawFailure = true;
        }
        // Every tie-break produced a tree where one cell wants two aspects. Resolve it exactly.
        int fallbackSeed = seed + NOISE_RETRIES;
        Outcome resolved = bestFirst(p, adjacency, terminals, fallbackSeed, noiseAmplitude(c));
        if (resolved.kind == Kind.OK) {
            return new Result(Status.OK, resolved.placements, fallbackSeed);
        }
        return Result.of(sawFailure ? Status.CONFLICT : Status.NO_PATH);
    }

    /**
     * Per-cell tie-break noise. Kept small enough that, summed over every cell on the sheet, it stays below the
     * cost of a single extra cell, so noise can reorder equally short answers but never prefer a longer one.
     */
    private static double noiseAmplitude(int cellCount) {
        return Math.min(0.04, 0.6 / Math.max(1, cellCount));
    }

    private static int[] noneForced(int cellCount) {
        int[] none = new int[cellCount];
        Arrays.fill(none, -1);
        return none;
    }

    private static int[][] adjacency(Problem p) {
        Map<Long, Integer> index = new HashMap<>();
        for (int i = 0; i < p.cells(); i++) {
            index.put(pack(p.cellQ()[i], p.cellR()[i]), i);
        }
        int[][] adj = new int[p.cells()][];
        for (int i = 0; i < p.cells(); i++) {
            int[] tmp = new int[6];
            int n = 0;
            for (int[] d : NEIGHBOURS) {
                Integer j = index.get(pack(p.cellQ()[i] + d[0], p.cellR()[i] + d[1]));
                if (j != null) {
                    tmp[n++] = j;
                }
            }
            adj[i] = Arrays.copyOf(tmp, n);
        }
        return adj;
    }

    private static long pack(int q, int r) {
        return ((long) q << 32) ^ (r & 0xffffffffL);
    }

    private enum Kind {
        OK,
        NO_PATH,
        CONFLICT
    }

    private record Outcome(
            Kind kind, Map<Integer, Integer> placements, double cost, int conflictCell, int conflictAspect) {
        static Outcome noPath() {
            return new Outcome(Kind.NO_PATH, Map.of(), Double.POSITIVE_INFINITY, -1, -1);
        }
    }

    private record Node(double cost, int[] forced, boolean[] banned, int cell, int aspect) {}

    /**
     * Best-first branch and bound around the DP. The DP can return a tree in which one cell holds two different
     * aspects (impossible on the sheet). Split on that cell: either it takes the first aspect, or that aspect is
     * banned there. The DP cost is a lower bound, so the first valid tree that is no worse than every open node is
     * optimal.
     */
    private static Outcome bestFirst(Problem p, int[][] adj, List<Integer> terminals, int seed, double amplitude) {
        final int cells = p.cells();
        final int aspects = p.aspectCount();
        java.util.PriorityQueue<Node> open = new java.util.PriorityQueue<>((x, y) -> Double.compare(x.cost, y.cost));
        Outcome root = solveOnce(p, adj, terminals, seed, amplitude, noneForced(cells), new boolean[cells * aspects]);
        if (root.kind == Kind.OK || root.kind == Kind.NO_PATH) {
            return root;
        }
        open.add(new Node(root.cost, noneForced(cells), new boolean[cells * aspects], root.conflictCell, root.conflictAspect));
        Outcome best = null;
        int budget = BRANCH_BUDGET;
        while (!open.isEmpty() && budget > 0) {
            Node node = open.poll();
            if (best != null && node.cost >= best.cost - 1e-9) {
                break;
            }
            for (int side = 0; side < 2 && budget > 0; side++) {
                budget--;
                int[] forced = node.forced;
                boolean[] banned = node.banned;
                if (side == 0) {
                    forced = forced.clone();
                    forced[node.cell] = node.aspect;
                } else {
                    banned = banned.clone();
                    banned[node.cell * aspects + node.aspect] = true;
                }
                Outcome child = solveOnce(p, adj, terminals, seed, amplitude, forced, banned);
                if (child.kind == Kind.OK) {
                    if (best == null || child.cost < best.cost) {
                        best = child;
                    }
                } else if (child.kind == Kind.CONFLICT) {
                    open.add(new Node(child.cost, forced, banned, child.conflictCell, child.conflictAspect));
                }
            }
            if (best != null && (open.isEmpty() || best.cost <= open.peek().cost + 1e-9)) {
                break;
            }
        }
        return best != null
                ? best
                : new Outcome(Kind.CONFLICT, Map.of(), Double.POSITIVE_INFINITY, -1, -1);
    }

    private static double noise(int cell, int aspect, int seed, double amplitude) {
        if (amplitude == 0.0) {
            return 0.0;
        }
        long h = cell * 0x9E3779B97F4A7C15L ^ aspect * 0xC2B2AE3D27D4EB4FL ^ seed * 0x165667B19E3779F9L;
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        h *= 0xC4CEB9FE1A85EC53L;
        h ^= h >>> 33;
        return ((h >>> 11) * (1.0 / (1L << 53))) * amplitude;
    }

    private static Outcome solveOnce(
            Problem p,
            int[][] adj,
            List<Integer> terminals,
            int seed,
            double amplitude,
            int[] forced,
            boolean[] banned) {
        final int cellCount = p.cells();
        final int aspects = p.aspectCount();
        final int states = cellCount * aspects;
        final int n = terminals.size();
        final int full = (1 << n) - 1;

        final double[] stateCost = new double[states];
        for (int cell = 0; cell < cellCount; cell++) {
            for (int asp = 0; asp < aspects; asp++) {
                double cost;
                if (p.fixed()[cell] >= 0) {
                    cost = p.fixed()[cell] == asp ? 0.0 : Double.POSITIVE_INFINITY;
                } else if (banned[cell * aspects + asp] || (forced[cell] >= 0 && forced[cell] != asp)) {
                    // A forced cell still costs what a blank cell costs; it just may only hold one aspect.
                    cost = Double.POSITIVE_INFINITY;
                } else {
                    double base = p.aspectCost()[asp];
                    cost = Double.isInfinite(base) ? base : base + noise(cell, asp, seed, amplitude);
                }
                stateCost[cell * aspects + asp] = cost;
            }
        }

        double[][] dp = new double[full + 1][];
        int[][] mergeMask = new int[full + 1][];
        int[][] from = new int[full + 1][];
        for (int s = 1; s <= full; s++) {
            dp[s] = new double[states];
            Arrays.fill(dp[s], Double.POSITIVE_INFINITY);
            mergeMask[s] = new int[states];
            from[s] = new int[states];
            Arrays.fill(from[s], -1);
        }
        for (int i = 0; i < n; i++) {
            int cell = terminals.get(i);
            dp[1 << i][cell * aspects + p.fixed()[cell]] = 0.0;
        }

        for (int s = 1; s <= full; s++) {
            double[] z = dp[s];
            if ((s & (s - 1)) != 0) {
                for (int sub = (s - 1) & s; sub > 0; sub = (sub - 1) & s) {
                    if (sub > (s ^ sub)) {
                        continue;
                    }
                    double[] x = dp[sub];
                    double[] y = dp[s ^ sub];
                    for (int st = 0; st < states; st++) {
                        double v = x[st] + y[st];
                        if (v == Double.POSITIVE_INFINITY) {
                            continue;
                        }
                        double merged = v - stateCost[st];
                        if (merged < z[st]) {
                            z[st] = merged;
                            mergeMask[s][st] = sub;
                        }
                    }
                }
            }
            relax(p, adj, stateCost, z, from[s], mergeMask[s]);
        }

        int root0 = terminals.get(0);
        int start = root0 * aspects + p.fixed()[root0];
        double total = dp[full][start];
        if (total == Double.POSITIVE_INFINITY) {
            return Outcome.noPath();
        }

        Map<Integer, Integer> assigned = new LinkedHashMap<>();
        int[] conflict = {-1, -1};
        rebuild(full, start, aspects, mergeMask, from, assigned, conflict);
        if (conflict[0] >= 0) {
            return new Outcome(Kind.CONFLICT, Map.of(), total, conflict[0], conflict[1]);
        }
        Map<Integer, Integer> placements = new LinkedHashMap<>();
        assigned.forEach((cell, asp) -> {
            if (p.fixed()[cell] < 0) {
                placements.put(cell, asp);
            }
        });
        return new Outcome(Kind.OK, placements, total, -1, -1);
    }

    /** Label-correcting shortest-path relaxation over the state graph (costs are non-negative). */
    private static void relax(Problem p, int[][] adj, double[] stateCost, double[] z, int[] from, int[] mergeMask) {
        final int aspects = p.aspectCount();
        final int states = z.length;
        java.util.ArrayDeque<Integer> queue = new java.util.ArrayDeque<>();
        boolean[] queued = new boolean[states];
        for (int st = 0; st < states; st++) {
            if (z[st] < Double.POSITIVE_INFINITY) {
                queue.add(st);
                queued[st] = true;
            }
        }
        while (!queue.isEmpty()) {
            int st = queue.poll();
            queued[st] = false;
            int cell = st / aspects;
            int asp = st % aspects;
            double value = z[st];
            for (int next : adj[cell]) {
                for (int b : p.links()[asp]) {
                    int ns = next * aspects + b;
                    double step = stateCost[ns];
                    if (step == Double.POSITIVE_INFINITY) {
                        continue;
                    }
                    double nv = value + step;
                    if (nv < z[ns] - 1e-9) {
                        z[ns] = nv;
                        from[ns] = st;
                        mergeMask[ns] = 0;
                        if (!queued[ns]) {
                            queued[ns] = true;
                            queue.add(ns);
                        }
                    }
                }
            }
        }
    }

    private static void rebuild(
            int s,
            int st,
            int aspects,
            int[][] mergeMask,
            int[][] from,
            Map<Integer, Integer> assigned,
            int[] conflict) {
        int cell = st / aspects;
        int asp = st % aspects;
        Integer existing = assigned.get(cell);
        if (existing != null && existing != asp && conflict[0] < 0) {
            conflict[0] = cell;
            conflict[1] = existing;
        }
        assigned.put(cell, asp);
        if (mergeMask[s][st] != 0) {
            int sub = mergeMask[s][st];
            rebuild(sub, st, aspects, mergeMask, from, assigned, conflict);
            rebuild(s ^ sub, st, aspects, mergeMask, from, assigned, conflict);
        } else if (from[s][st] >= 0) {
            rebuild(s, from[s][st], aspects, mergeMask, from, assigned, conflict);
        }
    }

    /**
     * Checks a candidate the same way the game does: every anchor reachable from the first through
     * neighbouring cells whose aspects are linked.
     *
     * @param extra cell index to aspect index for cells being proposed
     */
    public static boolean connected(Problem p, Map<Integer, Integer> extra) {
        int[] aspectAt = p.fixed().clone();
        extra.forEach((cell, asp) -> aspectAt[cell] = asp);
        boolean[][] linked = new boolean[p.aspectCount()][p.aspectCount()];
        for (int x = 0; x < p.aspectCount(); x++) {
            for (int y : p.links()[x]) {
                linked[x][y] = true;
            }
        }
        int[][] adj = adjacency(p);
        int start = -1;
        for (int i = 0; i < p.cells(); i++) {
            if (p.root()[i] && aspectAt[i] >= 0) {
                start = i;
                break;
            }
        }
        if (start < 0) {
            return false;
        }
        boolean[] seen = new boolean[p.cells()];
        int[] stack = new int[p.cells()];
        int top = 0;
        stack[top++] = start;
        seen[start] = true;
        while (top > 0) {
            int cur = stack[--top];
            for (int nb : adj[cur]) {
                if (!seen[nb] && aspectAt[nb] >= 0 && linked[aspectAt[cur]][aspectAt[nb]]) {
                    seen[nb] = true;
                    stack[top++] = nb;
                }
            }
        }
        for (int i = 0; i < p.cells(); i++) {
            if (p.root()[i] && aspectAt[i] >= 0 && !seen[i]) {
                return false;
            }
        }
        return true;
    }
}
