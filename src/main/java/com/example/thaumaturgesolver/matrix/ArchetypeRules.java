package com.example.thaumaturgesolver.matrix;

import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.leclowndu93150.thaumaturge.api.aspect.AspectIndexAccess;
import com.leclowndu93150.thaumaturge.api.aspect.AspectList;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/** What may be a vat archetype: a real, unmodified item that has aspects and is not blacklisted. */
final class ArchetypeRules {
    static final TagKey<Item> BLACKLIST = TagKey.create(
            Registries.ITEM, ResourceLocation.fromNamespaceAndPath(ThaumaturgeSolverMod.MOD_ID, "archetype_blacklist"));

    enum Verdict {
        OK(null),
        NOT_PRISTINE("message.thaumaturge_solver.demiurgic_matrix.not_pristine"),
        BLACKLISTED("message.thaumaturge_solver.demiurgic_matrix.blacklisted"),
        NO_ASPECTS("message.thaumaturge_solver.demiurgic_matrix.no_aspects");

        private final @Nullable String messageKey;

        Verdict(@Nullable String messageKey) {
            this.messageKey = messageKey;
        }

        @Nullable String messageKey() {
            return messageKey;
        }
    }

    private ArchetypeRules() {}

    static Verdict check(ItemStack stack) {
        if (stack.isEmpty()) {
            return Verdict.NO_ASPECTS;
        }
        if (!stack.getComponentsPatch().isEmpty()) {
            return Verdict.NOT_PRISTINE;
        }
        if (stack.is(BLACKLIST)) {
            return Verdict.BLACKLISTED;
        }
        return aspectsOf(stack).isEmpty() ? Verdict.NO_ASPECTS : Verdict.OK;
    }

    static boolean isValid(ItemStack stack) {
        return check(stack) == Verdict.OK;
    }

    /** The index returns EMPTY (or is not bound yet) before the first build; treat both as "no aspects". */
    static AspectList aspectsOf(ItemStack stack) {
        try {
            return AspectIndexAccess.of(stack);
        } catch (IllegalStateException e) {
            return AspectList.EMPTY;
        }
    }
}
