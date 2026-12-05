package com.example.thaumaturgesolver;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings for the server-side automation features. Lives in thaumaturge_solver-common.toml. */
public final class CommonConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue DECON_HOPPER_INPUT;
    public static final ModConfigSpec.BooleanValue DECON_AUTO_COLLECT;
    public static final ModConfigSpec.IntValue DECON_POLL_TICKS;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("deconstructionTable");
        DECON_HOPPER_INPUT = b.comment(
                        "Let hoppers, pipes and other automation insert items into the Deconstruction Table.",
                        "They can only put items in; nothing can be pulled back out. Restart to apply changes.")
                .define("hopperInput", true);
        DECON_AUTO_COLLECT = b.comment(
                        "Automatically collect each finished result into the aspect pool of the player who placed",
                        "the table, so it never stalls waiting for a click. Only works for tables placed after",
                        "this addon was installed, and only while that player is online.")
                .define("autoCollect", true);
        DECON_POLL_TICKS = b.comment("How often (in ticks) to check tables for a finished result. 20 ticks = 1 second.")
                .defineInRange("pollTicks", 10, 1, 200);
        b.pop();
        SPEC = b.build();
    }

    private CommonConfig() {}
}
