package com.example.thaumaturgesolver.decon;

import com.example.thaumaturgesolver.CommonConfig;
import com.leclowndu93150.thaumaturge.content.research.decon.BlockEntityDeconstructionTable;
import com.leclowndu93150.thaumaturge.registry.TTBlockEntities;
import com.leclowndu93150.thaumaturge.registry.TTBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Gives the Deconstruction Table an item handler so hoppers and pipes can feed it. Thaumaturge registers none for
 * this block, so this adds a capability rather than replacing one.
 */
public final class DeconAutomation {
    private DeconAutomation() {}

    public static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK,
                TTBlockEntities.DECONSTRUCTION_TABLE.get(),
                (table, side) -> CommonConfig.DECON_HOPPER_INPUT.get() ? new InsertOnly(table.items()) : null);
    }

    /** Remember who placed a Deconstruction Table. */
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (event.getPlacedBlock().is(TTBlocks.DECONSTRUCTION_TABLE.get())) {
            DeconOwners.get(level).set(event.getPos(), player.getUUID());
        }
    }

    /** Hand every finished result to its table's owner so the table never stalls waiting for a click. */
    public static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !CommonConfig.DECON_AUTO_COLLECT.get()) {
            return;
        }
        if (level.getGameTime() % CommonConfig.DECON_POLL_TICKS.get() != 0) {
            return;
        }
        DeconOwners owners = DeconOwners.get(level);
        for (var entry : owners.snapshot()) {
            BlockPos pos = entry.getKey();
            if (!level.hasChunkAt(pos)) {
                continue; // unloaded: leave it alone until it loads again
            }
            if (!(level.getBlockEntity(pos) instanceof BlockEntityDeconstructionTable table)) {
                owners.remove(pos); // the table is gone
                continue;
            }
            if (table.resultAspect() == null) {
                continue;
            }
            ServerPlayer owner = level.getServer().getPlayerList().getPlayer(entry.getValue());
            if (owner != null) {
                table.collect(owner);
            }
        }
    }

    /** Wraps the table's own input slot (so its aspect-item check still applies) but refuses all extraction. */
    private record InsertOnly(IItemHandler inner) implements IItemHandler {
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
            return inner.insertItem(slot, stack, simulate);
        }

        @Override
        public ItemStack extractItem(int slot, int amount, boolean simulate) {
            return ItemStack.EMPTY;
        }

        @Override
        public int getSlotLimit(int slot) {
            return inner.getSlotLimit(slot);
        }

        @Override
        public boolean isItemValid(int slot, ItemStack stack) {
            return inner.isItemValid(slot, stack);
        }
    }
}
