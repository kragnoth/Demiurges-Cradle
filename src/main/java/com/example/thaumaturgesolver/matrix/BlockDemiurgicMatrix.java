package com.example.thaumaturgesolver.matrix;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import com.leclowndu93150.thaumaturge.api.casters.FocusCaster;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jspecify.annotations.Nullable;

/**
 * Sits where the Infusion Matrix would on an infusion altar. A wand or caster right-click forms the altar; a plain
 * right-click will open the vat's GUI (a later phase). Visible and translucent, unlike the matrix.
 */
public final class BlockDemiurgicMatrix extends BaseEntityBlock {
    public static final MapCodec<BlockDemiurgicMatrix> CODEC = simpleCodec(BlockDemiurgicMatrix::new);

    public BlockDemiurgicMatrix(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<BlockDemiurgicMatrix> codec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityDemiurgicMatrix(pos, state);
    }

    /** {@link BaseEntityBlock} defaults to invisible; this block is drawn from its model. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** Like glass: no faces between two adjacent Demiurgic Matrixs. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction direction) {
        return adjacentState.is(this) || super.skipRendering(state, adjacentState, direction);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        // Let a wand or caster in the main hand fall through to its own right-click handling.
        if (player.getMainHandItem().getItem() instanceof FocusCaster) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BlockEntityDemiurgicMatrix vat) {
            vat.onUse(player, player.isShiftKeyDown());
        }
        return InteractionResult.SUCCESS;
    }

    /** Holding an item on a formed vat sets the archetype. Sneak to place blocks against it instead. */
    @Override
    protected ItemInteractionResult useItemOn(
            ItemStack stack,
            BlockState state,
            Level level,
            BlockPos pos,
            Player player,
            InteractionHand hand,
            BlockHitResult hitResult) {
        if (stack.isEmpty()
                || stack.getItem() instanceof FocusCaster
                || !(level.getBlockEntity(pos) instanceof BlockEntityDemiurgicMatrix vat)
                || !vat.isActive()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (!level.isClientSide()) {
            vat.onUseWithItem(player, stack);
        }
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock())
                && !level.isClientSide()
                && level.getBlockEntity(pos) instanceof BlockEntityDemiurgicMatrix vat) {
            vat.dropContents(level, pos);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        if (level.isClientSide()) {
            return createTickerHelper(
                    type, DemiurgicRegistry.DEMIURGIC_MATRIX_BE.get(), BlockEntityDemiurgicMatrix::clientTick);
        }
        return createTickerHelper(
                type, DemiurgicRegistry.DEMIURGIC_MATRIX_BE.get(), BlockEntityDemiurgicMatrix::serverTick);
    }
}
