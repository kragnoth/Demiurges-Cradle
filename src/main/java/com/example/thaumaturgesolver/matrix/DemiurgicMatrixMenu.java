package com.example.thaumaturgesolver.matrix;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.items.ItemStackHandler;
import net.neoforged.neoforge.items.SlotItemHandler;

/** Slots: 0 archetype, 1 to 4 finished copies (take only), then the player's inventory and hotbar. */
public final class DemiurgicMatrixMenu extends AbstractContainerMenu {
    /** Button id for the redstone-mode button, sent through the vanilla menu-button packet. */
    public static final int BUTTON_REDSTONE = 0;
    private static final int MACHINE_SLOTS = 1 + BlockEntityDemiurgicMatrix.OUTPUT_COUNT;
    private static final int INVENTORY_Y = 156;
    private static final int HOTBAR_Y = 214;

    private final BlockEntityDemiurgicMatrix matrix;
    private final ContainerLevelAccess access;
    /** Stability times ten, kept in step with the server each tick so the screen can show it. */
    private final DataSlot stabilitySlot = DataSlot.standalone();

    public DemiurgicMatrixMenu(int containerId, Inventory inventory, BlockEntityDemiurgicMatrix matrix) {
        super(DemiurgicRegistry.DEMIURGIC_MATRIX_MENU.get(), containerId);
        this.matrix = matrix;
        this.access = ContainerLevelAccess.create(matrix.getLevel(), matrix.getBlockPos());
        addDataSlot(stabilitySlot);
        ItemStackHandler items = matrix.items();
        addSlot(new ArchetypeSlot(items, BlockEntityDemiurgicMatrix.ARCHETYPE, 26, 30));
        for (int i = 0; i < BlockEntityDemiurgicMatrix.OUTPUT_COUNT; i++) {
            addSlot(new OutputSlot(items, BlockEntityDemiurgicMatrix.OUTPUT_START + i, 116 + (i % 2) * 18, 20 + (i / 2) * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                addSlot(new Slot(inventory, 9 + row * 9 + col, 8 + col * 18, INVENTORY_Y + row * 18));
            }
        }
        for (int col = 0; col < 9; col++) {
            addSlot(new Slot(inventory, col, 8 + col * 18, HOTBAR_Y));
        }
    }

    /** Client side: the position the server wrote when it opened the menu. */
    static DemiurgicMatrixMenu fromNetwork(int containerId, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        BlockPos pos = buffer.readBlockPos();
        if (inventory.player.level().getBlockEntity(pos) instanceof BlockEntityDemiurgicMatrix matrix) {
            return new DemiurgicMatrixMenu(containerId, inventory, matrix);
        }
        throw new IllegalStateException("No Demiurgic Matrix at " + pos);
    }

    @Override
    public void broadcastChanges() {
        if (matrix.getLevel() != null && !matrix.getLevel().isClientSide()) {
            stabilitySlot.set(Math.round(matrix.stability() * 10.0F));
        }
        super.broadcastChanges();
    }

    /** The altar's stability as last sent by the server (to one decimal place). */
    public float stability() {
        return stabilitySlot.get() / 10.0F;
    }

    public BlockEntityDemiurgicMatrix matrix() {
        return matrix;
    }

    @Override
    public boolean clickMenuButton(Player player, int id) {
        if (id == BUTTON_REDSTONE) {
            matrix.cycleRedstoneMode();
            return true;
        }
        return false;
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, DemiurgicRegistry.DEMIURGIC_MATRIX.get());
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) {
            return ItemStack.EMPTY;
        }
        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();
        if (index < MACHINE_SLOTS) {
            if (!moveItemStackTo(stack, MACHINE_SLOTS, slots.size(), true)) {
                return ItemStack.EMPTY;
            }
        } else if (!moveItemStackTo(stack, 0, 1, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY);
        } else {
            slot.setChanged();
        }
        return original;
    }

    /** One archetype; vetted by the rules, and frozen while a copy is being made so paid essentia is never wasted. */
    private final class ArchetypeSlot extends SlotItemHandler {
        ArchetypeSlot(ItemStackHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return !matrix.isLocked() && super.mayPlace(stack);
        }

        @Override
        public boolean mayPickup(Player player) {
            return !matrix.isLocked();
        }
    }

    /** Finished copies: take only. */
    private static final class OutputSlot extends SlotItemHandler {
        OutputSlot(ItemStackHandler handler, int index, int x, int y) {
            super(handler, index, x, y);
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }
}
