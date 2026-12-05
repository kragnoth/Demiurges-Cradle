package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.SolverConfig;
import com.leclowndu93150.thaumaturge.api.aspect.AspectComponents;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.content.research.pool.AspectPools;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/** Builds the extra tooltip lines that teach a newcomer how aspects combine. */
final class AspectHints {
    private static final int MAX_COMBOS = 6;

    private AspectHints() {}

    private static List<Holder<IAspect>> allAspects() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return List.of();
        }
        List<Holder<IAspect>> out = new ArrayList<>();
        mc.level.registryAccess().lookupOrThrow(IAspect.REGISTRY_KEY).listElements().forEach(out::add);
        return out;
    }

    private record Combo(Holder<IAspect> partner, Holder<IAspect> result, boolean resultKnown) {}

    /** "Combines with" lines for an aspect: every partner you know and what that makes. */
    static List<Component> comboLines(Holder<IAspect> aspect, LocalPlayer player) {
        Predicate<Holder<IAspect>> known = ProblemBuilder.discovered(player);
        List<Combo> combos = new ArrayList<>();
        for (Holder<IAspect> result : allAspects()) {
            List<Holder<IAspect>> parts = result.value().components();
            if (parts.size() != 2) {
                continue;
            }
            Holder<IAspect> partner = null;
            if (parts.get(0).equals(aspect)) {
                partner = parts.get(1);
            } else if (parts.get(1).equals(aspect)) {
                partner = parts.get(0);
            }
            if (partner != null && known.test(partner)) {
                combos.add(new Combo(partner, result, known.test(result)));
            }
        }
        if (combos.isEmpty()) {
            return List.of();
        }
        // Undiscovered results first: those are the ones worth trying.
        combos.sort(Comparator.<Combo>comparingInt(c -> c.resultKnown() ? 1 : 0)
                .thenComparing(c -> AspectComponents.name(c.partner()).getString()));

        boolean reveal = SolverConfig.REVEAL_UNDISCOVERED.get();
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.thaumaturge_solver.hint.combines").withStyle(ChatFormatting.GRAY));
        // Never print "and 1 more" when the extra line would have fit: only cut a list that is clearly long.
        int limit = combos.size() <= MAX_COMBOS + 2 ? combos.size() : MAX_COMBOS;
        int shown = 0;
        for (Combo c : combos) {
            if (shown++ == limit) {
                lines.add(Component.translatable("gui.thaumaturge_solver.hint.more", combos.size() - limit)
                        .withStyle(ChatFormatting.DARK_GRAY));
                break;
            }
            Component result;
            if (c.resultKnown()) {
                result = AspectComponents.name(c.result()).copy().withStyle(ChatFormatting.DARK_AQUA);
            } else if (reveal) {
                result = AspectComponents.name(c.result()).copy().withStyle(ChatFormatting.GREEN);
            } else {
                result = Component.translatable("gui.thaumaturge_solver.hint.unknown").withStyle(ChatFormatting.GREEN);
            }
            MutableComponent line = Component.translatable(
                    "gui.thaumaturge_solver.hint.combo", AspectComponents.name(c.partner()), result);
            if (!c.resultKnown()) {
                line.append(Component.literal(" "))
                        .append(Component.translatable("gui.thaumaturge_solver.hint.new")
                                .withStyle(ChatFormatting.GREEN));
            }
            lines.add(line);
        }
        return lines;
    }

    /** How to discover an aspect the player has not found yet, without naming it unless the config allows. */
    static List<Component> discoveryLines(Holder<IAspect> unknown, LocalPlayer player) {
        Predicate<Holder<IAspect>> known = ProblemBuilder.discovered(player);
        List<Component> lines = new ArrayList<>();
        lines.add(Component.translatable("gui.thaumaturge_solver.hint.undiscovered").withStyle(ChatFormatting.YELLOW));
        Holder<IAspect> next = Recipes.nextToDiscover(unknown, known);
        if (next == null) {
            return lines;
        }
        List<Holder<IAspect>> parts = next.value().components();
        Component recipe = Component.translatable(
                        "gui.thaumaturge_solver.hint.combine_on_table",
                        AspectComponents.name(parts.get(0)),
                        AspectComponents.name(parts.get(1)))
                .withStyle(ChatFormatting.AQUA);
        if (next.equals(unknown)) {
            lines.add(recipe);
        } else {
            lines.add(Component.translatable("gui.thaumaturge_solver.hint.stepping_stone")
                    .withStyle(ChatFormatting.GRAY));
            lines.add(recipe);
            int after = Recipes.undiscoveredInChain(unknown, known) - 1;
            lines.add(Component.translatable("gui.thaumaturge_solver.hint.steps_after", after)
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        if (SolverConfig.REVEAL_UNDISCOVERED.get()) {
            lines.add(Component.translatable("gui.thaumaturge_solver.hint.name_is", AspectComponents.name(unknown))
                    .withStyle(ChatFormatting.DARK_GRAY));
        }
        return lines;
    }

    static boolean isKnown(LocalPlayer player, Holder<IAspect> aspect) {
        return AspectPools.isDiscovered(player, aspect);
    }
}
