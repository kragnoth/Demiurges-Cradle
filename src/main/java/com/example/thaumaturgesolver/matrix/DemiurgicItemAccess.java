package com.example.thaumaturgesolver.matrix;

import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;

/**
 * The vat's item handler as seen by hoppers and pipes. The bottom face is the output side (take finished copies
 * only, put nothing in); every other face is the input side (offer an archetype only, take nothing). Never
 * unrestricted, whichever face is asked for.
 */
record DemiurgicItemAccess(ItemStackHandler inner, boolean outputSide) implements IItemHandler {
    @Override
    public int getSlots() {
        return inner.getSlots();
    }

    @Override
    public ItemStack getStackInSlot(int slot) {
        return inner.getStackInSlot(slot);
    }

    @Override
    public ItemStack insertItem(int slot, ItemStack stack, boolean simulate) {
        if (outputSide || slot != BlockEntityDemiurgicMatrix.ARCHETYPE) {
            return stack;
        }
        return inner.insertItem(slot, stack, simulate);
    }

    @Override
    public ItemStack extractItem(int slot, int amount, boolean simulate) {
        if (!outputSide || slot < BlockEntityDemiurgicMatrix.OUTPUT_START) {
            return ItemStack.EMPTY;
        }
        return inner.extractItem(slot, amount, simulate);
    }

    @Override
    public int getSlotLimit(int slot) {
        return inner.getSlotLimit(slot);
    }

    @Override
    public boolean isItemValid(int slot, ItemStack stack) {
        return !outputSide && slot == BlockEntityDemiurgicMatrix.ARCHETYPE && inner.isItemValid(slot, stack);
    }
}
