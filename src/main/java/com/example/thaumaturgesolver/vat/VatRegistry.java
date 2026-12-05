package com.example.thaumaturgesolver.vat;

import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.leclowndu93150.thaumaturge.registry.TTCreativeTabs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the Tesseract (construction vat) block, its item and its block entity. See VAT-DESIGN.md. */
public final class VatRegistry {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ThaumaturgeSolverMod.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ThaumaturgeSolverMod.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ThaumaturgeSolverMod.MOD_ID);

    public static final DeferredBlock<BlockTesseract> TESSERACT = BLOCKS.registerBlock(
            "tesseract",
            BlockTesseract::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(5.0F, 10.0F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false));

    public static final DeferredItem<BlockItem> TESSERACT_ITEM = ITEMS.registerSimpleBlockItem(TESSERACT);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityTesseract>> TESSERACT_BE =
            BLOCK_ENTITIES.register(
                    "tesseract",
                    () -> BlockEntityType.Builder.of(BlockEntityTesseract::new, TESSERACT.get())
                            .build(null));

    private VatRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        modBus.addListener(VatRegistry::onCreativeTab);
    }

    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(TTCreativeTabs.THAUMATURGE.getKey())) {
            event.accept(TESSERACT_ITEM.get());
        }
    }
}
