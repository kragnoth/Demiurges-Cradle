package com.example.thaumaturgesolver.decon;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

/** Per-dimension record of who placed each Deconstruction Table. Saved with the world. */
final class DeconOwners extends SavedData {
    private static final String NAME = "thaumaturge_solver_decon_owners";

    private final Map<BlockPos, UUID> owners = new HashMap<>();

    static DeconOwners get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(new SavedData.Factory<>(DeconOwners::new, DeconOwners::load), NAME);
    }

    private static DeconOwners load(CompoundTag tag, HolderLookup.Provider registries) {
        DeconOwners data = new DeconOwners();
        for (Tag raw : tag.getList("tables", Tag.TAG_COMPOUND)) {
            CompoundTag entry = (CompoundTag) raw;
            data.owners.put(BlockPos.of(entry.getLong("pos")), entry.getUUID("owner"));
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        owners.forEach((pos, owner) -> {
            CompoundTag entry = new CompoundTag();
            entry.putLong("pos", pos.asLong());
            entry.putUUID("owner", owner);
            list.add(entry);
        });
        tag.put("tables", list);
        return tag;
    }

    void set(BlockPos pos, UUID owner) {
        owners.put(pos.immutable(), owner);
        setDirty();
    }

    void remove(BlockPos pos) {
        if (owners.remove(pos) != null) {
            setDirty();
        }
    }

    /** A copy, so entries can be removed while walking it. */
    List<Map.Entry<BlockPos, UUID>> snapshot() {
        return new ArrayList<>(owners.entrySet());
    }
}
