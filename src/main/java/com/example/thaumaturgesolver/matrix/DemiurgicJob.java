package com.example.thaumaturgesolver.matrix;

import com.leclowndu93150.thaumaturge.api.aspect.AspectList;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.world.item.ItemStack;

/**
 * One copy being made. Snapshotted when the job starts so that changing the archetype, the altar or the config
 * mid-job cannot change what was already paid for, and so a reload resumes exactly where it stopped.
 *
 * @param result the item that will be produced (default components, count 1). Empty if the copy collapsed
 * @param total the full essentia price of this copy
 * @param owed what is still to be drained; empty means the copy is paid for and only needs an output slot
 * @param flawed the altar became unstable mid-copy, so {@code result} was replaced by a flawed outcome
 */
public record DemiurgicJob(ItemStack result, AspectList total, AspectList owed, boolean flawed) {
    public static final Codec<DemiurgicJob> CODEC = RecordCodecBuilder.create(builder -> builder.group(
                    ItemStack.OPTIONAL_CODEC.fieldOf("result").forGetter(DemiurgicJob::result),
                    AspectList.CODEC.fieldOf("total").forGetter(DemiurgicJob::total),
                    AspectList.CODEC.fieldOf("owed").forGetter(DemiurgicJob::owed),
                    Codec.BOOL.optionalFieldOf("flawed", false).forGetter(DemiurgicJob::flawed))
            .apply(builder, DemiurgicJob::new));

    public DemiurgicJob withOwed(AspectList remaining) {
        return new DemiurgicJob(result, total, remaining, flawed);
    }

    /** The copy went wrong: it will come out as {@code replacement} (possibly empty) instead. */
    public DemiurgicJob withFlawedResult(ItemStack replacement) {
        return new DemiurgicJob(replacement, total, owed, true);
    }

    public boolean paid() {
        return owed.isEmpty();
    }

    /** 0 to 1: how much of the price has been paid. */
    public float progress() {
        int all = total.totalAmount();
        return all <= 0 ? 1.0F : 1.0F - (float) owed.totalAmount() / all;
    }
}
