package com.example.thaumaturgesolver.matrix;

import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * How the Demiurgic Matrix reacts to redstone, using the names most tech mods use. The order is the order the GUI
 * button cycles through. The ordinal is saved, so only ever add new modes at the end.
 */
public enum RedstoneMode {
    /** Redstone has no effect: the matrix works whenever it has an archetype. */
    IGNORED("ignored"),
    /** Works only while a redstone signal is present. */
    HIGH("high"),
    /** Works only while no redstone signal is present. */
    LOW("low"),
    /** Each rising signal (off to on) makes exactly one copy; a held signal does not repeat it. */
    PULSE("pulse");

    private static final String KEY = "gui.thaumaturge_solver.demiurgic_matrix.redstone.";
    private final String id;

    RedstoneMode(String id) {
        this.id = id;
    }

    public RedstoneMode next() {
        return values()[(ordinal() + 1) % values().length];
    }

    public Component label() {
        return Component.translatable(KEY + id);
    }

    public Component tooltip() {
        return Component.translatable(KEY + id + ".tip");
    }

    public static RedstoneMode byOrdinal(int ordinal) {
        return values()[Mth.clamp(ordinal, 0, values().length - 1)];
    }
}
