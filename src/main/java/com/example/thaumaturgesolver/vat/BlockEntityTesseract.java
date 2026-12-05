package com.example.thaumaturgesolver.vat;

import com.leclowndu93150.thaumaturge.api.casters.IInteractWithCaster;
import com.leclowndu93150.thaumaturge.content.blockentity.AbstractSyncedBlockEntity;
import com.leclowndu93150.thaumaturge.content.infusion.MatrixEnvironment;
import com.leclowndu93150.thaumaturge.registry.TTSounds;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Phase 1: forms and un-forms the altar exactly the way the Infusion Matrix does. Inventory, jobs and the GUI come in
 * later phases (see VAT-DESIGN.md).
 */
public final class BlockEntityTesseract extends AbstractSyncedBlockEntity implements IInteractWithCaster {
    /** The matrix rechecks an idle altar every 100 ticks. */
    private static final int IDLE_VALIDATE_INTERVAL = 100;

    private boolean active;

    public BlockEntityTesseract(BlockPos pos, BlockState state) {
        super(VatRegistry.TESSERACT_BE.get(), pos, state);
    }

    public boolean isActive() {
        return active;
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, BlockEntityTesseract vat) {
        if (vat.active
                && level.getGameTime() % IDLE_VALIDATE_INTERVAL == 0
                && !MatrixEnvironment.validLocation(level, pos)) {
            vat.active = false;
            vat.setChangedAndSync();
        }
    }

    /** A wand or caster right-click: form the altar if the structure under the Tesseract is valid. */
    @Override
    public boolean onCasterRightClick(
            Level level, ItemStack casterStack, Player player, BlockPos pos, Direction side, InteractionHand hand) {
        if (level instanceof ServerLevel serverLevel && !active) {
            if (MatrixEnvironment.validLocation(serverLevel, worldPosition)) {
                active = true;
                serverLevel.playSound(
                        null, worldPosition, TTSounds.CRAFTSTART.get(), SoundSource.BLOCKS, 0.5F, 1.0F);
                setChangedAndSync();
                player.displayClientMessage(Component.translatable("message.thaumaturge_solver.vat.formed"), true);
            } else {
                player.displayClientMessage(Component.translatable("message.thaumaturge_solver.vat.structure"), true);
            }
        }
        return true;
    }

    /** A plain right-click. For now it only reports the state; phase 4 opens the GUI instead. */
    void onUse(Player player) {
        String key = active ? "message.thaumaturge_solver.vat.formed" : "message.thaumaturge_solver.vat.not_formed";
        player.displayClientMessage(Component.translatable(key), true);
    }

    @Override
    protected void saveAdditional(CompoundTag output, HolderLookup.Provider registries) {
        super.saveAdditional(output, registries);
        output.putBoolean("Active", active);
    }

    @Override
    protected void loadAdditional(CompoundTag input, HolderLookup.Provider registries) {
        super.loadAdditional(input, registries);
        active = input.getBoolean("Active");
    }
}
