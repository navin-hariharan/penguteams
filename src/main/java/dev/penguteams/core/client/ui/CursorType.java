package dev.penguteams.core.client.ui;

import net.minecraft.client.Minecraft;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** Standard GLFW mouse cursor shapes; widgets return one from {@code getCursor()}. */
public enum CursorType {
    ARROW(GLFW.GLFW_ARROW_CURSOR),
    IBEAM(GLFW.GLFW_IBEAM_CURSOR),
    CROSSHAIR(GLFW.GLFW_CROSSHAIR_CURSOR),
    HAND(GLFW.GLFW_HAND_CURSOR),
    HRESIZE(GLFW.GLFW_HRESIZE_CURSOR),
    VRESIZE(GLFW.GLFW_VRESIZE_CURSOR),
    MOVE(GLFW.GLFW_RESIZE_ALL_CURSOR);

    private final int shape;
    private long handle = 0L;

    CursorType(int shape) {
        this.shape = shape;
    }

    /** Applies a cursor (null restores the default). */
    public static void set(@Nullable CursorType type) {
        long window = Minecraft.getInstance().getWindow().getWindow();
        if (type == null) {
            GLFW.glfwSetCursor(window, 0L);
            return;
        }
        if (type.handle == 0L) {
            type.handle = GLFW.glfwCreateStandardCursor(type.shape);
        }
        GLFW.glfwSetCursor(window, type.handle);
    }
}
