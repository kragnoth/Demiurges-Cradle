package com.example.thaumaturgesolver.matrix;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What a failed copy becomes: a different item from one of the smallest item tags the original belongs to, so the
 * mistake is at least a relative of what was being made. Small tags first, because they are the most alike (a sapling
 * tag beats "everything made of wood"). Returns an empty stack if the original has no usable tag.
 */
final class FlawedOutput {
    /** Choose among this many of the smallest tags, for some variety. */
    private static final int VARIETY = 3;

    private static final int TRIES = 24;

    private FlawedOutput() {}

    static ItemStack roll(ItemStack original, RandomSource random) {
        if (original.isEmpty()) {
            return ItemStack.EMPTY;
        }
        List<HolderSet.Named<Item>> tags = new ArrayList<>();
        original.getItemHolder().tags().forEach(key -> BuiltInRegistries.ITEM.getTag(key).ifPresent(named -> {
            if (named.size() >= 2) {
                tags.add(named);
            }
        }));
        if (tags.isEmpty()) {
            return ItemStack.EMPTY;
        }
        tags.sort((a, b) -> Integer.compare(a.size(), b.size()));
        HolderSet.Named<Item> chosen = tags.get(random.nextInt(Math.min(VARIETY, tags.size())));
        for (int attempt = 0; attempt < TRIES; attempt++) {
            Item item = chosen.getRandomElement(random).map(holder -> holder.value()).orElse(Items.AIR);
            if (item == Items.AIR || item == original.getItem()) {
                continue;
            }
            ItemStack stack = new ItemStack(item);
            if (!stack.is(ArchetypeRules.BLACKLIST)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }
}
