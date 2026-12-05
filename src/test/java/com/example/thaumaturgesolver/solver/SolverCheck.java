package com.example.thaumaturgesolver.solver;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/**
 * Plain-Java checks for the solver core (no JUnit, no Minecraft). Run with {@code ./gradlew solverCheck}
 * or directly: {@code java -cp <classes> com.example.thaumaturgesolver.solver.SolverCheck [cases.json]}.
 *
 * <p>Puzzles are generated with the same rules as the game's {@code NoteGenerator}: anchors spread round
 * the outer ring, and {@code complexity * 2} blank cells punched out as holes unless that would starve an anchor.
 * Every plan is re-verified by an independent breadth-first search, and an optional JSON dump lets
 * {@code parity.js} compare placement counts with the original HTML solver.
 */
public final class SolverCheck {
    static final int[][] NB = HexSolver.NEIGHBOURS;

    static int failures = 0;

    static void check(boolean cond, String message) {
        if (!cond) {
            failures++;
            System.out.println("FAIL: " + message);
        }
    }

    // ---------- aspect graph ----------
    static final int A = TestAspects.TABLE.length;
    static final String[] IDS = new String[A];
    static final int[][] LINKS;

    static {
        Map<String, Integer> idx = new HashMap<>();
        for (int i = 0; i < A; i++) {
            IDS[i] = TestAspects.TABLE[i][0];
            idx.put(IDS[i], i);
        }
        List<Set<Integer>> sets = new ArrayList<>();
        for (int i = 0; i < A; i++) {
            sets.add(new HashSet<>());
        }
        for (int i = 0; i < A; i++) {
            String[] row = TestAspects.TABLE[i];
            for (int k = 1; k < row.length; k++) {
                int c = idx.get(row[k]);
                sets.get(i).add(c);
                sets.get(c).add(i);
            }
        }
        LINKS = new int[A][];
        for (int i = 0; i < A; i++) {
            LINKS[i] = sets.get(i).stream().mapToInt(Integer::intValue).toArray();
        }
    }

    // ---------- note generation (mirrors NoteGenerator / HexGrid) ----------
    record Hex(int q, int r) {}

    static List<Hex> ring(int radius) {
        List<Hex> out = new ArrayList<>();
        int q = NB[4][0] * radius;
        int r = NB[4][1] * radius;
        for (int side = 0; side < 6; side++) {
            for (int step = 0; step < radius; step++) {
                out.add(new Hex(q, r));
                q += NB[side][0];
                r += NB[side][1];
            }
        }
        return out;
    }

    static List<Hex> disk(int radius) {
        List<Hex> out = new ArrayList<>();
        out.add(new Hex(0, 0));
        for (int i = 1; i <= radius; i++) {
            out.addAll(ring(i));
        }
        return out;
    }

    static final class Case {
        int radius;
        List<Hex> cells = new ArrayList<>();
        Map<Hex, Integer> roots = new HashMap<>();
        Map<Hex, Integer> placed = new HashMap<>();
        List<Hex> holes = new ArrayList<>();
    }

    static Case generate(Random rnd, int complexity, int anchors, int placedCount) {
        Case c = new Case();
        c.radius = 1 + Math.min(3, complexity);
        Map<Hex, Boolean> exists = new HashMap<>();
        for (Hex h : disk(c.radius)) {
            exists.put(h, true);
        }
        List<Hex> ring = ring(c.radius);
        int picks = Math.min(anchors, ring.size());
        int first = rnd.nextInt(ring.size());
        double spacing = (double) ring.size() / picks;
        List<Integer> pool = new ArrayList<>();
        for (int i = 0; i < A; i++) {
            pool.add(i);
        }
        java.util.Collections.shuffle(pool, rnd);
        for (int slot = 0; slot < picks; slot++) {
            Hex h = ring.get(Math.floorMod(first + (int) Math.round(slot * spacing), ring.size()));
            c.roots.put(h, pool.get(slot));
        }
        if (complexity > 1) {
            int holes = complexity * 2;
            int attempts = 0;
            while (holes > 0 && attempts++ < 100) {
                List<Hex> blanks = new ArrayList<>();
                for (Hex h : exists.keySet()) {
                    if (!c.roots.containsKey(h)) {
                        blanks.add(h);
                    }
                }
                blanks.sort((x, y) -> x.q() != y.q() ? Integer.compare(x.q(), y.q()) : Integer.compare(x.r(), y.r()));
                if (blanks.isEmpty()) {
                    break;
                }
                Hex cand = blanks.get(rnd.nextInt(blanks.size()));
                if (safeToRemove(exists, c.roots, cand)) {
                    exists.remove(cand);
                    c.holes.add(cand);
                    holes--;
                }
            }
        }
        for (Hex h : disk(c.radius)) {
            if (exists.containsKey(h)) {
                c.cells.add(h);
            }
        }
        List<Hex> blanks = new ArrayList<>();
        for (Hex h : c.cells) {
            if (!c.roots.containsKey(h)) {
                blanks.add(h);
            }
        }
        java.util.Collections.shuffle(blanks, rnd);
        for (int i = 0; i < placedCount && i < blanks.size(); i++) {
            c.placed.put(blanks.get(i), rnd.nextInt(A));
        }
        return c;
    }

    static boolean safeToRemove(Map<Hex, Boolean> exists, Map<Hex, Integer> roots, Hex cand) {
        for (int[] d : NB) {
            Hex nb = new Hex(cand.q() + d[0], cand.r() + d[1]);
            if (!exists.containsKey(nb) || !roots.containsKey(nb)) {
                continue;
            }
            int remaining = 0;
            for (int[] d2 : NB) {
                Hex around = new Hex(nb.q() + d2[0], nb.r() + d2[1]);
                if (!around.equals(cand) && exists.containsKey(around)) {
                    remaining++;
                }
            }
            if (remaining < 2) {
                return false;
            }
        }
        return true;
    }

    static HexSolver.Problem toProblem(Case c, int[][] links) {
        int n = c.cells.size();
        int[] q = new int[n];
        int[] r = new int[n];
        int[] fixed = new int[n];
        boolean[] root = new boolean[n];
        for (int i = 0; i < n; i++) {
            Hex h = c.cells.get(i);
            q[i] = h.q();
            r[i] = h.r();
            fixed[i] = -1;
            if (c.roots.containsKey(h)) {
                fixed[i] = c.roots.get(h);
                root[i] = true;
            } else if (c.placed.containsKey(h)) {
                fixed[i] = c.placed.get(h);
            }
        }
        return new HexSolver.Problem(q, r, fixed, root, A, links, new double[A]);
    }

    // ---------- independent verification ----------
    static boolean linked(int[][] links, int a, int b) {
        for (int x : links[a]) {
            if (x == b) {
                return true;
            }
        }
        return false;
    }

    static boolean verify(Case c, Map<Hex, Integer> full, int[][] links) {
        List<Hex> roots = new ArrayList<>(c.roots.keySet());
        if (roots.size() < 2) {
            return true;
        }
        Set<Hex> seen = new HashSet<>();
        ArrayDeque<Hex> queue = new ArrayDeque<>();
        seen.add(roots.get(0));
        queue.add(roots.get(0));
        while (!queue.isEmpty()) {
            Hex cur = queue.poll();
            for (int[] d : NB) {
                Hex nb = new Hex(cur.q() + d[0], cur.r() + d[1]);
                if (seen.contains(nb) || !full.containsKey(nb)) {
                    continue;
                }
                if (linked(links, full.get(cur), full.get(nb))) {
                    seen.add(nb);
                    queue.add(nb);
                }
            }
        }
        return seen.containsAll(roots);
    }

    /** Fewest blank cells needed to join two anchors, by plain BFS over (cell, aspect) states; -1 if impossible. */
    static int shortestTwoAnchor(Case c, int[][] links) {
        List<Hex> roots = new ArrayList<>(c.roots.keySet());
        Hex src = roots.get(0);
        Hex dst = roots.get(1);
        Set<Hex> exists = new HashSet<>(c.cells);
        Map<String, Integer> dist = new HashMap<>();
        java.util.PriorityQueue<int[]> pq = new java.util.PriorityQueue<>((x, y) -> Integer.compare(x[0], y[0]));
        String startKey = src.q() + "," + src.r() + "," + c.roots.get(src);
        dist.put(startKey, 0);
        pq.add(new int[] {0, src.q(), src.r(), c.roots.get(src)});
        while (!pq.isEmpty()) {
            int[] cur = pq.poll();
            String key = cur[1] + "," + cur[2] + "," + cur[3];
            if (dist.getOrDefault(key, Integer.MAX_VALUE) < cur[0]) {
                continue;
            }
            if (cur[1] == dst.q() && cur[2] == dst.r()) {
                return cur[0];
            }
            for (int[] d : NB) {
                Hex nb = new Hex(cur[1] + d[0], cur[2] + d[1]);
                if (!exists.contains(nb)) {
                    continue;
                }
                Integer fixedAspect = c.roots.containsKey(nb) ? c.roots.get(nb) : c.placed.get(nb);
                for (int b : links[cur[3]]) {
                    int step;
                    if (fixedAspect != null) {
                        if (fixedAspect != b) {
                            continue;
                        }
                        step = 0;
                    } else {
                        step = 1;
                    }
                    String nk = nb.q() + "," + nb.r() + "," + b;
                    int nd = cur[0] + step;
                    if (nd < dist.getOrDefault(nk, Integer.MAX_VALUE)) {
                        dist.put(nk, nd);
                        pq.add(new int[] {nd, nb.q(), nb.r(), b});
                    }
                }
            }
        }
        return -1;
    }

    // ---------- tests ----------
    public static void main(String[] args) throws IOException {
        Random rnd = new Random(20261203L);
        StringBuilder json = new StringBuilder("[");
        int solved = 0;
        int noPath = 0;
        int twoAnchorChecked = 0;
        int twoAnchorTight = 0;
        long worstMs = 0;
        int total = 0;

        for (int i = 0; i < Integer.getInteger("check.cases", 400); i++) {
            int complexity = 1 + rnd.nextInt(3);
            int anchors = 2 + rnd.nextInt(4);
            int placedCount = rnd.nextInt(4) == 0 ? rnd.nextInt(4) : 0;
            Case c = generate(rnd, complexity, anchors, placedCount);
            HexSolver.Problem p = toProblem(c, LINKS);
            if (Integer.getInteger("check.inspect", -1) == i) {
                inspect(c, p);
            }
            long t0 = System.nanoTime();
            NotePlanner.Plan plan = NotePlanner.planUnlimited(p, 0);
            long ms = (System.nanoTime() - t0) / 1_000_000;
            worstMs = Math.max(worstMs, ms);
            total++;

            if (plan.status() == HexSolver.Status.NO_PATH) {
                noPath++;
                if (c.roots.size() == 2) {
                    int ref = shortestTwoAnchor(c, LINKS);
                    check(ref == -1, "case " + i + ": planner says no path but BFS found one (" + ref + ")");
                }
                json.append(caseJson(c, -1)).append(',');
                continue;
            }
            check(plan.status() == HexSolver.Status.OK, "case " + i + ": status " + plan.status());
            if (plan.status() != HexSolver.Status.OK) {
                json.append(caseJson(c, -2)).append(',');
                continue;
            }
            solved++;

            Map<Hex, Integer> full = new HashMap<>();
            c.roots.forEach(full::put);
            c.placed.forEach(full::put);
            for (Map.Entry<Integer, Integer> e : plan.placements().entrySet()) {
                Hex h = c.cells.get(e.getKey());
                check(!c.roots.containsKey(h) && !c.placed.containsKey(h), "case " + i + ": wrote onto a filled cell");
                check(full.put(h, e.getValue()) == null, "case " + i + ": cell written twice");
            }
            check(verify(c, full, LINKS), "case " + i + ": plan does not connect all anchors");
            check(plan.shortages().isEmpty(), "case " + i + ": shortages with unlimited stock");

            if (c.roots.size() == 2) {
                int ref = shortestTwoAnchor(c, LINKS);
                twoAnchorChecked++;
                check(ref >= 0, "case " + i + ": planner found a path but BFS found none");
                if (ref >= 0) {
                    check(plan.placements().size() >= ref, "case " + i + ": beat the BFS optimum?!");
                    if (plan.placements().size() == ref) {
                        twoAnchorTight++;
                    } else {
                        check(false, "case " + i + ": two-anchor plan uses " + plan.placements().size()
                                + " cells, BFS optimum is " + ref);
                    }
                }
            }
            json.append(caseJson(c, plan.placements().size())).append(',');
        }
        if (json.charAt(json.length() - 1) == ',') {
            json.setLength(json.length() - 1);
        }
        json.append(']');
        System.out.printf(
                "random puzzles: %d, solved %d, no-path %d, two-anchor optimal %d/%d, slowest %d ms%n",
                total, solved, noPath, twoAnchorTight, twoAnchorChecked, worstMs);
        if (args.length > 0) {
            Files.writeString(Path.of(args[0]), json.toString());
            System.out.println("wrote " + args[0]);
        }

        availabilityChecks();
        variantChecks();
        undiscoveredAnchorCheck();
        stressTiming();

        if (failures > 0) {
            System.out.println(failures + " check(s) FAILED");
            System.exit(1);
        }
        System.out.println("all checks passed");
    }

    static void inspect(Case c, HexSolver.Problem layout) {
        double[] cost = new double[A];
        Arrays.fill(cost, 1.0);
        HexSolver.Problem p = new HexSolver.Problem(
                layout.cellQ(), layout.cellR(), layout.fixed(), layout.root(), A, layout.links(), cost);
        System.out.println("INSPECT radius=" + c.radius + " cells=" + c.cells.size() + " roots=" + c.roots + " placed=" + c.placed);
        for (int seed = 0; seed < 20; seed++) {
            HexSolver.Result r = HexSolver.solve(p, seed);
            System.out.println("  seed " + seed + " -> " + r.status() + " size " + r.placements().size() + " used seed " + r.variant());
        }
    }

    static String caseJson(Case c, int javaCount) {
        StringBuilder sb = new StringBuilder("{\"R\":" + c.radius + ",\"java\":" + javaCount + ",\"roots\":[");
        boolean first = true;
        for (Map.Entry<Hex, Integer> e : c.roots.entrySet()) {
            sb.append(first ? "" : ",")
                    .append("{\"q\":").append(e.getKey().q())
                    .append(",\"r\":").append(e.getKey().r())
                    .append(",\"a\":\"").append(IDS[e.getValue()]).append("\"}");
            first = false;
        }
        sb.append("],\"holes\":[");
        first = true;
        for (Hex h : c.holes) {
            sb.append(first ? "" : ",").append("[").append(h.q()).append(",").append(h.r()).append("]");
            first = false;
        }
        sb.append("],\"placed\":[");
        first = true;
        for (Map.Entry<Hex, Integer> e : c.placed.entrySet()) {
            sb.append(first ? "" : ",")
                    .append("{\"q\":").append(e.getKey().q())
                    .append(",\"r\":").append(e.getKey().r())
                    .append(",\"a\":\"").append(IDS[e.getValue()]).append("\"}");
            first = false;
        }
        sb.append("]}");
        return sb.toString();
    }

    /** Aspects the player has none of are avoided when a route exists without them; shortages are reported otherwise. */
    static void availabilityChecks() {
        Random rnd = new Random(7);
        int avoided = 0;
        int tried = 0;
        for (int i = 0; i < 120; i++) {
            Case c = generate(rnd, 2, 3, 0);
            HexSolver.Problem p = toProblem(c, LINKS);
            NotePlanner.Plan free = NotePlanner.planUnlimited(p, 0);
            if (free.status() != HexSolver.Status.OK || free.placements().isEmpty()) {
                continue;
            }
            Set<Integer> used = new HashSet<>(free.placements().values());
            int victim = used.iterator().next();
            boolean[] usable = new boolean[A];
            Arrays.fill(usable, true);
            int[] have = new int[A];
            Arrays.fill(have, 50);
            have[victim] = 0;
            NotePlanner.Plan limited = NotePlanner.plan(p, usable, have, 0);
            check(limited.status() == HexSolver.Status.OK, "limited case " + i + " status " + limited.status());
            tried++;
            Map<Hex, Integer> full = new HashMap<>();
            c.roots.forEach(full::put);
            limited.placements().forEach((cell, asp) -> full.put(c.cells.get(cell), asp));
            check(verify(c, full, LINKS), "limited case " + i + " not connected");
            boolean usesVictim = limited.placements().containsValue(victim);
            if (!usesVictim) {
                avoided++;
                check(limited.shortages().isEmpty(), "avoided victim but still reported shortage");
            } else {
                check(limited.shortages().containsKey(victim), "used an empty aspect without reporting a shortage");
            }
            // Never claims an affordable plan that overspends anything.
            Map<Integer, Integer> counts = new HashMap<>();
            limited.placements().values().forEach(a -> counts.merge(a, 1, Integer::sum));
            counts.forEach((a, n) -> {
                if (n > have[a]) {
                    check(limited.shortages().getOrDefault(a, 0) >= n - have[a], "shortage understated for " + IDS[a]);
                }
            });
        }
        System.out.printf("availability: %d cases, %d routed around the empty aspect%n", tried, avoided);
        check(tried > 40, "too few availability cases ran");

        // Forbidden (undiscovered) aspects are never written.
        Random r2 = new Random(11);
        for (int i = 0; i < 80; i++) {
            Case c = generate(r2, 2, 3, 0);
            HexSolver.Problem p = toProblem(c, LINKS);
            boolean[] usable = new boolean[A];
            Arrays.fill(usable, true);
            Set<Integer> rootAspects = new HashSet<>(c.roots.values());
            int forbidden = r2.nextInt(A);
            if (rootAspects.contains(forbidden)) {
                continue;
            }
            usable[forbidden] = false;
            int[] have = new int[A];
            Arrays.fill(have, 50);
            NotePlanner.Plan plan = NotePlanner.plan(p, usable, have, 0);
            if (plan.status() == HexSolver.Status.OK) {
                check(!plan.placements().containsValue(forbidden), "wrote a forbidden aspect");
            }
        }
    }

    static void variantChecks() {
        Random rnd = new Random(99);
        int differing = 0;
        int tried = 0;
        for (int i = 0; i < 60; i++) {
            Case c = generate(rnd, 3, 3, 0);
            HexSolver.Problem p = toProblem(c, LINKS);
            NotePlanner.Plan base = NotePlanner.planUnlimited(p, 0);
            if (base.status() != HexSolver.Status.OK) {
                continue;
            }
            NotePlanner.Plan alt = NotePlanner.planUnlimited(p, 1);
            check(alt.status() == HexSolver.Status.OK, "variant status " + alt.status());
            if (alt.status() != HexSolver.Status.OK) {
                continue;
            }
            tried++;
            Map<Hex, Integer> full = new HashMap<>();
            c.roots.forEach(full::put);
            alt.placements().forEach((cell, asp) -> full.put(c.cells.get(cell), asp));
            check(verify(c, full, LINKS), "variant not connected");
            check(alt.placements().size() <= base.placements().size() + 2, "variant is much longer than the base");
            if (!alt.placements().equals(base.placements())) {
                differing++;
            }
        }
        System.out.printf("variants: %d tried, %d differ from the canonical answer%n", tried, differing);
    }

    static void undiscoveredAnchorCheck() {
        Random rnd = new Random(5);
        Case c = generate(rnd, 2, 3, 0);
        int[][] stripped = new int[A][];
        int victim = c.roots.values().iterator().next();
        for (int i = 0; i < A; i++) {
            final int self = i;
            stripped[i] = Arrays.stream(LINKS[i]).filter(x -> x != victim && self != victim).toArray();
        }
        HexSolver.Problem p = toProblem(c, stripped);
        NotePlanner.Plan plan = NotePlanner.planUnlimited(p, 0);
        check(plan.status() == HexSolver.Status.NO_PATH, "unlinked anchor should be NO_PATH, was " + plan.status());
    }

    /** Worst realistic sheet: radius 4, five anchors, plus a 70-aspect graph. */
    static void stressTiming() {
        int big = 70;
        List<Set<Integer>> sets = new ArrayList<>();
        for (int i = 0; i < big; i++) {
            sets.add(new HashSet<>());
        }
        Random rnd = new Random(1);
        for (int i = 6; i < big; i++) {
            int a = rnd.nextInt(i);
            int b = rnd.nextInt(i);
            sets.get(i).add(a);
            sets.get(a).add(i);
            sets.get(i).add(b);
            sets.get(b).add(i);
        }
        int[][] links = new int[big][];
        for (int i = 0; i < big; i++) {
            links[i] = sets.get(i).stream().mapToInt(Integer::intValue).toArray();
        }
        int ok = 0;
        long worst = 0;
        for (int i = 0; i < 15; i++) {
            Case c = generate(rnd, 3, 5, 0);
            int n = c.cells.size();
            int[] q = new int[n];
            int[] r = new int[n];
            int[] fixed = new int[n];
            boolean[] root = new boolean[n];
            for (int k = 0; k < n; k++) {
                Hex h = c.cells.get(k);
                q[k] = h.q();
                r[k] = h.r();
                fixed[k] = c.roots.containsKey(h) ? c.roots.get(h) % big : -1;
                root[k] = c.roots.containsKey(h);
            }
            HexSolver.Problem p = new HexSolver.Problem(q, r, fixed, root, big, links, new double[big]);
            long t0 = System.nanoTime();
            NotePlanner.Plan plan = NotePlanner.planUnlimited(p, 0);
            worst = Math.max(worst, (System.nanoTime() - t0) / 1_000_000);
            if (plan.status() == HexSolver.Status.OK) {
                ok++;
            }
        }
        System.out.printf("stress (r=4, 5 anchors, 70 aspects): %d/15 solved, slowest %d ms%n", ok, worst);
        check(worst < 5000, "stress case too slow: " + worst + " ms");
    }
}
