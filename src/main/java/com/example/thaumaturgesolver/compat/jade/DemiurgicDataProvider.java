package com.example.thaumaturgesolver.compat.jade;

import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.example.thaumaturgesolver.matrix.BlockEntityDemiurgicMatrix;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import snownee.jade.api.BlockAccessor;
import snownee.jade.api.IServerDataProvider;

/** Sends the Matrix's stability to the client, because the block entity only syncs it when something big happens. */
public enum DemiurgicDataProvider implements IServerDataProvider<BlockAccessor> {
    INSTANCE;

    static final ResourceLocation UID =
            ResourceLocation.fromNamespaceAndPath(ThaumaturgeSolverMod.MOD_ID, "demiurgic_matrix_data");
    static final String STABILITY = "DemiurgicStability";

    @Override
    public ResourceLocation getUid() {
        return UID;
    }

    @Override
    public void appendServerData(CompoundTag tag, BlockAccessor accessor) {
        if (accessor.getBlockEntity() instanceof BlockEntityDemiurgicMatrix matrix) {
            tag.putFloat(STABILITY, matrix.stability());
        }
    }
}
