package com.example.thaumaturgesolver.vat;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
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
public final class BlockTesseract extends BaseEntityBlock {
    public static final MapCodec<BlockTesseract> CODEC = simpleCodec(BlockTesseract::new);

    public BlockTesseract(Properties properties) {
        super(properties);
    }

    @Override
    protected MapCodec<BlockTesseract> codec() {
        return CODEC;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new BlockEntityTesseract(pos, state);
    }

    /** {@link BaseEntityBlock} defaults to invisible; this block is drawn from its model. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    /** Like glass: no faces between two adjacent Tesseracts. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacentState, Direction direction) {
        return adjacentState.is(this) || super.skipRendering(state, adjacentState, direction);
    }

    @Override
    protected InteractionResult useWithoutItem(
            BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof BlockEntityTesseract vat) {
            vat.onUse(player);
        }
        return InteractionResult.SUCCESS;
    }

    @Override
    public <T extends BlockEntity> @Nullable BlockEntityTicker<T> getTicker(
            Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide()
                ? null
                : createTickerHelper(type, VatRegistry.TESSERACT_BE.get(), BlockEntityTesseract::serverTick);
    }
}
