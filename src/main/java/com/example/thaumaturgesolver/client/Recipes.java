package com.example.thaumaturgesolver.client;

import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.core.Holder;
import org.jspecify.annotations.Nullable;

/** Walks an aspect's family tree to find what the player can discover next. */
final class Recipes {
    private Recipes() {}

    /**
     * The undiscovered aspect, on the way to {@code target}, whose two components are both known, so it can be
     * made right now. {@code null} if {@code target} is primal or malformed.
     */
    static @Nullable Holder<IAspect> nextToDiscover(Holder<IAspect> target, Predicate<Holder<IAspect>> known) {
        Holder<IAspect> current = target;
        for (int guard = 0; guard < 64; guard++) {
            List<Holder<IAspect>> parts = current.value().components();
            if (parts.size() != 2) {
                return null;
            }
            Holder<IAspect> unknownPart = null;
            for (Holder<IAspect> part : parts) {
                if (!known.test(part)) {
                    unknownPart = part;
                    break;
                }
            }
            if (unknownPart == null) {
                return current;
            }
            current = unknownPart;
        }
        return null;
    }

    /** Number of undiscovered aspects in the family tree of {@code target}, itself included. */
    static int undiscoveredInChain(Holder<IAspect> target, Predicate<Holder<IAspect>> known) {
        Set<Holder<IAspect>> seen = new HashSet<>();
        countUnknown(target, known, seen);
        return seen.size();
    }

    private static void countUnknown(
            Holder<IAspect> aspect, Predicate<Holder<IAspect>> known, Set<Holder<IAspect>> seen) {
        if (known.test(aspect) || !seen.add(aspect)) {
            return;
        }
        for (Holder<IAspect> part : aspect.value().components()) {
            countUnknown(part, known, seen);
        }
    }
}
