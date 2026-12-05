package com.example.thaumaturgesolver.compat.jade;

import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.example.thaumaturgesolver.matrix.BlockEntityDemiurgicMatrix;
import com.example.thaumaturgesolver.matrix.StabilityTier;
import com.leclowndu93150.thaumaturge.api.items.GogglesAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IBlockComponentProvider;
import snownee.jade.api.ITooltip;
import snownee.jade.api.config.IPluginConfig;

/**
 * The Jade tooltip for the Demiurgic Matrix. Only shown to a player wearing goggles (or other revealing gear), like
 * Thaumaturge's own readouts: what it is doing, its archetype, and its stability (the number too while sneaking).
 */
public enum DemiurgicComponentProvider implements IBlockComponentProvider {
    INSTANCE;

    private static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(ThaumaturgeSolverMod.MOD_ID, "demiurgic_matrix");

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendTooltip(ITooltip tooltip, BlockAccessor accessor, IPluginConfig config) {
        if (!(accessor.getBlockEntity() instanceof BlockEntityDemiurgicMatrix matrix)
                || !GogglesAccess.wearsRevealingGear(accessor.getPlayer())) {
            return;
        }
        if (!matrix.isActive()) {
            tooltip.add(Component.translatable("jade.thaumaturge_solver.dormant").withStyle(ChatFormatting.GRAY));
            return;
        }
        tooltip.add(matrix.statusComponent());
        ItemStack archetype = matrix.archetype();
        if (!archetype.isEmpty()) {
            tooltip.add(Component.translatable("jade.thaumaturge_solver.archetype", archetype.getHoverName()));
        }
        CompoundTag data = accessor.getServerData();
        float stability = data.contains(DemiurgicDataProvider.STABILITY)
                ? data.getFloat(DemiurgicDataProvider.STABILITY)
                : matrix.stability();
        MutableComponent line = Component.translatable(
                "gui.thaumaturge_solver.demiurgic_matrix.stability", StabilityTier.of(stability).label());
        if (accessor.showDetails()) {
            line.append(Component.literal(String.format(" (%.1f)", stability)).withStyle(ChatFormatting.GRAY));
        }
        tooltip.add(line);
    }
}
