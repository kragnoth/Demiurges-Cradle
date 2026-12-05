package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.SolverConfig;
import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.leclowndu93150.thaumaturge.api.aspect.AspectComponents;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.client.screen.tooltip.DeferredTooltip;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Adds "combines with" lines to the research table's own aspect tooltips (palette and note cells).
 *
 * <p>Thaumaturge keeps the pending tooltip in a private static field of {@code DeferredTooltip} and draws it at the
 * very end of the screen's render. The table sets it during the background pass, so by the time our foreground hook
 * runs this can read it once and, if it is a discovered aspect, replace it with an extended copy. If the field ever
 * changes shape the lookup fails once, is logged, and the feature switches itself off.
 */
final class TooltipHints {
    private static final Logger LOGGER = LoggerFactory.getLogger(ThaumaturgeSolverMod.MOD_ID);

    private static @Nullable Field linesField;
    private static boolean lookedUp;
    private static boolean broken;

    private TooltipHints() {}

    @SuppressWarnings("unchecked")
    static void augmentPendingTooltip(int mouseX, int mouseY) {
        if (broken || !SolverConfig.HOVER_HINTS.get()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            return;
        }
        try {
            if (!lookedUp) {
                lookedUp = true;
                linesField = DeferredTooltip.class.getDeclaredField("lines");
                linesField.setAccessible(true);
            }
            if (linesField == null) {
                return;
            }
            List<Component> lines = (List<Component>) linesField.get(null);
            // The table's aspect tooltip is one or two lines: name, then (for compounds) the recipe.
            if (lines == null || lines.isEmpty() || lines.size() > 2) {
                return;
            }
            Holder<IAspect> aspect = aspectNamed(lines.get(0).getString(), player);
            if (aspect == null) {
                return;
            }
            List<Component> extra = AspectHints.comboLines(aspect, player);
            if (extra.isEmpty()) {
                return;
            }
            List<Component> merged = new ArrayList<>(lines);
            merged.addAll(extra);
            DeferredTooltip.set(merged, mouseX, mouseY);
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            LOGGER.warn("Could not extend Thaumaturge aspect tooltips; hover hints on the table are disabled", e);
        }
    }

    private static @Nullable Holder<IAspect> aspectNamed(String name, LocalPlayer player) {
        Minecraft mc = Minecraft.getInstance();
        for (Holder.Reference<IAspect> ref :
                mc.level.registryAccess().lookupOrThrow(IAspect.REGISTRY_KEY).listElements().toList()) {
            if (AspectHints.isKnown(player, ref) && AspectComponents.name(ref).getString().equals(name)) {
                return ref;
            }
        }
        return null;
    }
}
