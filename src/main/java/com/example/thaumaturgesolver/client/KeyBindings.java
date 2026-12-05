package com.example.thaumaturgesolver.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;

final class KeyBindings {
    private static final String CATEGORY = "key.categories.thaumaturge_solver";

    static final KeyMapping TOGGLE = new KeyMapping(
            "key.thaumaturge_solver.toggle", KeyConflictContext.GUI, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, CATEGORY);
    static final KeyMapping VARIANT = new KeyMapping(
            "key.thaumaturge_solver.variant",
            KeyConflictContext.GUI,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UNKNOWN,
            CATEGORY);
    static final KeyMapping PLACE_ALL = new KeyMapping(
            "key.thaumaturge_solver.place_all",
            KeyConflictContext.GUI,
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_UNKNOWN,
            CATEGORY);

    private KeyBindings() {}

    static void register(RegisterKeyMappingsEvent event) {
        event.register(TOGGLE);
        event.register(VARIANT);
        event.register(PLACE_ALL);
    }
}
