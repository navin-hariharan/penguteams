package dev.penguteams.core.client.ui.input;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.lwjgl.glfw.GLFW;

/** A key press as delivered to widgets. */
public final class Key {
    public final int keyCode;
    public final int scanCode;
    public final KeyModifiers modifiers;

    public Key(int keyCode, int scanCode, int modifiers) {
        this.keyCode = keyCode;
        this.scanCode = scanCode;
        this.modifiers = new KeyModifiers(modifiers);
    }

    /** Matches the key mapping, including its NeoForge key modifier and conflict context. */
    public boolean matches(KeyMapping mapping) {
        return mapping.isActiveAndMatches(InputConstants.getKey(keyCode, scanCode));
    }

    public boolean is(int code) {
        return keyCode == code;
    }

    public boolean esc() {
        return keyCode == GLFW.GLFW_KEY_ESCAPE;
    }

    public boolean escOrInventory() {
        return esc() || Minecraft.getInstance().options.keyInventory.matches(keyCode, scanCode);
    }

    public boolean enter() {
        return keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER;
    }

    public boolean backspace() {
        return keyCode == GLFW.GLFW_KEY_BACKSPACE;
    }

    public boolean cut() {
        return Screen.isCut(keyCode);
    }

    public boolean paste() {
        return Screen.isPaste(keyCode);
    }

    public boolean copy() {
        return Screen.isCopy(keyCode);
    }

    public boolean selectAll() {
        return Screen.isSelectAll(keyCode);
    }
}
