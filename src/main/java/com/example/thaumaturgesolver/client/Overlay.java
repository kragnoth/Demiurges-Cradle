package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.SolverConfig;
import com.leclowndu93150.thaumaturge.api.aspect.AspectComponents;
import com.leclowndu93150.thaumaturge.api.aspect.IAspect;
import com.leclowndu93150.thaumaturge.client.render.aspect.AspectTagRenderer;
import com.leclowndu93150.thaumaturge.client.screen.research.ResearchTableScreen;
import com.leclowndu93150.thaumaturge.client.screen.tooltip.DeferredTooltip;
import com.leclowndu93150.thaumaturge.content.research.note.HexGrid;
import com.leclowndu93150.thaumaturge.content.research.pool.AspectPools;
import com.leclowndu93150.thaumaturge.content.research.table.MenuResearchTable;
import com.leclowndu93150.thaumaturge.network.ServerboundTablePlaceAspectPayload;
import com.leclowndu93150.thaumaturge.registry.TTSounds;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jspecify.annotations.Nullable;

/** Draws the suggested aspects on the note and the side panel, and handles clicks on them. */
final class Overlay {
    static final int PANEL_W = 116;
    private static final int PAD = 4;
    private static final int BTN_H = 16;
    private static final int ICON_STRIDE = 20;
    private static final long PENDING_MS = 700L;

    private static final int COL_PANEL = 0xE0150F0A;
    private static final int COL_PANEL_EDGE = 0xFF5A3D2C;
    private static final int COL_TEXT = 0xFFE6D9C2;
    private static final int COL_TITLE = 0xFFFFD27A;
    private static final int COL_GHOST = 0xFF00C8FF;
    private static final int COL_SHORT = 0xFFFF5050;
    private static final int COL_LINK = 0xFF29B6F6;

    enum Action {
        SOLVE,
        VARIANT,
        PLACE_ALL,
        TOGGLE
    }

    record Rect(int x, int y, int w, int h) {
        boolean contains(double px, double py) {
            return px >= x && px < x + w && py >= y && py < y + h;
        }
    }

    record Btn(Action action, Rect rect, Component label, boolean enabled, Component tip) {}

    record Need(Rect rect, Holder<IAspect> aspect, int count, int missing) {}

    record Layout(
            Rect panel, int titleY, int statusY, List<FormattedCharSequence> status, List<Need> needs, List<Btn> buttons) {}

    private Overlay() {}

    // ---------- layout (shared by drawing and click handling; all coordinates relative to the GUI) ----------

    static Layout layout(ResearchTableScreen screen, MenuResearchTable menu, Font font) {
        Suggestion s = SolverState.suggestion;
        boolean fitsRight = screen.getGuiLeft() + TableLayout.GUI_SIZE + 6 + PANEL_W <= screen.width;
        boolean right = switch (SolverConfig.PANEL_SIDE.get()) {
            case LEFT -> false;
            case RIGHT -> true;
            case AUTO -> fitsRight;
        };
        int x0 = right ? TableLayout.GUI_SIZE + 6 : -(PANEL_W + 6);
        int y = 8;
        int titleY = y;
        y += 13;

        int missing = s.shortages().values().stream().mapToInt(Integer::intValue).sum();
        Component statusText = Component.translatable(
                "gui.thaumaturge_solver.status." + s.status().key, s.ghosts().size(), missing);
        List<FormattedCharSequence> lines = new ArrayList<>(font.split(statusText, PANEL_W - 2 * PAD));
        if (lines.size() > 6) {
            lines = new ArrayList<>(lines.subList(0, 6));
        }
        int statusY = y;
        y += lines.size() * 10 + 4;

        List<Need> needs = new ArrayList<>();
        if (s.hasGhosts()) {
            List<Map.Entry<Holder<IAspect>, Integer>> sorted = new ArrayList<>(s.needs().entrySet());
            sorted.sort(Comparator.<Map.Entry<Holder<IAspect>, Integer>>comparingInt(Map.Entry::getValue)
                    .reversed()
                    .thenComparing(e -> AspectComponents.name(e.getKey()).getString()));
            int perRow = Math.max(1, (PANEL_W - 2 * PAD) / ICON_STRIDE);
            int col = 0;
            int row = 0;
            for (Map.Entry<Holder<IAspect>, Integer> e : sorted) {
                int ix = x0 + PAD + col * ICON_STRIDE;
                int iy = y + row * ICON_STRIDE;
                needs.add(new Need(
                        new Rect(ix, iy, 16, 16),
                        e.getKey(),
                        e.getValue(),
                        s.shortages().getOrDefault(e.getKey(), 0)));
                if (++col == perRow) {
                    col = 0;
                    row++;
                }
            }
            y += (col == 0 ? row : row + 1) * ICON_STRIDE + 2;
        }

        boolean canPlace = Actions.canPlace(menu);
        boolean hasGhosts = s.hasGhosts();
        List<Btn> buttons = new ArrayList<>();
        int bw = PANEL_W - 2 * PAD;
        buttons.add(button(Action.SOLVE, x0, y, bw, "solve", true));
        y += BTN_H + 3;
        buttons.add(button(Action.VARIANT, x0, y, bw, "variant", hasGhosts));
        y += BTN_H + 3;
        if (SolverConfig.ALLOW_PLACING.get()) {
            buttons.add(button(Action.PLACE_ALL, x0, y, bw, "place_all", hasGhosts && canPlace));
            y += BTN_H + 3;
        }
        buttons.add(new Btn(
                Action.TOGGLE,
                new Rect(x0 + PAD, y, bw, BTN_H),
                Component.translatable("gui.thaumaturge_solver.button." + (SolverState.overlayVisible ? "hide" : "show")),
                true,
                Component.translatable("gui.thaumaturge_solver.tip.toggle")));
        y += BTN_H + 3;

        Rect panel = new Rect(x0, 4, PANEL_W, y - 4 + PAD);
        return new Layout(panel, titleY, statusY, lines, needs, buttons);
    }

    private static Btn button(Action action, int x0, int y, int w, String key, boolean enabled) {
        return new Btn(
                action,
                new Rect(x0 + PAD, y, w, BTN_H),
                Component.translatable("gui.thaumaturge_solver.button." + key),
                enabled,
                Component.translatable("gui.thaumaturge_solver.tip." + key));
    }

    // ---------- drawing (graphics pose is already translated to the GUI's top-left) ----------

    static void render(ResearchTableScreen screen, MenuResearchTable menu, GuiGraphics g, int mouseX, int mouseY) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int mx = mouseX - screen.getGuiLeft();
        int my = mouseY - screen.getGuiTop();
        // The table's own aspect tooltip is already pending here; extend it before the overlay sets its own.
        TooltipHints.augmentPendingTooltip(mouseX, mouseY);
        Layout layout = layout(screen, menu, font);
        Suggestion s = SolverState.suggestion;

        if (SolverState.overlayVisible && s.hasGhosts()) {
            drawGhosts(g, font, s, menu, mx, my, mouseX, mouseY);
        }
        drawPanel(g, font, layout, mx, my, mouseX, mouseY);
    }

    private static int cx(HexGrid.Hex hex) {
        return TableLayout.HEX_ORIGIN_X + Math.round(hex.pixelX(TableLayout.HEX_SIZE));
    }

    private static int cy(HexGrid.Hex hex) {
        return TableLayout.HEX_ORIGIN_Y + Math.round(hex.pixelY(TableLayout.HEX_SIZE));
    }

    private static void drawGhosts(
            GuiGraphics g, Font font, Suggestion s, MenuResearchTable menu, int mx, int my, int absX, int absY) {
        float opacity = SolverConfig.GHOST_OPACITY.get().floatValue();
        for (Suggestion.Segment seg : s.segments()) {
            dotted(g, cx(seg.a()), cy(seg.a()), cx(seg.b()), cy(seg.b()), withAlpha(COL_LINK, 0.9F));
        }
        HexGrid.Hex hovered = hexAt(mx, my);
        LocalPlayer player = Minecraft.getInstance().player;
        for (Suggestion.Ghost ghost : s.ghosts()) {
            int x = cx(ghost.hex()) - 8;
            int y = cy(ghost.hex()) - 8;
            boolean missing = s.shortages().containsKey(ghost.aspect());
            AspectTagRenderer.render(
                    g, font, (double) x, (double) y, ghost.aspect(), 0.0F, 0, 0.0,
                    AspectTagRenderer.BlendMode.ALPHA, opacity, false);
            g.renderOutline(x - 1, y - 1, 18, 18, withAlpha(missing ? COL_SHORT : COL_GHOST, 0.85F));
            if (ghost.hex().equals(hovered) && player != null) {
                DeferredTooltip.set(ghostTooltip(ghost, s, menu, player), absX, absY);
            }
        }
    }

    private static List<Component> ghostTooltip(Suggestion.Ghost ghost, Suggestion s, MenuResearchTable menu, LocalPlayer player) {
        List<Component> lines = new ArrayList<>();
        lines.add(AspectComponents.name(ghost.aspect()));
        int missing = s.shortages().getOrDefault(ghost.aspect(), 0);
        if (missing > 0) {
            lines.add(Component.translatable("gui.thaumaturge_solver.tip.need_more", missing)
                    .withStyle(ChatFormatting.RED));
            List<Holder<IAspect>> parts = ghost.aspect().value().components();
            if (parts.size() == 2) {
                lines.add(Component.translatable(
                                "gui.thaumaturge_solver.tip.combine",
                                AspectComponents.name(parts.get(0)),
                                AspectComponents.name(parts.get(1)))
                        .withStyle(ChatFormatting.GRAY));
            }
        } else if (Actions.canPlace(menu)) {
            lines.add(Component.translatable("gui.thaumaturge_solver.tip.click_place").withStyle(ChatFormatting.AQUA));
        }
        return lines;
    }

    private static void drawPanel(GuiGraphics g, Font font, Layout l, int mx, int my, int absX, int absY) {
        Rect p = l.panel();
        g.fill(p.x(), p.y(), p.x() + p.w(), p.y() + p.h(), COL_PANEL);
        g.renderOutline(p.x(), p.y(), p.w(), p.h(), COL_PANEL_EDGE);
        g.drawString(font, Component.translatable("gui.thaumaturge_solver.title"), p.x() + PAD, l.titleY(), COL_TITLE, false);
        int ty = l.statusY();
        for (FormattedCharSequence line : l.status()) {
            g.drawString(font, line, p.x() + PAD, ty, COL_TEXT, false);
            ty += 10;
        }
        for (Need n : l.needs()) {
            AspectTagRenderer.render(g, font, n.rect().x(), n.rect().y(), n.aspect(), (float) n.count());
            if (n.missing() > 0) {
                g.renderOutline(n.rect().x() - 1, n.rect().y() - 1, 18, 18, COL_SHORT);
            }
            if (n.rect().contains(mx, my)) {
                List<Component> tip = new ArrayList<>();
                tip.add(AspectComponents.name(n.aspect()));
                tip.add(Component.translatable("gui.thaumaturge_solver.tip.needed", n.count())
                        .withStyle(ChatFormatting.GRAY));
                if (n.missing() > 0) {
                    tip.add(Component.translatable("gui.thaumaturge_solver.tip.need_more", n.missing())
                            .withStyle(ChatFormatting.RED));
                }
                DeferredTooltip.set(tip, absX, absY);
            }
        }
        for (Btn b : l.buttons()) {
            boolean hover = b.rect().contains(mx, my);
            Rect r = b.rect();
            int bg = !b.enabled() ? 0xFF2A2018 : hover ? 0xFF5D4130 : 0xFF4A3224;
            g.fill(r.x(), r.y(), r.x() + r.w(), r.y() + r.h(), bg);
            g.renderOutline(r.x(), r.y(), r.w(), r.h(), 0xFF120A06);
            g.drawString(
                    font,
                    b.label(),
                    r.x() + (r.w() - font.width(b.label())) / 2,
                    r.y() + (r.h() - 8) / 2,
                    b.enabled() ? 0xFFF1E3C4 : 0xFF7A6A55,
                    false);
            if (hover) {
                DeferredTooltip.set(b.tip(), absX, absY);
            }
        }
    }

    private static void dotted(GuiGraphics g, int x1, int y1, int x2, int y2, int color) {
        float dx = x2 - x1;
        float dy = y2 - y1;
        int steps = Math.max(1, Math.round((float) Math.sqrt(dx * dx + dy * dy) / 3.0F));
        for (int i = 0; i <= steps; i++) {
            int px = Math.round(x1 + dx * i / steps);
            int py = Math.round(y1 + dy * i / steps);
            g.fill(px, py, px + 1, py + 1, color);
        }
    }

    private static int withAlpha(int rgb, float alpha) {
        return ((int) (alpha * 255.0F) << 24) | (rgb & 0xFFFFFF);
    }

    // ---------- input (absolute screen coordinates) ----------

    static HexGrid.@Nullable Hex hexAt(double relX, double relY) {
        if (relX < TableLayout.SHEET_X
                || relX >= TableLayout.SHEET_X + TableLayout.SHEET_SIZE
                || relY < TableLayout.SHEET_Y
                || relY >= TableLayout.SHEET_Y + TableLayout.SHEET_SIZE) {
            return null;
        }
        return HexGrid.pixelToHex(
                (float) (relX - TableLayout.HEX_ORIGIN_X), (float) (relY - TableLayout.HEX_ORIGIN_Y), TableLayout.HEX_SIZE);
    }

    /** @return true if the click was consumed */
    static boolean click(ResearchTableScreen screen, MenuResearchTable menu, double absX, double absY) {
        double mx = absX - screen.getGuiLeft();
        double my = absY - screen.getGuiTop();
        Layout layout = layout(screen, menu, Minecraft.getInstance().font);
        for (Btn b : layout.buttons()) {
            if (b.rect().contains(mx, my)) {
                if (b.enabled()) {
                    perform(b.action(), menu);
                }
                return true;
            }
        }
        if (layout.panel().contains(mx, my)) {
            return true;
        }
        Suggestion s = SolverState.suggestion;
        if (SolverState.overlayVisible && s.hasGhosts() && Actions.canPlace(menu)) {
            HexGrid.Hex hex = hexAt(mx, my);
            Suggestion.Ghost ghost = hex == null ? null : s.ghostAt(hex);
            if (ghost != null) {
                Actions.placeOne(menu, ghost);
                return true;
            }
        }
        return false;
    }

    static void perform(Action action, MenuResearchTable menu) {
        switch (action) {
            case SOLVE -> SolverState.requestSolve();
            case VARIANT -> SolverState.requestVariant();
            case PLACE_ALL -> Actions.placeAll(menu);
            case TOGGLE -> SolverState.overlayVisible = !SolverState.overlayVisible;
        }
    }

    /** Writing aspects onto the note, through the same packet the table's own drag-and-drop sends. */
    static final class Actions {
        private Actions() {}

        static boolean canPlace(MenuResearchTable menu) {
            return SolverConfig.ALLOW_PLACING.get() && menu.hasUsableScribeTools();
        }

        private static boolean isPending(HexGrid.Hex hex) {
            Long at = SolverState.pending.get(hex);
            return at != null && System.currentTimeMillis() - at < PENDING_MS;
        }

        static void placeOne(MenuResearchTable menu, Suggestion.Ghost ghost) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || isPending(ghost.hex())) {
                return;
            }
            if (ProblemBuilder.availableOf(menu, player, ghost.aspect()) <= 0) {
                return;
            }
            send(menu, ghost);
            chirp();
        }

        static void placeAll(MenuResearchTable menu) {
            LocalPlayer player = Minecraft.getInstance().player;
            if (player == null || !canPlace(menu)) {
                return;
            }
            Map<Holder<IAspect>, Integer> remaining = new HashMap<>();
            int sent = 0;
            for (Suggestion.Ghost ghost : SolverState.suggestion.ghosts()) {
                if (isPending(ghost.hex())) {
                    continue;
                }
                int left = remaining.computeIfAbsent(ghost.aspect(), a -> ProblemBuilder.availableOf(menu, player, a));
                if (left <= 0) {
                    continue;
                }
                remaining.put(ghost.aspect(), left - 1);
                send(menu, ghost);
                sent++;
            }
            if (sent > 0) {
                chirp();
            }
        }

        private static void send(MenuResearchTable menu, Suggestion.Ghost ghost) {
            PacketDistributor.sendToServer(new ServerboundTablePlaceAspectPayload(
                    menu.pos(), ghost.hex().q(), ghost.hex().r(), Optional.of(AspectPools.idOf(ghost.aspect()))));
            SolverState.pending.put(ghost.hex(), System.currentTimeMillis());
        }

        private static void chirp() {
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(TTSounds.WRITE.get(), 1.0F, 0.2F));
        }
    }
}
