package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.solver.HexSolver;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.content.research.note.HexGrid;
import com.leclowndu93150.thaumaturge.content.research.note.NoteRules;
import com.leclowndu93150.thaumaturge.content.research.note.ResearchNoteData;
import com.leclowndu93150.thaumaturge.content.research.note.ResearchNotes;
import com.leclowndu93150.thaumaturge.content.research.pool.AspectPoolData;
import com.leclowndu93150.thaumaturge.content.research.pool.AspectPools;
import com.leclowndu93150.thaumaturge.content.research.table.BlockEntityResearchTable;
import com.leclowndu93150.thaumaturge.content.research.table.MenuResearchTable;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.resources.ResourceLocation;
import org.jspecify.annotations.Nullable;

/** Reads the note in the table plus the player's aspect stock and turns them into a {@link HexSolver.Problem}. */
final class ProblemBuilder {
    private ProblemBuilder() {}

    /**
     * Everything the solver and the UI need for one snapshot of the table.
     *
     * @param hexes cell index to hex, in the same order as the problem's cells
     * @param anchorUnknown some anchor is an aspect the player has not discovered yet
     */
    record Built(
            ResearchNoteData data,
            List<Holder<IAspect>> aspects,
            List<HexGrid.Hex> hexes,
            HexSolver.Problem layout,
            boolean[] usable,
            int[] available,
            boolean anchorUnknown,
            int signature) {}

    static @Nullable ResearchNoteData currentNote(MenuResearchTable menu) {
        return ResearchNotes.dataOf(menu.slots.get(BlockEntityResearchTable.SLOT_NOTE).getItem());
    }

    static Predicate<Holder<IAspect>> discovered(LocalPlayer player) {
        return aspect -> AspectPools.isDiscovered(player, aspect);
    }

    /** Aspects the player can spend right now: personal pool plus whatever the table's surroundings provide. */
    static int availableOf(MenuResearchTable menu, LocalPlayer player, Holder<IAspect> aspect) {
        AspectPoolData pool = AspectPools.data(player);
        int amount = pool.amount(AspectPools.idOf(aspect));
        BlockEntityResearchTable table = menu.blockEntity();
        if (table != null) {
            amount += table.bonusAspects().amountOf(aspect);
        }
        return amount;
    }

    static @Nullable Built build(MenuResearchTable menu, LocalPlayer player) {
        ResearchNoteData data = currentNote(menu);
        Minecraft mc = Minecraft.getInstance();
        if (data == null || data.complete() || data.cells().isEmpty() || mc.level == null) {
            return null;
        }
        HolderLookup.RegistryLookup<IAspect> lookup = mc.level.registryAccess().lookupOrThrow(IAspect.REGISTRY_KEY);
        List<Holder<IAspect>> aspects = new ArrayList<>();
        lookup.listElements()
                .sorted(Comparator.comparing(ref -> ref.key().location().toString()))
                .forEach(aspects::add);
        int count = aspects.size();
        Map<ResourceLocation, Integer> index = new HashMap<>();
        for (int i = 0; i < count; i++) {
            index.put(AspectPools.idOf(aspects.get(i)), i);
        }

        Predicate<Holder<IAspect>> known = discovered(player);
        boolean[] usable = new boolean[count];
        int[] available = new int[count];
        for (int i = 0; i < count; i++) {
            Holder<IAspect> a = aspects.get(i);
            usable[i] = known.test(a);
            available[i] = usable[i] ? availableOf(menu, player, a) : 0;
        }

        // Links come from the game's own rule, so they always agree with what the table will accept.
        List<List<Integer>> adjacency = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            adjacency.add(new ArrayList<>());
        }
        for (int i = 0; i < count; i++) {
            Holder<IAspect> compound = aspects.get(i);
            for (Holder<IAspect> part : compound.value().components()) {
                Integer j = index.get(AspectPools.idOf(part));
                if (j != null && NoteRules.connects(compound, aspects.get(j), known)) {
                    adjacency.get(i).add(j);
                    adjacency.get(j).add(i);
                }
            }
        }
        int[][] links = new int[count][];
        for (int i = 0; i < count; i++) {
            links[i] = adjacency.get(i).stream().distinct().mapToInt(Integer::intValue).toArray();
        }

        int cells = data.cells().size();
        int[] q = new int[cells];
        int[] r = new int[cells];
        int[] fixed = new int[cells];
        boolean[] root = new boolean[cells];
        List<HexGrid.Hex> hexes = new ArrayList<>(cells);
        boolean anchorUnknown = false;
        for (int i = 0; i < cells; i++) {
            ResearchNoteData.Cell cell = data.cells().get(i);
            hexes.add(cell.hex());
            q[i] = cell.hex().q();
            r[i] = cell.hex().r();
            fixed[i] = -1;
            Holder<IAspect> held = cell.aspectOrNull();
            if (cell.active() && held != null) {
                Integer idx = index.get(AspectPools.idOf(held));
                if (idx != null) {
                    fixed[i] = idx;
                    root[i] = cell.type() == ResearchNoteData.TYPE_ROOT;
                    if (root[i] && !usable[idx]) {
                        anchorUnknown = true;
                    }
                }
            }
        }
        HexSolver.Problem layout = new HexSolver.Problem(q, r, fixed, root, count, links, new double[count]);
        int signature = Objects.hash(
                data.entry(),
                data.index(),
                Arrays.hashCode(q),
                Arrays.hashCode(r),
                Arrays.hashCode(fixed),
                Arrays.hashCode(available),
                Arrays.hashCode(usable));
        return new Built(data, aspects, hexes, layout, usable, available, anchorUnknown, signature);
    }
}
