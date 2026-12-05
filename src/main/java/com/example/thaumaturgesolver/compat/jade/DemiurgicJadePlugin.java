package com.example.thaumaturgesolver.compat.jade;

import net.minecraft.world.level.block.Block;
import snownee.jade.api.IWailaClientRegistration;
import snownee.jade.api.IWailaCommonRegistration;
import snownee.jade.api.IWailaPlugin;
import snownee.jade.api.WailaPlugin;

/**
 * Optional Jade support. Jade finds this class itself, so it is only ever loaded when Jade is installed. Registered
 * against all blocks, as Thaumaturge's own plugin does; the providers ignore everything but the Demiurgic Matrix.
 */
@WailaPlugin
public final class DemiurgicJadePlugin implements IWailaPlugin {
    @Override
    public void register(IWailaCommonRegistration registration) {
        registration.registerBlockDataProvider(DemiurgicDataProvider.INSTANCE, Block.class);
    }

    @Override
    public void registerClient(IWailaClientRegistration registration) {
        registration.registerBlockComponent(DemiurgicComponentProvider.INSTANCE, Block.class);
    }
}
