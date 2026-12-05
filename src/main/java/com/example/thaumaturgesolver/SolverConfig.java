package com.example.thaumaturgesolver;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class SolverConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue ENABLED;
    public static final ModConfigSpec.BooleanValue AUTO_SOLVE;
    public static final ModConfigSpec.BooleanValue ALLOW_PLACING;
    public static final ModConfigSpec.DoubleValue GHOST_OPACITY;
    public static final ModConfigSpec.BooleanValue HOVER_HINTS;
    public static final ModConfigSpec.BooleanValue CONTAINER_TOOLTIP;
    public static final ModConfigSpec.BooleanValue REVEAL_UNDISCOVERED;
    public static final ModConfigSpec.EnumValue<PanelSide> PANEL_SIDE;

    public enum PanelSide {
        AUTO,
        LEFT,
        RIGHT
    }

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        ENABLED = b.comment("Show the research assistant on the research table.")
                .define("enabled", true);
        AUTO_SOLVE = b.comment("Re-solve automatically whenever the note or your aspect stock changes.")
                .define("autoSolve", true);
        ALLOW_PLACING = b.comment(
                        "Allow clicking a suggested aspect (or the Place all button) to write it onto the note.",
                        "Turn off for hints only: the overlay then never sends anything to the server.")
                .define("allowPlacing", true);
        GHOST_OPACITY = b.comment("Opacity of suggested aspects drawn on the note.")
                .defineInRange("ghostOpacity", 0.6, 0.2, 1.0);
        HOVER_HINTS = b.comment(
                        "Add 'combines with' hints to aspect tooltips on the research table, and discovery",
                        "hints on the Thaumonomicon aspect page.")
                .define("hoverHints", true);
        CONTAINER_TOOLTIP = b.comment(
                        "On shulker boxes, bundles and backpack-style items, add a second aspect row showing the",
                        "combined aspects of everything inside. Uses Thaumaturge's own shift/always-show setting.")
                .define("containerContentsTooltip", true);
        REVEAL_UNDISCOVERED = b.comment(
                        "Show the real names of undiscovered aspects in hints. Off keeps them as ??? so",
                        "discovering them stays a surprise; the how-to-combine steps are shown either way.")
                .define("revealUndiscoveredNames", false);
        PANEL_SIDE = b.comment("Which side of the table the assistant panel sits on. AUTO uses the right if it fits.",
                        "Switch to LEFT if the panel collides with JEI's ingredient list.")
                .defineEnum("panelSide", PanelSide.AUTO);
        SPEC = b.build();
    }

    private SolverConfig() {}
}
