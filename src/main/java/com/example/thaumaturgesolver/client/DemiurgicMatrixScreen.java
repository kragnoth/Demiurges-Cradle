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

/** The Demiurgic Matrix screen, drawn in code so it needs no texture: slots, progress bar, status and price. */
public final class DemiurgicMatrixScreen extends AbstractContainerScreen<DemiurgicMatrixMenu> {
    private static final int PANEL = 0xFF2B2233;
    private static final int EDGE = 0xFF6B4FA0;
    private static final int SLOT_EDGE = 0xFF120D18;
    private static final int SLOT_FILL = 0xFF3F3450;
    private static final int BAR_X = 52;
    private static final int BAR_Y = 34;
    private static final int BAR_W = 56;
    private static final int BAR_H = 8;
    private static final int MAX_LINES = 4;
    private static final int BUTTON_X = 104;
    private static final int BUTTON_Y = 86;
    private static final int BUTTON_W = 64;
    private static final int BUTTON_H = 14;

    private Button redstoneButton;
    private RedstoneMode shownMode;

    public DemiurgicMatrixScreen(DemiurgicMatrixMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 176;
        imageHeight = 214;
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
        graphics.drawString(font, matrix.statusComponent(), 8, 62, 0xFFFFFFFF, false);
        graphics.drawString(
                font,
                Component.translatable("gui.thaumaturge_solver.demiurgic_matrix.redstone"),
                BUTTON_X,
                BUTTON_Y - 10,
                0xFFB8A8D8,
                false);
        AspectList price = matrix.price();
        if (price.isEmpty()) {
            return;
        }
        graphics.drawString(
                font,
                Component.translatable("gui.thaumaturge_solver.demiurgic_matrix.price"),
                8,
                74,
                0xFFB8A8D8,
                false);
        AspectList owed = matrix.owed();
        boolean running = matrix.job() != null;
        int shown = 0;
        for (AspectInstance entry : price.entries()) {
            int lineY = 84 + shown * 10;
            if (shown == MAX_LINES) {
                graphics.drawString(
                        font,
                        Component.translatable(
                                "gui.thaumaturge_solver.demiurgic_matrix.more", price.entries().size() - MAX_LINES),
                        8,
                        lineY,
                        0xFF8F83A8,
                        false);
                break;
            }
            Component amount = running
                    ? Component.literal(" " + (entry.amount() - owed.amountOf(entry.aspect())) + "/" + entry.amount())
                    : Component.literal(" x" + entry.amount());
            graphics.drawString(
                    font,
                    Component.empty().append(AspectComponents.name(entry.aspect())).append(amount),
                    8,
                    lineY,
                    0xFFFFFFFF,
                    false);
            shown++;
        }
    }
}
