package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.SolverConfig;
import com.leclowndu93150.thaumaturge.api.aspect.AspectChipsTooltip;
import com.leclowndu93150.thaumaturge.api.aspect.AspectIndexAccess;
import com.leclowndu93150.thaumaturge.api.aspect.AspectInstance;
import com.leclowndu93150.thaumaturge.api.aspect.AspectList;
import com.leclowndu93150.thaumaturge.config.ThaumaturgeClientConfig;
import com.mojang.datafixers.util.Either;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Adds a second aspect row to the tooltip of containers (shulker boxes, bundles, and backpack-style items that
 * expose an item handler) showing the combined aspects of everything inside. Follows Thaumaturge's own rule for
 * when aspects are shown (shift, or always, per its client config).
 */
final class ContainerTooltip {
    private static final int MAX_DEPTH = 3;
    private static final int MAX_STACKS = 600;
    private static final int MAX_HANDLER_SLOTS = 256;
    private static final long CACHE_MS = 400L;

    private static ItemStack cachedStack = ItemStack.EMPTY;
    private static AspectList cachedResult = AspectList.EMPTY;
    private static long cachedAt;

    private ContainerTooltip() {}

    static void onGather(RenderTooltipEvent.GatherComponents event) {
        if (!SolverConfig.CONTAINER_TOOLTIP.get()) {
            return;
        }
        ItemStack stack = event.getItemStack();
        if (stack.isEmpty() || Screen.hasShiftDown() == ThaumaturgeClientConfig.showAspectsByDefault()) {
            return;
        }
        AspectList total = contentsOf(stack);
        if (total.isEmpty()) {
            return;
        }
        event.getTooltipElements()
                .add(Either.left(
                        Component.translatable("tooltip.thaumaturge_solver.contents").withStyle(ChatFormatting.GRAY)));
        event.getTooltipElements().add(Either.right(new AspectChipsTooltip(total)));
    }

    /** Tooltips are rebuilt every frame, so the sum is reused for a moment while the same stack is hovered. */
    private static AspectList contentsOf(ItemStack stack) {
        long now = System.currentTimeMillis();
        if (stack == cachedStack && now - cachedAt < CACHE_MS) {
            return cachedResult;
        }
        int[] budget = {MAX_STACKS};
        AspectList total = AspectList.EMPTY;
        for (ItemStack inner : innerStacks(stack)) {
            total = addStack(total, inner, 1, budget);
        }
        cachedStack = stack;
        cachedResult = total;
        cachedAt = now;
        return total;
    }

    private static AspectList addStack(AspectList total, ItemStack stack, int depth, int[] budget) {
        if (stack.isEmpty() || budget[0]-- <= 0) {
            return total;
        }
        for (AspectInstance entry : AspectIndexAccess.index().of(stack).entries()) {
            total = total.add(entry.aspect(), entry.amount() * stack.getCount());
        }
        if (depth < MAX_DEPTH) {
            for (ItemStack inner : innerStacks(stack)) {
                total = addStack(total, inner, depth + 1, budget);
            }
        }
        return total;
    }

    private static List<ItemStack> innerStacks(ItemStack stack) {
        List<ItemStack> out = new ArrayList<>();
        ItemContainerContents container = stack.get(DataComponents.CONTAINER);
        if (container != null) {
            container.nonEmptyItems().forEach(out::add);
        }
        BundleContents bundle = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (bundle != null) {
            bundle.items().forEach(out::add);
        }
        if (out.isEmpty()) {
            IItemHandler handler = stack.getCapability(Capabilities.ItemHandler.ITEM);
            if (handler != null) {
                int slots = Math.min(handler.getSlots(), MAX_HANDLER_SLOTS);
                for (int i = 0; i < slots; i++) {
                    ItemStack inner = handler.getStackInSlot(i);
                    if (!inner.isEmpty()) {
                        out.add(inner);
                    }
                }
            }
        }
        return out;
    }
}
