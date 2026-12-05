package com.example.thaumaturgesolver;

import com.example.thaumaturgesolver.client.ClientSetup;
import com.example.thaumaturgesolver.decon.DeconAutomation;
import com.example.thaumaturgesolver.matrix.DemiurgicRegistry;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Research-table helper (client) plus Deconstruction Table automation (server). The automation runs on whichever
 * side owns the world, so install the addon on the server as well as on clients that want the overlay.
 */
@Mod(ThaumaturgeSolverMod.MOD_ID)
public final class ThaumaturgeSolverMod {
    public static final String MOD_ID = "thaumaturge_solver";

    public ThaumaturgeSolverMod(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, CommonConfig.SPEC);
        modBus.addListener(DeconAutomation::registerCapabilities);
        DemiurgicRegistry.register(modBus);
        NeoForge.EVENT_BUS.addListener(DeconAutomation::onPlace);
        NeoForge.EVENT_BUS.addListener(DeconAutomation::onLevelTick);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            container.registerConfig(ModConfig.Type.CLIENT, SolverConfig.SPEC);
            ClientSetup.init(modBus);
        }
    }
}
