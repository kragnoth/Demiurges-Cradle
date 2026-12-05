package com.example.thaumaturgesolver.matrix;

import com.leclowndu93150.thaumaturge.content.infusion.BlockEntityInfusionMatrix;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * A readable name and colour for the altar's stability number. The cut-offs are the same ones the stability modifier uses
 * (half the cap, zero, minus 25), plus one more for a badly wrecked altar.
 */
public enum StabilityTier {
    STABLE("stable", ChatFormatting.GREEN),
    STEADY("steady", ChatFormatting.YELLOW),
    STRAINED("strained", ChatFormatting.GOLD),
    UNSTABLE("unstable", ChatFormatting.RED),
    CRITICAL("critical", ChatFormatting.DARK_RED);

    private static final String KEY = "gui.thaumaturge_solver.demiurgic_matrix.stability.";

    private final String id;
    private final ChatFormatting color;

    StabilityTier(String id, ChatFormatting color) {
        this.id = id;
        this.color = color;
    }

    public static StabilityTier of(float stability) {
        if (stability > BlockEntityInfusionMatrix.STABILITY_CAP / 2.0F) {
            return STABLE;
        }
        if (stability >= 0.0F) {
            return STEADY;
        }
        if (stability > -25.0F) {
            return STRAINED;
        }
        return stability > -60.0F ? UNSTABLE : CRITICAL;
    }

    public MutableComponent label() {
        return Component.translatable(KEY + id).withStyle(color);
    }
}
