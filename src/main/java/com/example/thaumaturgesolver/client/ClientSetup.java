package com.example.thaumaturgesolver.client;

import com.example.thaumaturgesolver.SolverConfig;
import com.leclowndu93150.thaumaturge.client.screen.research.EntryDetailScreen;
import com.leclowndu93150.thaumaturge.client.screen.research.ResearchTableScreen;
import com.leclowndu93150.thaumaturge.content.research.table.MenuResearchTable;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ContainerScreenEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import com.example.thaumaturgesolver.matrix.DemiurgicRegistry;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.common.NeoForge;

/** Wires the overlay into the research table screen using only public NeoForge events (no mixins). */
public final class ClientSetup {
    private ClientSetup() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(KeyBindings::register);
        modBus.addListener(ClientSetup::onRegisterScreens);
        modBus.addListener(ClientSetup::onRegisterRenderers);
        NeoForge.EVENT_BUS.addListener(ClientSetup::onClientTick);
        NeoForge.EVENT_BUS.addListener(ClientSetup::onForeground);
        NeoForge.EVENT_BUS.addListener(ClientSetup::onScreenRenderPost);
        NeoForge.EVENT_BUS.addListener(ContainerTooltip::onGather);
        NeoForge.EVENT_BUS.addListener(ClientSetup::onMousePressed);
        NeoForge.EVENT_BUS.addListener(ClientSetup::onKeyPressed);
    }

    private static boolean active() {
        return SolverConfig.ENABLED.get();
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen instanceof ResearchTableScreen screen && active()) {
            SolverState.tick(screen.getMenu(), mc.player);
        } else {
            SolverState.leave();
        }
    }

    private static void onForeground(ContainerScreenEvent.Render.Foreground event) {
        if (active() && event.getContainerScreen() instanceof ResearchTableScreen screen) {
            Overlay.render(screen, screen.getMenu(), event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        }
    }

    private static void onRegisterRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(DemiurgicRegistry.DEMIURGIC_MATRIX_BE.get(), DemiurgicMatrixRenderer::new);
    }

    private static void onRegisterScreens(RegisterMenuScreensEvent event) {
        event.register(DemiurgicRegistry.DEMIURGIC_MATRIX_MENU.get(), DemiurgicMatrixScreen::new);
    }

    private static void onScreenRenderPost(ScreenEvent.Render.Post event) {
        if (event.getScreen() instanceof EntryDetailScreen screen) {
            AspectPageHints.render(screen, event.getGuiGraphics(), event.getMouseX(), event.getMouseY());
        }
    }

    private static void onMousePressed(ScreenEvent.MouseButtonPressed.Pre event) {
        if (active() && event.getButton() == 0 && event.getScreen() instanceof ResearchTableScreen screen) {
            if (Overlay.click(screen, screen.getMenu(), event.getMouseX(), event.getMouseY())) {
                event.setCanceled(true);
            }
        }
    }

    private static void onKeyPressed(ScreenEvent.KeyPressed.Pre event) {
        if (!active() || !(event.getScreen() instanceof ResearchTableScreen screen)) {
            return;
        }
        if (screen.getFocused() instanceof EditBox box && box.isFocused()) {
            return; // the aspect search box is being typed into
        }
        MenuResearchTable menu = screen.getMenu();
        int key = event.getKeyCode();
        int scan = event.getScanCode();
        Overlay.Action action = null;
        if (KeyBindings.TOGGLE.matches(key, scan)) {
            action = Overlay.Action.TOGGLE;
        } else if (KeyBindings.VARIANT.matches(key, scan)) {
            action = Overlay.Action.VARIANT;
        } else if (KeyBindings.PLACE_ALL.matches(key, scan)) {
            action = Overlay.Action.PLACE_ALL;
        }
        if (action != null) {
            Overlay.perform(action, menu);
            event.setCanceled(true);
        }
    }
}
