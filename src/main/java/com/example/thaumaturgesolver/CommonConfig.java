package com.example.thaumaturgesolver;

import net.neoforged.neoforge.common.ModConfigSpec;

/** Settings for the server-side automation features. Lives in thaumaturge_solver-common.toml. */
public final class CommonConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.BooleanValue DECON_HOPPER_INPUT;
    public static final ModConfigSpec.BooleanValue MATRIX_ENABLED;
    public static final ModConfigSpec.DoubleValue MATRIX_COST_MULTIPLIER;
    public static final ModConfigSpec.DoubleValue MATRIX_INSTABILITY;
    public static final ModConfigSpec.BooleanValue MATRIX_FLAWED_OUTPUTS;
    public static final ModConfigSpec.EnumValue<EventMode> MATRIX_EVENT_MODE;
    public static final ModConfigSpec.IntValue MATRIX_EVENT_COOLDOWN_SECONDS;
    public static final ModConfigSpec.DoubleValue MATRIX_PERMANENT_WARP_CHANCE;

    /** What an unstable Demiurgic Matrix does to people nearby. */
    public enum EventMode {
        /** Only adds warp to one nearby player. No damage, no explosions. */
        WARP_ONLY,
        /** Thaumaturge's own outcomes minus anything that damages or explodes. */
        NON_LETHAL,
        /** Exactly Thaumaturge's infusion outcomes, including zaps, harm and explosions. */
        FULL
    }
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
        b.push("demiurgicMatrix");
        MATRIX_ENABLED = b.comment("Let the Demiurgic Matrix duplicate items. Off leaves it inert.")
                .define("enabled", true);
        MATRIX_COST_MULTIPLIER = b.comment(
                        "Multiplier on every essentia price, on top of the altar's own discount. 1.0 matches infusion.")
                .defineInRange("costMultiplier", 1.0, 0.1, 100.0);
        MATRIX_INSTABILITY = b.comment(
                        "How strongly big copies destabilise the altar while they run, like infusion does.",
                        "0 turns instability and flawed copies off entirely.")
                .defineInRange("instability", 0.5, 0.0, 10.0);
        MATRIX_FLAWED_OUTPUTS = b.comment(
                        "When the altar goes unstable mid-copy, the copy comes out as a random different item from",
                        "one of the archetype's smallest item tags (or nothing if it has none). Off keeps the normal",
                        "copy and only fires Thaumaturge's instability effects (warp, flux and so on).")
                .define("flawedOutputs", true);
        MATRIX_EVENT_MODE = b.comment(
                        "What an instability event does to people within 10 blocks.",
                        "WARP_ONLY adds a little warp and nothing else (default, safe to stand next to semi-AFK).",
                        "NON_LETHAL uses Thaumaturge's outcomes minus zaps, harm and explosions.",
                        "FULL is exactly Thaumaturge's infusion outcomes (zaps can hurt, explosions can kill).")
                .defineEnum("eventMode", EventMode.WARP_ONLY);
        MATRIX_EVENT_COOLDOWN_SECONDS = b.comment(
                        "Minimum seconds between instability side effects from one matrix. Flawed copies are not limited.",
                        "0 removes the limit.")
                .defineInRange("eventCooldownSeconds", 300, 0, 3600);
        MATRIX_PERMANENT_WARP_CHANCE = b.comment(
                        "In WARP_ONLY mode, the chance that a warp event is 1 permanent warp instead of 2 to 5 temporary.")
                .defineInRange("permanentWarpChance", 0.1, 0.0, 1.0);
        b.pop();
        SPEC = b.build();
    }

    private CommonConfig() {}
}
