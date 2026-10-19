package dev.penguteams.core.client.ui.input;

import org.lwjgl.glfw.GLFW;

/** GLFW modifier bit set. */
public final class KeyModifiers {
    public final int modifiers;

    public KeyModifiers(int modifiers) {
        this.modifiers = modifiers;
    }

    public boolean shift() {
        return (modifiers & GLFW.GLFW_MOD_SHIFT) != 0;
    }

    public boolean control() {
        return (modifiers & GLFW.GLFW_MOD_CONTROL) != 0;
    }

    public boolean alt() {
        return (modifiers & GLFW.GLFW_MOD_ALT) != 0;
    }

    public boolean start() {
        return (modifiers & GLFW.GLFW_MOD_SUPER) != 0;
    }
}
