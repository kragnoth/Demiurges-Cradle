package com.example.thaumaturgesolver.matrix;

import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.leclowndu93150.thaumaturge.registry.TTCreativeTabs;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Registers the Demiurgic Matrix (construction vat) block, its item and its block entity. See VAT-DESIGN.md. */
public final class DemiurgicRegistry {
    public static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ThaumaturgeSolverMod.MOD_ID);
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ThaumaturgeSolverMod.MOD_ID);
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
            DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, ThaumaturgeSolverMod.MOD_ID);

    public static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(Registries.MENU, ThaumaturgeSolverMod.MOD_ID);
    public static final DeferredHolder<MenuType<?>, MenuType<DemiurgicMatrixMenu>> DEMIURGIC_MATRIX_MENU =
            MENUS.register("demiurgic_matrix", () -> IMenuTypeExtension.create(DemiurgicMatrixMenu::fromNetwork));

    public static final DeferredBlock<BlockDemiurgicMatrix> DEMIURGIC_MATRIX = BLOCKS.registerBlock(
            "demiurgic_matrix",
            BlockDemiurgicMatrix::new,
            BlockBehaviour.Properties.of()
                    .mapColor(MapColor.COLOR_PURPLE)
                    .strength(5.0F, 10.0F)
                    .sound(SoundType.GLASS)
                    .noOcclusion()
                    .isViewBlocking((state, level, pos) -> false)
                    .isSuffocating((state, level, pos) -> false));

    public static final DeferredItem<BlockItem> DEMIURGIC_MATRIX_ITEM = ITEMS.registerSimpleBlockItem(DEMIURGIC_MATRIX);

    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<BlockEntityDemiurgicMatrix>> DEMIURGIC_MATRIX_BE =
            BLOCK_ENTITIES.register(
                    "demiurgic_matrix",
                    () -> BlockEntityType.Builder.of(BlockEntityDemiurgicMatrix::new, DEMIURGIC_MATRIX.get())
                            .build(null));

    private DemiurgicRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        BLOCK_ENTITIES.register(modBus);
        MENUS.register(modBus);
        modBus.addListener(DemiurgicRegistry::onCreativeTab);
        modBus.addListener(DemiurgicRegistry::registerCapabilities);
    }

    private static void registerCapabilities(RegisterCapabilitiesEvent event) {
        event.registerBlockEntity(
                Capabilities.ItemHandler.BLOCK, DEMIURGIC_MATRIX_BE.get(), (vat, side) -> vat.itemAccess(side));
    }

    private static void onCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey().equals(TTCreativeTabs.THAUMATURGE.getKey())) {
            event.accept(DEMIURGIC_MATRIX_ITEM.get());
        }
    }
}
