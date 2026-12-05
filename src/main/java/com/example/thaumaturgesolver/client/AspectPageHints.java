package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.SolverConfig;
import com.example.thaumaturgesolver.ThaumaturgeSolverMod;
import com.leclowndu93150.thaumaturge.api.aspect.AspectComponents;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.client.screen.research.EntryDetailScreen;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Tooltips for the Thaumonomicon's aspect page, which has none of its own. Hovering a known aspect lists what it
 * combines with; hovering a "?" component explains how to discover it.
 *
 * <p>The page's geometry mirrors private constants in {@code EntryDetailScreen}, and whether the page is open and
 * which page of it is showing are private fields read by reflection. If any of that changes, this logs once and
 * turns itself off.
 */
final class AspectPageHints {
    private static final Logger LOGGER = LoggerFactory.getLogger(ThaumaturgeSolverMod.MOD_ID);

    private static final int PAPER_SIZE = 256;
    private static final int INSERT_X = 60;
    private static final int INSERT_Y = 24;
    private static final int ROWS = 5;
    private static final int ROW_STRIDE = 40;
    private static final int ROW_TILE = 32;
    private static final int COMPONENT_LEFT_X = 60;
    private static final int COMPONENT_RIGHT_X = 102;
    private static final int COMPONENT_Y = 4;
    private static final int COMPONENT_SIZE = 20; // 16px tile drawn at scale 1.25

    private static @Nullable Field showingField;
    private static @Nullable Field pageField;
    private static boolean lookedUp;
    private static boolean broken;

    private AspectPageHints() {}

    static void render(EntryDetailScreen screen, GuiGraphics graphics, int mouseX, int mouseY) {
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
                showingField = EntryDetailScreen.class.getDeclaredField("showingAspects");
                showingField.setAccessible(true);
                pageField = EntryDetailScreen.class.getDeclaredField("aspectsPage");
                pageField.setAccessible(true);
            }
            if (showingField == null || pageField == null || !showingField.getBoolean(screen)) {
                return;
            }
            int page = pageField.getInt(screen);
            List<Holder<IAspect>> known = knownSortedByTag(player);
            int x = (screen.width - PAPER_SIZE) / 2 + INSERT_X;
            int y = (screen.height - PAPER_SIZE) / 2 + INSERT_Y;
            for (int row = 0; row < ROWS; row++) {
                int index = page * ROWS + row;
                if (index >= known.size()) {
                    break;
                }
                int rowY = y + row * ROW_STRIDE;
                Holder<IAspect> aspect = known.get(index);
                List<Component> lines = null;
                List<Holder<IAspect>> parts = aspect.value().components();
                if (parts.size() == 2) {
                    if (inside(mouseX, mouseY, x + COMPONENT_LEFT_X, rowY + COMPONENT_Y)) {
                        lines = componentLines(parts.get(0), player);
                    } else if (inside(mouseX, mouseY, x + COMPONENT_RIGHT_X, rowY + COMPONENT_Y)) {
                        lines = componentLines(parts.get(1), player);
                    }
                }
                if (lines == null
                        && mouseX >= x && mouseX < x + ROW_TILE
                        && mouseY >= rowY && mouseY < rowY + ROW_TILE) {
                    lines = knownLines(aspect, player);
                }
                if (lines != null && !lines.isEmpty()) {
                    graphics.renderComponentTooltip(mc.font, lines, mouseX, mouseY);
                    return;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            broken = true;
            LOGGER.warn("Could not read Thaumonomicon aspect page state; aspect page hints are disabled", e);
        }
    }

    private static boolean inside(int mx, int my, int x, int y) {
        return mx >= x && mx < x + COMPONENT_SIZE && my >= y && my < y + COMPONENT_SIZE;
    }

    private static List<Component> componentLines(Holder<IAspect> component, LocalPlayer player) {
        return AspectHints.isKnown(player, component)
                ? knownLines(component, player)
                : AspectHints.discoveryLines(component, player);
    }

    private static List<Component> knownLines(Holder<IAspect> aspect, LocalPlayer player) {
        List<Component> lines = new ArrayList<>();
        lines.add(AspectComponents.name(aspect));
        lines.addAll(AspectHints.comboLines(aspect, player));
        return lines;
    }

    /** Same list, in the same order, as the page draws: every discovered aspect sorted by tag. */
    private static List<Holder<IAspect>> knownSortedByTag(LocalPlayer player) {
        List<Holder<IAspect>> known = new ArrayList<>();
        Minecraft.getInstance().level.registryAccess().lookupOrThrow(IAspect.REGISTRY_KEY).listElements()
                .forEach(ref -> {
                    if (AspectHints.isKnown(player, ref)) {
                        known.add(ref);
                    }
                });
        known.sort(Comparator.comparing(h -> h.value().tag()));
        return known;
    }
}
