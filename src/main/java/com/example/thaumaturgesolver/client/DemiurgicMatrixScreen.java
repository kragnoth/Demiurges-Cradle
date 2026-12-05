package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.matrix.BlockEntityDemiurgicMatrix;
import com.example.thaumaturgesolver.matrix.DemiurgicJob;
import com.example.thaumaturgesolver.matrix.DemiurgicMatrixMenu;
import com.example.thaumaturgesolver.matrix.RedstoneMode;
import com.leclowndu93150.thaumaturge.api.aspect.AspectComponents;
import com.leclowndu93150.thaumaturge.api.aspect.AspectInstance;
import com.leclowndu93150.thaumaturge.api.aspect.AspectList;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import com.example.thaumaturgesolver.matrix.StabilityTier;
import net.minecraft.ChatFormatting;
import java.util.List;

/**
 * The Demiurgic Matrix screen, drawn in code so it needs no texture: slots, progress bar, status, stability and price.
 * The price is laid out in two small-text columns of up to six rows, so an item with many aspects still fits; only a
 * price longer than that is cut, and the last cell then says how many more there are (never for a single leftover).
 */
public final class DemiurgicMatrixScreen extends AbstractContainerScreen<DemiurgicMatrixMenu> {
    private static final int PANEL = 0xFF2B2233;
    private static final int EDGE = 0xFF6B4FA0;
    private static final int SLOT_EDGE = 0xFF120D18;
    private static final int SLOT_FILL = 0xFF3F3450;
    private static final int BAR_X = 52;
    private static final int BAR_Y = 34;
    private static final int BAR_W = 56;
    private static final int BAR_H = 8;
    private static final int BUTTON_X = 50;
    private static final int BUTTON_Y = 46;
    private static final int BUTTON_W = 58;
    private static final int BUTTON_H = 12;
    private static final int STATUS_Y = 60;
    private static final int STABILITY_Y = 71;
    private static final int PRICE_Y = 83;
    private static final int ROWS_Y = 93;
    private static final int ROW_H = 8;
    private static final int COL_X = 8;
    private static final int COL_W = 84;
    private static final int ROWS = 6;
    private static final int CELLS = ROWS * 2;
    private static final float SMALL = 0.75F;

    private Button redstoneButton;
    private RedstoneMode shownMode;

    public DemiurgicMatrixScreen(DemiurgicMatrixMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 238;
    }

    @Override
    protected void init() {
        super.init();
        shownMode = null;
        redstoneButton = addRenderableWidget(Button.builder(Component.empty(), button -> {
                    if (minecraft != null && minecraft.gameMode != null) {
                        minecraft.gameMode.handleInventoryButtonClick(
                                menu.containerId, DemiurgicMatrixMenu.BUTTON_REDSTONE);
                    }
                })
                .bounds(leftPos + BUTTON_X, topPos + BUTTON_Y, BUTTON_W, BUTTON_H)
                .build());
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        RedstoneMode mode = menu.matrix().redstoneMode();
        if (mode != shownMode) {
            shownMode = mode;
            redstoneButton.setMessage(mode.label());
            redstoneButton.setTooltip(Tooltip.create(mode.tooltip()));
        }
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
        int localX = mouseX - leftPos;
        int localY = mouseY - topPos;
        if (localX >= COL_X && localX < imageWidth - COL_X && localY >= STABILITY_Y - 1 && localY < STABILITY_Y + 10) {
            graphics.renderComponentTooltip(font, stabilityTooltip(), mouseX, mouseY);
        }
    }

    private List<Component> stabilityTooltip() {
        float stability = menu.stability();
        return List.of(
                StabilityTier.of(stability).label(),
                Component.translatable(
                        "gui.thaumaturge_solver.demiurgic_matrix.stability.value", String.format("%.1f", stability)),
                Component.translatable("gui.thaumaturge_solver.demiurgic_matrix.stability.tip_1")
                        .withStyle(ChatFormatting.GRAY),
                Component.translatable("gui.thaumaturge_solver.demiurgic_matrix.stability.tip_2")
                        .withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        int x = leftPos;
        int y = topPos;
        graphics.fill(x, y, x + imageWidth, y + imageHeight, EDGE);
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, PANEL);
        for (Slot slot : menu.slots) {
            graphics.fill(x + slot.x - 1, y + slot.y - 1, x + slot.x + 17, y + slot.y + 17, SLOT_EDGE);
            graphics.fill(x + slot.x, y + slot.y, x + slot.x + 16, y + slot.y + 16, SLOT_FILL);
        }
        BlockEntityDemiurgicMatrix matrix = menu.matrix();
        DemiurgicJob job = matrix.job();
        float progress = job == null ? 0.0F : job.progress();
        graphics.fill(x + BAR_X - 1, y + BAR_Y - 1, x + BAR_X + BAR_W + 1, y + BAR_Y + BAR_H + 1, SLOT_EDGE);
        graphics.fill(x + BAR_X, y + BAR_Y, x + BAR_X + BAR_W, y + BAR_Y + BAR_H, SLOT_FILL);
        graphics.fill(x + BAR_X, y + BAR_Y, x + BAR_X + Math.round(BAR_W * progress), y + BAR_Y + BAR_H, 0xFFB38CFF);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        BlockEntityDemiurgicMatrix matrix = menu.matrix();
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xFFE9DDFF, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0xFFB8A8D8, false);
        drawFit(graphics, matrix.statusComponent(), COL_X, STATUS_Y, imageWidth - 2 * COL_X, 0xFFFFFFFF);
        graphics.drawString(
                font,
                Component.translatable(
                        "gui.thaumaturge_solver.demiurgic_matrix.stability",
                        StabilityTier.of(menu.stability()).label()),
                COL_X,
                STABILITY_Y,
                0xFFB8A8D8,
                false);
        AspectList price = matrix.price();
        if (price.isEmpty()) {
            return;
        }
        graphics.drawString(
                font, Component.translatable("gui.thaumaturge_solver.demiurgic_matrix.price"), COL_X, PRICE_Y, 0xFFB8A8D8, false);
        AspectList owed = matrix.owed();
        boolean running = matrix.job() != null;
        List<AspectInstance> entries = price.entries();
        // Show everything that fits. If it does not all fit, the last cell is the "more" note, so at least two are hidden.
        int shown = entries.size() <= CELLS ? entries.size() : CELLS - 1;
        for (int i = 0; i < shown; i++) {
            AspectInstance entry = entries.get(i);
            String amount = running
                    ? (entry.amount() - owed.amountOf(entry.aspect())) + "/" + entry.amount()
                    : "x" + entry.amount();
            drawSmall(
                    graphics,
                    Component.empty().append(AspectComponents.name(entry.aspect())).append(" " + amount),
                    cellX(i),
                    cellY(i),
                    0xFFFFFFFF);
        }
        if (entries.size() > CELLS) {
            drawSmall(
                    graphics,
                    Component.translatable("gui.thaumaturge_solver.demiurgic_matrix.more", entries.size() - shown),
                    cellX(shown),
                    cellY(shown),
                    0xFF8F83A8);
        }
    }

    private static int cellX(int index) {
        return COL_X + (index % 2) * COL_W;
    }

    private static int cellY(int index) {
        return ROWS_Y + (index / 2) * ROW_H;
    }

    private void drawSmall(GuiGraphics graphics, Component text, int x, int y, int color) {
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(SMALL, SMALL, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }

    /** Draws text at normal size, or shrunk to fit if it would run past the panel. */
    private void drawFit(GuiGraphics graphics, Component text, int x, int y, int maxWidth, int color) {
        int width = font.width(text);
        if (width <= maxWidth) {
            graphics.drawString(font, text, x, y, color, false);
            return;
        }
        float scale = (float) maxWidth / width;
        graphics.pose().pushPose();
        graphics.pose().translate(x, y, 0.0F);
        graphics.pose().scale(scale, scale, 1.0F);
        graphics.drawString(font, text, 0, 0, color, false);
        graphics.pose().popPose();
    }
}
